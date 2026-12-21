'use server';
import { redirect } from 'next/navigation';
import { supabaseServidor } from '@/lib/supabase/server';

export async function entrar(_: { erro?: string } | undefined, form: FormData) {
  const email = String(form.get('email') ?? '').trim();
  const senha = String(form.get('senha') ?? '');
  const volta = String(form.get('volta') ?? '/');
  if (!email || !senha) return { erro: 'Informe e-mail e senha.' };

  const sb = await supabaseServidor();
  const { error } = await sb.auth.signInWithPassword({ email, password: senha });
  if (error) return { erro: 'E-mail ou senha inválidos.' };
  redirect(volta.startsWith('/') && !volta.startsWith('//') ? volta : '/');
}

export async function sair() {
  const sb = await supabaseServidor();
  await sb.auth.signOut();
  redirect('/login');
}
