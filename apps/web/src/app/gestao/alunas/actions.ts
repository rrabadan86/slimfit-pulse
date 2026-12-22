'use server';
import { revalidatePath } from 'next/cache';
import { redirect } from 'next/navigation';
import { exigirAdmin, exigirEquipe, mensagemErroBanco, origemDoSite, type EstadoForm } from '@/lib/gestao';
import { limparRestos } from '@/lib/exclusaoRotina';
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
  const dados = { ...r.data, perfil: eu.perfil === 'admin' ? r.data.perfil : 'aluna', treina: eu.perfil === 'admin' ? r.data.treina : true };
  const sb = await supabaseServidor();

  if (!id) {
    const { data, error } = await sb
      .from('usuarios')
      .insert({ ...dados, academia_id: eu.academia_id })
      .select('id')
      .single();
    if (error) return { erro: mensagemErroBanco(error) };
    revalidatePath('/gestao/alunas');
    redirect(`/gestao/alunas/${data.id}/editar?criada=1`);
  }

  const { data: antes } = await sb.from('usuarios').select('email, auth_user_id').eq('id', id).single();
  if (id === eu.id && dados.perfil !== eu.perfil) return { erro: 'Você não pode mudar o seu próprio perfil.' };
  const { error } = await sb.from('usuarios').update(dados).eq('id', id);
  esquecerUsuarios();
  if (error) return { erro: mensagemErroBanco(error) };

  // Mudou o e-mail de quem já tem acesso: atualiza o login também.
  if (antes?.auth_user_id && dados.email && dados.email !== antes.email && temChaveServico()) {
    const { error: e2 } = await supabaseAdmin().auth.admin.updateUserById(antes.auth_user_id, {
      email: dados.email,
      email_confirm: true,
    });
    if (e2) return { erro: `Cadastro salvo, mas o e-mail de login não mudou: ${e2.message}` };
  }
  revalidatePath('/gestao/alunas');
  revalidatePath(`/gestao/alunas/${id}`, 'layout');
  return { ok: 'Salvo.' };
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
  const { data: p } = await sb.from('usuarios').select('foto_url').eq('id', id).single();
  // Nome novo a cada envio, para o navegador não mostrar a foto antiga em cache.
  const caminho = `${eu.academia_id}/${id}-${Date.now()}.${ext}`;
  const { error } = await sb.storage.from('fotos').upload(caminho, arquivo, { contentType: arquivo.type });
  if (error) return { erro: `Não consegui enviar a foto: ${error.message}` };
  const { error: e2 } = await sb.from('usuarios').update({ foto_url: caminho }).eq('id', id);
  esquecerUsuarios();
  if (e2) return { erro: mensagemErroBanco(e2) };
  if (p?.foto_url) await sb.storage.from('fotos').remove([p.foto_url]);
  revalidatePath(`/gestao/alunas/${id}`, 'layout');
  return { ok: 'Foto atualizada.' };
}

/**
 * Gera o link de acesso ao app: cria o login (convite) ou, se ele já existir,
 * um link para definir nova senha. O link é mostrado na tela para ser enviado
 * pelo WhatsApp: assim não depende do envio de e-mail do Supabase.
 */
export async function gerarAcesso(id: string, _: EstadoForm): Promise<EstadoForm> {
  esquecerUsuarios(); // confere o perfil no banco, não na memória
  const eu = await exigirEquipe();
  if (!temChaveServico()) return { erro: 'Configure a SUPABASE_SERVICE_ROLE_KEY no servidor (ver README).' };
  const sb = await supabaseServidor();
  const { data: p } = await sb.from('usuarios').select('id, email, perfil, ativo').eq('id', id).single();
  if (!p) return { erro: 'Cadastro não encontrado.' };
  if (!p.email) return { erro: 'Cadastre o e-mail antes de gerar o acesso.' };
  if (!p.ativo) return { erro: 'Cadastro inativo.' };
  if (p.perfil !== 'aluna' && eu.perfil !== 'admin') return { erro: 'Só o admin gera acesso para a equipe.' };

  const admin = supabaseAdmin();
  let tipo: 'invite' | 'recovery' = 'invite';
  let r = await admin.auth.admin.generateLink({ type: 'invite', email: p.email });
  if (r.error) {
    tipo = 'recovery';
    r = await admin.auth.admin.generateLink({ type: 'recovery', email: p.email });
  }
  if (r.error || !r.data.user) return { erro: `Não consegui gerar o acesso: ${r.error?.message ?? 'sem usuário'}` };

  const authId = r.data.user.id;
  const { data: outro } = await admin
    .from('usuarios')
    .select('nome')
    .eq('auth_user_id', authId)
    .neq('id', p.id)
    .maybeSingle();
  if (outro) return { erro: `Este e-mail já é o login de ${outro.nome}.` };
  const { error } = await admin.from('usuarios').update({ auth_user_id: authId }).eq('id', p.id);
  esquecerUsuarios();
  if (error) return { erro: mensagemErroBanco(error) };

  const link = `${await origemDoSite()}/auth/confirmar?token_hash=${encodeURIComponent(r.data.properties.hashed_token)}&type=${tipo}`;
  revalidatePath('/gestao/alunas');
  return {
    ok: tipo === 'invite' ? 'Acesso criado. Envie o link para ela criar a senha.' : 'Ela já tinha acesso: este link é para definir uma nova senha.',
    link,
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
