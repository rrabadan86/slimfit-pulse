import { createServerClient, type CookieOptions } from '@supabase/ssr';
import { NextResponse, type NextRequest } from 'next/server';
import type { Perfil } from '@slimfit/shared';
import { decidirAcesso } from './lib/permissoes';

type CookieParaGravar = { name: string; value: string; options: CookieOptions };

/**
 * Renova a sessão do Supabase e aplica as permissões por perfil.
 * A RLS no banco continua sendo a proteção real; isto só organiza a navegação.
 */
export async function middleware(req: NextRequest) {
  let res = NextResponse.next({ request: req });
  const url = process.env.NEXT_PUBLIC_SUPABASE_URL;
  const chave = process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY;
  if (!url || !chave) return res;

  const sb = createServerClient(url, chave, {
    cookies: {
      getAll: () => req.cookies.getAll(),
      setAll: (lista: CookieParaGravar[]) => {
        for (const { name, value } of lista) req.cookies.set(name, value);
        res = NextResponse.next({ request: req });
        for (const { name, value, options } of lista) res.cookies.set(name, value, options);
      },
    },
  });

  const caminho = req.nextUrl.pathname;
  // getClaims confere o token localmente (chave assimétrica) e renova a sessão quando precisa:
  // evita uma ida ao Supabase a cada clique.
  const { data } = await sb.auth.getClaims();
  // Plano B: se a verificação local não der certo, confere no Supabase como antes.
  const sub = data?.claims?.sub ?? (await sb.auth.getUser()).data.user?.id;
  let perfil: Perfil | null = null;
  if (sub && decidirAcesso(caminho, 'admin').tipo !== 'livre') {
    const { data: u } = await sb.from('usuarios').select('perfil').eq('auth_user_id', sub).maybeSingle();
    perfil = (u?.perfil as Perfil | undefined) ?? null;
  }

  const acesso = decidirAcesso(caminho, perfil);
  if (acesso.tipo === 'login') {
    const destino = req.nextUrl.clone();
    destino.pathname = '/login';
    destino.searchParams.set('volta', caminho);
    return NextResponse.redirect(destino);
  }
  if (acesso.tipo === 'negado') {
    const destino = req.nextUrl.clone();
    destino.pathname = acesso.destino;
    destino.search = '';
    return NextResponse.redirect(destino);
  }
  return res;
}

export const config = {
  matcher: ['/((?!_next/static|_next/image|favicon.ico|icon.svg|manifest.webmanifest|sw.js).*)'],
};
