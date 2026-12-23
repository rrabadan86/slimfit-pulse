import { createServerClient, type CookieOptions } from '@supabase/ssr';
import { NextResponse, type NextRequest } from 'next/server';
import { decidirAcesso } from './lib/permissoes';
import { lembrarUsuario, opcoesClaims, type UsuarioAtual } from './lib/supabase/memoria';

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
  const { data } = await sb.auth.getClaims(undefined, opcoesClaims());
  // Plano B: se a verificação local não der certo, confere no Supabase como antes.
  const sub = data?.claims?.sub ?? (await sb.auth.getUser()).data.user?.id;
  let u: UsuarioAtual | null = null;
  if (sub && decidirAcesso(caminho, 'admin').tipo !== 'livre') {
    // Guardado por alguns minutos e dividido com as páginas (D49).
    u = await lembrarUsuario(sub, async () => {
      const { data: d } = await sb.from('usuarios').select('id, academia_id, perfil, treina, nome, foto_url').eq('auth_user_id', sub).maybeSingle();
      return d as UsuarioAtual | null;
    });
  }

  const acesso = decidirAcesso(caminho, u?.perfil ?? null, u?.treina);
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
  // No mesmo processo das páginas: divide com elas a memória e as conexões abertas (D49).
  runtime: 'nodejs',
  matcher: ['/((?!_next/static|_next/image|favicon.ico|icon.svg|manifest.webmanifest|sw.js|offline.html).*)'],
};
