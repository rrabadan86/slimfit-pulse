import type { SupabaseClient, UserIdentity } from '@supabase/supabase-js';

const LADO = 400;
const MAXIMO = 5 * 1024 * 1024;
const EXTENSAO: Record<string, string> = { 'image/jpeg': 'jpg', 'image/png': 'png', 'image/webp': 'webp' };

/** Endereço da foto na conta Google, maior que os 96 px que ele manda. Só aceita o servidor de imagens do Google. */
export function enderecoFoto(identidades: Pick<UserIdentity, 'provider' | 'identity_data'>[] | undefined): string | null {
  const dados = identidades?.find((i) => i.provider === 'google')?.identity_data;
  const url = dados?.avatar_url ?? dados?.picture;
  if (typeof url !== 'string' || !URL.canParse(url)) return null;
  const u = new URL(url);
  if (u.protocol !== 'https:' || !u.hostname.endsWith('.googleusercontent.com')) return null;
  return u.href.replace(/=s\d+(-c)?$/, `=s${LADO}-c`);
}

/**
 * Copia a foto do Google para o cadastro que está sem foto (D58). Nunca troca uma foto que já existe.
 * `sb` usa a chave de serviço. Falhar aqui não atrapalha o login: tenta de novo na próxima entrada com o Google.
 */
export async function trazerFotoGoogle(sb: SupabaseClient, login: string): Promise<boolean> {
  try {
    const { data: u } = await sb.from('usuarios').select('id, academia_id').eq('auth_user_id', login).is('foto_url', null).maybeSingle();
    if (!u) return false;
    const { data } = await sb.auth.admin.getUserById(login);
    const url = enderecoFoto(data.user?.identities);
    if (!url) return false;
    const r = await fetch(url, { redirect: 'error', cache: 'no-store', signal: AbortSignal.timeout(4000) });
    const tipo = r.headers.get('content-type')?.split(';')[0] ?? '';
    const imagem = r.ok && EXTENSAO[tipo] ? await r.arrayBuffer() : null;
    if (!imagem || imagem.byteLength === 0 || imagem.byteLength > MAXIMO) throw new Error(`resposta ${r.status} ${tipo}`);
    const fotos = sb.storage.from('fotos');
    const caminho = `${u.academia_id}/${u.id}-${Date.now()}.${EXTENSAO[tipo]}`;
    const { error } = await fotos.upload(caminho, imagem, { contentType: tipo });
    if (error) throw error;
    // Se ela enviou uma foto nesse meio-tempo, vale a dela.
    const { data: gravou, error: e2 } = await sb.from('usuarios').update({ foto_url: caminho }).eq('id', u.id).is('foto_url', null).select('id');
    if (e2 || !gravou?.length) {
      await fotos.remove([caminho]);
      if (e2) throw e2;
      return false;
    }
    return true;
  } catch (e) {
    console.error('[google] não trouxe a foto:', (e as Error).message);
    return false;
  }
}
