import { NextResponse, type NextRequest } from 'next/server';
import type { EmailOtpType } from '@supabase/supabase-js';
import { supabaseServidor } from '@/lib/supabase/server';

/**
 * Destino do link de acesso gerado na gestão (convite ou nova senha). Valida o
 * token no servidor, grava a sessão nos cookies e leva para "Definir senha".
 */
export async function GET(req: NextRequest) {
  const token = req.nextUrl.searchParams.get('token_hash');
  const tipo = req.nextUrl.searchParams.get('type') as EmailOtpType | null;
  const destino = req.nextUrl.clone();
  destino.search = '';

  if (token && (tipo === 'invite' || tipo === 'recovery')) {
    const sb = await supabaseServidor();
    const { error } = await sb.auth.verifyOtp({ type: tipo, token_hash: token });
    if (!error) {
      destino.pathname = '/definir-senha';
      return NextResponse.redirect(destino);
    }
  }
  destino.pathname = '/login';
  destino.searchParams.set('erro', 'link');
  return NextResponse.redirect(destino);
}
