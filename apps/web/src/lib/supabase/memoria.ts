/**
 * O que o servidor guarda por alguns minutos para não atravessar a rede a cada tela (D49).
 * Fica em `globalThis` porque o middleware e as páginas são pacotes separados no mesmo processo.
 * A RLS não passa por aqui: o banco confere a permissão em toda consulta.
 */
import type { JWK } from '@supabase/supabase-js';
import type { Perfil } from '@slimfit/shared';

export interface UsuarioAtual {
  id: string;
  academia_id: string;
  perfil: Perfil;
  /** Faz aula com pulseira (D60): aluna sempre; equipe, quando marcado. */
  treina: boolean;
  nome: string;
  foto_url: string | null;
}

const VALE_MS = 5 * 60_000;
const MAXIMO = 2000;
type Memoria = { usuarios: Map<string, { u: UsuarioAtual; ate: number }>; jwks?: { keys: JWK[] }; urls: Map<string, { url: string; ate: number }> };
const g = globalThis as typeof globalThis & { __slimfit?: Memoria };
const memoria: Memoria = (g.__slimfit ??= { usuarios: new Map(), urls: new Map() });

/** Cadastro ligado ao login `sub`. "Sem cadastro" nunca é guardado: o acesso pode estar sendo criado agora. */
export async function lembrarUsuario(sub: string, buscar: () => Promise<UsuarioAtual | null>, agora = Date.now()): Promise<UsuarioAtual | null> {
  const guardado = memoria.usuarios.get(sub);
  if (guardado && guardado.ate > agora) return guardado.u;
  const u = await buscar();
  if (!u) {
    memoria.usuarios.delete(sub);
    return null;
  }
  if (memoria.usuarios.size >= MAXIMO) memoria.usuarios.clear();
  memoria.usuarios.set(sub, { u, ate: agora + VALE_MS });
  return u;
}

/** Depois de mudar cadastro, perfil ou foto; e antes de usar a chave de serviço. */
export const esquecerUsuarios = () => memoria.usuarios.clear();

/** URL assinada de uma foto (vale 1 h; guardada por meia, para chegar à tela com folga). */
export function urlLembrada(caminho: string, agora = Date.now()): string | undefined {
  const g = memoria.urls.get(caminho);
  return g && g.ate > agora ? g.url : undefined;
}
export function lembrarUrl(caminho: string, url: string, agora = Date.now()) {
  if (memoria.urls.size >= MAXIMO) memoria.urls.clear();
  memoria.urls.set(caminho, { url, ate: agora + 30 * 60_000 });
}

/** Chaves públicas que conferem o login; se faltar a chave certa, o cliente do Supabase busca sozinho. */
export const opcoesClaims = () => (memoria.jwks ? { jwks: memoria.jwks } : undefined);
export const guardarJwks = (jwks: { keys: JWK[] } | undefined) => {
  memoria.jwks = jwks;
};
