import { createServerClient, type CookieOptions } from '@supabase/ssr';

type CookieParaGravar = { name: string; value: string; options: CookieOptions };
import { cookies } from 'next/headers';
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
}

/** Cadastro do usuário logado (RLS: cada um lê o próprio registro). */
export async function usuarioAtual(): Promise<UsuarioAtual | null> {
  const sb = await supabaseServidor();
  const { data: auth } = await sb.auth.getUser();
  if (!auth.user) return null;
  const { data } = await sb
    .from('usuarios')
    .select('id, academia_id, perfil, nome')
    .eq('auth_user_id', auth.user.id)
    .maybeSingle();
  return (data as UsuarioAtual | null) ?? null;
}
