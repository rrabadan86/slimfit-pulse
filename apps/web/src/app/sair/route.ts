import { NextResponse } from 'next/server';
import { supabaseServidor } from '@/lib/supabase/server';

/**
 * Sair por um POST comum (formulário HTML), sem Server Action: funciona mesmo com a página
 * aberta desde antes de um deploy, quando o código da ação antiga já não existe no servidor.
 */
export async function POST() {
  const sb = await supabaseServidor();
  await sb.auth.signOut();
  // Endereço relativo: atrás do proxy da VPS o host interno não é o do site.
  return new NextResponse(null, { status: 303, headers: { Location: '/login' } });
}
