import { redirect } from 'next/navigation';
import { usuarioAtual } from '@/lib/supabase/server';
import { MenuAluna } from './menu';

/** App da aluna (D34): tela de celular, menu embaixo. */
export default async function LayoutAluna({ children }: { children: React.ReactNode }) {
  const u = await usuarioAtual();
  if (!u) redirect('/login?volta=/aluna');
  return (
    <div className="mx-auto flex min-h-dvh max-w-md flex-col px-5 pb-24 pt-6">
      <header className="mb-6 flex items-center justify-between">
        <p className="text-2xl font-extrabold tracking-tight text-rosa">slimfit</p>
        <p className="text-sm text-suave">Olá, {u.nome.split(' ')[0]}</p>
      </header>
      <main className="flex flex-1 flex-col gap-5">{children}</main>
      <MenuAluna />
    </div>
  );
}
