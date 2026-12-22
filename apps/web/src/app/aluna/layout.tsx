import Link from 'next/link';
import { redirect } from 'next/navigation';
import { BarraNavegacao } from '@/components/barraNavegacao';
import { usuarioAtual } from '@/lib/supabase/server';
import { FotoTopo } from './fotoTopo';
import { MenuAluna } from './menu';

/** App da aluna (D34): tela de celular, menu embaixo. */
export default async function LayoutAluna({ children }: { children: React.ReactNode }) {
  const u = await usuarioAtual();
  if (!u) redirect('/login?volta=/aluna');
  return (
    <div className="mx-auto flex min-h-dvh max-w-md flex-col px-5 pb-[calc(6rem+env(safe-area-inset-bottom))] pt-[calc(1.5rem+env(safe-area-inset-top))]">
      <BarraNavegacao />
      <header className="mb-5 flex h-9 items-center justify-between">
        <p className="text-2xl font-extrabold tracking-tight text-rosa">slimfit</p>
        <div className="flex items-center gap-4">
          {u.perfil !== 'aluna' && (
            <Link href="/gestao" className="flex min-h-11 items-center text-sm font-semibold text-suave">
              ← Gestão
            </Link>
          )}
          <FotoTopo u={u} />
        </div>
      </header>
      <main className="flex flex-1 flex-col gap-5">{children}</main>
      <MenuAluna />
    </div>
  );
}
