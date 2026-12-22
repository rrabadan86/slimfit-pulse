import Link from 'next/link';
import { redirect } from 'next/navigation';
import { situacaoGoogle } from '@/lib/google';
import { opcoesClaims } from '@/lib/supabase/memoria';
import { supabaseServidor } from '@/lib/supabase/server';
import { entrarComGoogle } from './actions';
import { FormularioLogin } from './formulario';

const AVISOS: Record<string, string> = {
  link: 'O link de acesso expirou ou já foi usado. Peça um novo na recepção.',
  google: 'Não deu para entrar com o Google. Tente de novo.',
  recepcao: 'Este login não está ligado a um cadastro ativo. Fale com a recepção da SlimFit.',
};

export default async function Login({ searchParams }: { searchParams: Promise<{ volta?: string; erro?: string }> }) {
  const { volta, erro } = await searchParams;
  const aviso = AVISOS[erro ?? ''] ?? (await semCadastro());
  return (
    <main className="mx-auto flex min-h-dvh max-w-sm flex-col justify-center gap-7 px-6 py-8">
      <div>
        <p className="font-bold text-2xl text-rosa">slimfit</p>
        <h1 className="mt-2 text-3xl font-bold">Entrar</h1>
        <p className="mt-1 text-sm text-suave">Sua aula, seus batimentos e seus resultados.</p>
      </div>
      {aviso && (
        <p role="alert" className="rounded-xl bg-yellow-400/15 p-3 text-sm text-yellow-200">
          {aviso}
        </p>
      )}
      <form action={entrarComGoogle}>
        <button type="submit" className="flex h-12 w-full items-center justify-center gap-3 rounded-xl bg-white font-bold text-stone-900">
          <LogoGoogle />
          Entrar com Google
        </button>
        <p className="mt-2 text-center text-sm text-suave">Primeira vez? Use a sua conta do Google para pedir acesso.</p>
      </form>
      <div className="flex items-center gap-3 text-xs text-suave">
        <span className="h-px flex-1 bg-borda" /> ou com e-mail e senha <span className="h-px flex-1 bg-borda" />
      </div>
      <FormularioLogin volta={volta ?? '/'} />
      <Link href="/privacidade" className="mx-auto flex min-h-11 items-center text-sm text-suave underline">
        Política de privacidade
      </Link>
    </main>
  );
}

/** Já entrou, mas ainda não tem cadastro: volta ao pedido de acesso, ou explica o que fazer. */
async function semCadastro(): Promise<string | null> {
  const sb = await supabaseServidor();
  const { data } = await sb.auth.getClaims(undefined, opcoesClaims());
  if (!data?.claims?.sub) return null;
  const s = await situacaoGoogle(sb).catch(() => 'ok');
  if (s === 'recepcao') return AVISOS.recepcao!;
  if (s !== 'ok') redirect('/pedir-acesso');
  return null;
}

function LogoGoogle() {
  return (
    <svg aria-hidden width="20" height="20" viewBox="0 0 48 48">
      <path fill="#EA4335" d="M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z" />
      <path fill="#4285F4" d="M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.26 5.48-4.78 7.18l7.73 6c4.51-4.18 7.09-10.36 7.09-17.65z" />
      <path fill="#FBBC05" d="M10.53 28.59c-.48-1.45-.76-2.99-.76-4.59s.27-3.14.76-4.59l-7.98-6.19C.92 16.46 0 20.12 0 24c0 3.88.92 7.54 2.56 10.78l7.97-6.19z" />
      <path fill="#34A853" d="M24 48c6.48 0 11.93-2.13 15.89-5.81l-7.73-6c-2.15 1.45-4.92 2.3-8.16 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48z" />
    </svg>
  );
}
