'use server';
import { revalidatePath } from 'next/cache';
import { redirect } from 'next/navigation';
import { exigirAdmin, exigirEquipe, mensagemErroBanco, origemDoSite, type EstadoForm } from '@/lib/gestao';
import { limparRestos } from '@/lib/exclusaoRotina';
import { novoCodigo, resumoCodigo } from '@/lib/linkAcesso';
import { supabaseAdmin, temChaveServico } from '@/lib/supabase/admin';
import { esquecerUsuarios } from '@/lib/supabase/memoria';
import { supabaseServidor } from '@/lib/supabase/server';
import { esquemaPessoa, primeiroErro } from '@/lib/validacao';

/** Cria (id = null) ou atualiza um cadastro. A professora só mexe em alunas (RLS). */
export async function salvarPessoa(id: string | null, _: EstadoForm, form: FormData): Promise<EstadoForm> {
  esquecerUsuarios(); // confere o perfil no banco, não na memória
  const eu = await exigirEquipe();
  const r = esquemaPessoa.safeParse(Object.fromEntries(form));
  if (!r.success) return { erro: primeiroErro(r.error) };
  const { fc_limite, ...pessoa } = r.data;
  const dados = { ...pessoa, perfil: eu.perfil === 'admin' ? r.data.perfil : 'aluna', treina: eu.perfil === 'admin' ? r.data.treina : true };
  const sb = await supabaseServidor();

  if (!id) {
    const { data, error } = await sb
      .from('usuarios')
      .insert({ ...dados, academia_id: eu.academia_id })
      .select('id')
      .single();
    if (error) return { erro: mensagemErroBanco(error) };
    const semLimite = fc_limite !== null && (await salvarLimite(sb, data.id, fc_limite, eu.id));
    revalidatePath('/gestao/alunas');
    redirect(`/gestao/alunas/${data.id}/editar?criada=1${semLimite ? '&limite=0' : ''}`);
  }

  const { data: antes } = await sb.from('usuarios').select('email, auth_user_id, perfil').eq('id', id).maybeSingle();
  if (!antes) return { erro: 'Cadastro não encontrado.' };
  if (eu.perfil !== 'admin' && antes.perfil !== 'aluna') return { erro: 'Só o admin altera o cadastro da equipe.' };
  if (id === eu.id && dados.perfil !== eu.perfil) return { erro: 'Você não pode mudar o seu próprio perfil.' };
  if (id === eu.id && !dados.ativo) return { erro: 'Você não pode desativar o seu próprio cadastro: peça a outro admin.' };
  const { data: gravou, error } = await sb.from('usuarios').update(dados).eq('id', id).select('id');
  esquecerUsuarios();
  if (error) return { erro: mensagemErroBanco(error) };
  // A RLS recusa sem dar erro, só não grava. Sem esta conferência, a chave de serviço abaixo mudaria o login assim mesmo (D74).
  if (!gravou?.length) return { erro: 'Você não tem permissão para esta alteração.' };
  const erroLimite = form.has('fc_limite') ? await salvarLimite(sb, id, fc_limite, eu.id) : null;

  // Mudou o e-mail de quem já tem acesso: atualiza o login também.
  if (antes.auth_user_id && dados.email && dados.email !== antes.email && temChaveServico()) {
    const { error: e2 } = await supabaseAdmin().auth.admin.updateUserById(antes.auth_user_id, {
      email: dados.email,
      email_confirm: true,
    });
    if (e2) {
      // O cadastro volta ao e-mail antigo: assim ele continua igual ao do login, e dá para tentar de novo.
      await sb.from('usuarios').update({ email: antes.email }).eq('id', id);
      return { erro: `O e-mail não mudou, o resto foi salvo: ${e2.message}` };
    }
  }
  revalidatePath('/gestao/alunas');
  revalidatePath(`/gestao/alunas/${id}`, 'layout');
  if (erroLimite) return { erro: `O limite de bpm não mudou, o resto foi salvo: ${erroLimite}` };
  return { ok: 'Salvo.' };
}

/** Fora de usuarios, porque a aluna lê o próprio cadastro e este dado é só da equipe (D83). Devolve o erro, se houver. */
async function salvarLimite(sb: Awaited<ReturnType<typeof supabaseServidor>>, id: string, bpm: number | null, por: string): Promise<string | null> {
  const { error } = bpm === null
    ? await sb.from('limites_bpm').delete().eq('usuario_id', id)
    : await sb.from('limites_bpm').upsert({ usuario_id: id, bpm, registrado_por: por });
  return error ? mensagemErroBanco(error) : null;
}

/** Envia a foto para o bucket privado e grava o caminho em usuarios.foto_url. */
export async function enviarFoto(id: string, _: EstadoForm, form: FormData): Promise<EstadoForm> {
  esquecerUsuarios(); // confere o perfil no banco, não na memória
  const eu = await exigirEquipe();
  const arquivo = form.get('foto');
  if (!(arquivo instanceof File) || arquivo.size === 0) return { erro: 'Escolha uma foto.' };
  if (arquivo.size > 5 * 1024 * 1024) return { erro: 'A foto deve ter até 5 MB.' };
  const ext = { 'image/jpeg': 'jpg', 'image/png': 'png', 'image/webp': 'webp' }[arquivo.type];
  if (!ext) return { erro: 'Use JPG, PNG ou WebP.' };

  const sb = await supabaseServidor();
  const { data: p } = await sb.from('usuarios').select('foto_url, perfil').eq('id', id).maybeSingle();
  if (!p) return { erro: 'Cadastro não encontrado.' };
  if (eu.perfil !== 'admin' && p.perfil !== 'aluna') return { erro: 'Só o admin altera o cadastro da equipe.' };
  // Nome novo a cada envio, para o navegador não mostrar a foto antiga em cache.
  const caminho = `${eu.academia_id}/${id}-${Date.now()}.${ext}`;
  const { error } = await sb.storage.from('fotos').upload(caminho, arquivo, { contentType: arquivo.type });
  if (error) return { erro: `Não consegui enviar a foto: ${error.message}` };
  const { error: e2 } = await sb.from('usuarios').update({ foto_url: caminho }).eq('id', id);
  esquecerUsuarios();
  if (e2) return { erro: mensagemErroBanco(e2) };
  if (p.foto_url) await sb.storage.from('fotos').remove([p.foto_url]);
  revalidatePath(`/gestao/alunas/${id}`, 'layout');
  return { ok: 'Foto atualizada.' };
}

/**
 * Gera o link de acesso ao app, para enviar pelo WhatsApp: assim não depende do e-mail do Supabase. O login só é criado
 * quando ela confirma nascimento e celular (D61). Um link novo cancela o anterior.
 */
export async function gerarAcesso(id: string, _: EstadoForm): Promise<EstadoForm> {
  esquecerUsuarios(); // confere o perfil no banco, não na memória
  const eu = await exigirEquipe();
  if (!temChaveServico()) return { erro: 'Configure a SUPABASE_SERVICE_ROLE_KEY no servidor (ver README).' };
  const sb = await supabaseServidor();
  const { data: p } = await sb.from('usuarios').select('id, email, celular, nascimento, perfil, ativo').eq('id', id).single();
  if (!p) return { erro: 'Cadastro não encontrado.' };
  if (!p.ativo) return { erro: 'Cadastro inativo.' };
  if (p.perfil !== 'aluna' && eu.perfil !== 'admin') return { erro: 'Só o admin gera acesso para a equipe.' };
  const faltam = [!p.email && 'o e-mail', !p.nascimento && 'a data de nascimento', !p.celular && 'o celular'].filter(Boolean);
  if (faltam.length > 0) return { erro: `Preencha e salve ${faltam.join(' e ')} antes de gerar o link.` };

  const codigo = novoCodigo();
  const agora = Date.now();
  const { error } = await supabaseAdmin().from('links_acesso').upsert({
    usuario_id: p.id,
    codigo_hash: resumoCodigo(codigo),
    erros: 0,
    criado_em: new Date(agora).toISOString(),
    expira_em: new Date(agora + 24 * 3600_000).toISOString(),
  });
  if (error) return { erro: mensagemErroBanco(error) };
  return {
    ok: 'Link criado. Para entrar, ela confirma a data de nascimento e os 4 últimos números do celular.',
    link: `${await origemDoSite()}/auth/confirmar?c=${codigo}`,
    celular: p.celular,
  };
}

/** Termo assinado em papel (aceito) ou retirada pedida na recepção (D45). */
export async function registrarTermo(id: string, aceito: boolean, _: EstadoForm, form: FormData): Promise<EstadoForm> {
  await exigirEquipe();
  const sb = await supabaseServidor();
  const { error } = await sb.rpc('equipe_registrar_termo', {
    p_usuario: id,
    p_aceito: aceito,
    p_responsavel: String(form.get('responsavel') ?? '').trim() || null,
  });
  if (error) return { erro: mensagemErroBanco(error) };
  revalidatePath('/gestao/alunas');
  revalidatePath(`/gestao/alunas/${id}`, 'layout');
  return { ok: 'Registrado.' };
}

/** Atende ao pedido de exclusão feito pela aluna (só admin; conferido também no banco). */
export async function apagarDados(id: string, _: EstadoForm): Promise<EstadoForm> {
  await exigirAdmin();
  const sb = await supabaseServidor();
  const { error } = await sb.rpc('admin_apagar_dados', { p_usuario: id });
  if (error) return { erro: mensagemErroBanco(error) };
  revalidatePath('/gestao', 'layout');
  return { ok: 'Dados apagados.' };
}

/** Apaga de vez uma aluna inativa, sem esperar os 30 dias (D55). Só admin; conferido também no banco. */
export async function apagarAluna(id: string, _: EstadoForm): Promise<EstadoForm> {
  esquecerUsuarios(); // confere o perfil no banco, não na memória
  await exigirAdmin();
  const sb = await supabaseServidor();
  const { error } = await sb.rpc('admin_apagar_aluna', { p_usuario: id });
  if (error) return { erro: mensagemErroBanco(error) };
  esquecerUsuarios();
  // Foto e login saem já; se falhar, a rotina diária tenta de novo.
  if (temChaveServico()) await limparRestos(supabaseAdmin()).catch((e) => console.error('[exclusao]', e));
  revalidatePath('/gestao', 'layout');
  redirect('/gestao/alunas?ver=inativas');
}
