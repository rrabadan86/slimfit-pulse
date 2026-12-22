'use server';
import { revalidatePath } from 'next/cache';
import { redirect } from 'next/navigation';
import { mensagemErroBanco, type EstadoForm } from '@/lib/gestao';
import { esquecerUsuarios } from '@/lib/supabase/memoria';
import { supabaseServidor, usuarioAtual } from '@/lib/supabase/server';
import { esquemaMeuPerfil, primeiroErro } from '@/lib/validacao';

/** A aluna muda os próprios dados; o banco só aceita o que é dela para mudar (D51). */
export async function salvarMeuPerfil(_: EstadoForm, form: FormData): Promise<EstadoForm> {
  const r = esquemaMeuPerfil.safeParse(Object.fromEntries(form));
  if (!r.success) return { erro: primeiroErro(r.error) };
  const { nome, altura_cm, peso_kg, nascimento, sexo } = r.data;
  const sb = await supabaseServidor();
  const { error } = await sb.rpc('aluna_salvar_perfil', {
    p_nome: nome, p_altura: altura_cm, p_peso: peso_kg, p_nascimento: nascimento, p_sexo: sexo,
  });
  if (error) return { erro: mensagemErroBanco(error) };
  esquecerUsuarios();
  revalidatePath('/aluna', 'layout');
  redirect('/aluna/perfil');
}

/** Recebe a foto já reduzida pelo celular (JPEG), guarda no bucket privado e apaga a anterior. */
export async function trocarMinhaFoto(form: FormData): Promise<EstadoForm> {
  const u = await usuarioAtual();
  if (!u) return { erro: 'Entre de novo no app.' };
  const arquivo = form.get('foto');
  if (!(arquivo instanceof File) || arquivo.type !== 'image/jpeg' || arquivo.size === 0 || arquivo.size > 5 * 1024 * 1024) {
    return { erro: 'Não consegui ler essa foto. Tente outra.' };
  }
  const sb = await supabaseServidor();
  const caminho = `${u.academia_id}/${u.id}-${Date.now()}.jpg`;
  const { error } = await sb.storage.from('fotos').upload(caminho, arquivo, { contentType: 'image/jpeg' });
  if (error) return { erro: 'Não consegui enviar a foto. Tente de novo.' };
  const { data: antes } = await sb.from('usuarios').select('foto_url').eq('id', u.id).maybeSingle();
  const { error: e2 } = await sb.rpc('aluna_trocar_foto', { p_caminho: caminho });
  if (e2) {
    await sb.storage.from('fotos').remove([caminho]);
    return { erro: mensagemErroBanco(e2) };
  }
  if (antes?.foto_url) await sb.storage.from('fotos').remove([antes.foto_url]);
  esquecerUsuarios();
  revalidatePath('/aluna', 'layout');
  return { ok: 'Foto atualizada.' };
}
