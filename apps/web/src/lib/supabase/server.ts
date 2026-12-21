import { createServerClient, type CookieOptions } from '@supabase/ssr';

type CookieParaGravar = { name: string; value: string; options: CookieOptions };
import { cookies } from 'next/headers';
import { cache } from 'react';
import type { Perfil } from '@slimfit/shared';
import { SUPABASE_ANON_KEY, SUPABASE_URL } from '../env';

/** Cliente Supabase para Server Components e Server Actions (sessão via cookies). */
export async function supabaseServidor() {
  const store = await cookies();
  return createServerClient(SUPABASE_URL(), SUPABASE_ANON_KEY(), {
    cookies: {
      getAll: () => store.getAll(),
      setAll: (lista: CookieParaGravar[]) => {
        try {
          for (const { name, value, options } of lista) store.set(name, value, options);
        } catch {
          // Em Server Components os cookies são somente leitura; o middleware renova a sessão.
        }
      },
    },
  });
}

export interface UsuarioAtual {
  id: string;
  academia_id: string;
  perfil: Perfil;
  nome: string;
  foto_url: string | null;
}

/**
 * Cadastro do usuário logado (RLS: cada um lê o próprio registro).
 * `getClaims` confere o token localmente (chave assimétrica do projeto), sem ida ao Supabase;
 * `cache` faz layout e página da mesma requisição dividirem uma só consulta.
 */
export const usuarioAtual = cache(async (): Promise<UsuarioAtual | null> => {
  const sb = await supabaseServidor();
  const { data: auth } = await sb.auth.getClaims();
  const sub = auth?.claims?.sub ?? (await sb.auth.getUser()).data.user?.id;
  if (!sub) return null;
  const { data } = await sb
    .from('usuarios')
    .select('id, academia_id, perfil, nome, foto_url')
    .eq('auth_user_id', sub)
    .maybeSingle();
  return (data as UsuarioAtual | null) ?? null;
});
