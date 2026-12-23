'use server';
import { redirect } from 'next/navigation';
import { origemDoSite } from '@/lib/gestao';
import { caminhoInterno } from '@/lib/permissoes';
import { supabaseServidor } from '@/lib/supabase/server';

export async function entrar(_: { erro?: string } | undefined, form: FormData) {
  const email = String(form.get('email') ?? '').trim();
  const senha = String(form.get('senha') ?? '');
  const volta = String(form.get('volta') ?? '/');
  if (!email || !senha) return { erro: 'Informe e-mail e senha.' };

  const sb = await supabaseServidor();
  const { error } = await sb.auth.signInWithPassword({ email, password: senha });
  if (error) return { erro: 'E-mail ou senha inválidos.' };
  redirect(caminhoInterno(volta));
}

/** Leva à tela do Google; a volta é em /auth/google. */
export async function entrarComGoogle() {
  const sb = await supabaseServidor();
  const { data, error } = await sb.auth.signInWithOAuth({
    provider: 'google',
    options: {
      redirectTo: `${await origemDoSite()}/auth/google`,
      // Deixa escolher a conta: em aparelho dividido, o Google entraria sozinho na última usada.
      queryParams: { prompt: 'select_account' },
    },
  });
  redirect(error || !data.url ? '/login?erro=google' : data.url);
}
