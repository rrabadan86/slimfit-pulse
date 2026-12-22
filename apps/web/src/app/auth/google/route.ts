import { NextResponse, type NextRequest } from 'next/server';
import { trazerFotoGoogle } from '@/lib/fotoGoogle';
import { situacaoGoogle } from '@/lib/google';
import { supabaseAdmin, temChaveServico } from '@/lib/supabase/admin';
import { esquecerUsuarios } from '@/lib/supabase/memoria';
import { supabaseServidor } from '@/lib/supabase/server';

// Endereço relativo: atrás do proxy da VPS o host interno não é o do site.
const ir = (caminho: string) => new NextResponse(null, { status: 303, headers: { Location: caminho } });

/** Volta do Google: troca o código pela sessão e leva ao app, ou ao pedido de acesso (D52). */
export async function GET(req: NextRequest) {
  const codigo = req.nextUrl.searchParams.get('code');
  if (!codigo) return ir('/login?erro=google'); // desistiu na tela do Google, ou o Supabase recusou
  const sb = await supabaseServidor();
  const { data, error } = await sb.auth.exchangeCodeForSession(codigo);
  if (error) {
    console.error('[google] troca do código falhou:', error.code ?? error.message);
    return ir('/login?erro=google');
  }
  try {
    if ((await situacaoGoogle(sb)) !== 'ok') return ir('/pedir-acesso');
    if (temChaveServico() && (await trazerFotoGoogle(supabaseAdmin(), data.user.id))) esquecerUsuarios();
    return ir('/');
  } catch (e) {
    console.error('[google]', e);
    return ir('/pedir-acesso');
  }
}
