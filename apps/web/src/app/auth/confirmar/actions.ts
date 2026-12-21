'use server';
import { redirect } from 'next/navigation';
import type { EmailOtpType } from '@supabase/supabase-js';
import { supabaseServidor } from '@/lib/supabase/server';

/** Valida o token do link de acesso, grava a sessão nos cookies e leva para "Criar sua senha". */
export async function confirmarAcesso(form: FormData) {
  const token = String(form.get('token_hash') ?? '');
  const tipo = String(form.get('type') ?? '') as EmailOtpType;
  if (token && (tipo === 'invite' || tipo === 'recovery')) {
    const sb = await supabaseServidor();
    const { error } = await sb.auth.verifyOtp({ type: tipo, token_hash: token });
    // redirect() do Next usa caminho relativo: atrás do Caddy, nada de "0.0.0.0:3000".
    if (!error) redirect('/definir-senha');
  }
  redirect('/login?erro=link');
}
