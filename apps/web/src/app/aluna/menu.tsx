'use client';
import Link from 'next/link';
import { usePathname } from 'next/navigation';
import { sair } from '../login/actions';

const ITENS = [
  { href: '/aluna', rotulo: 'Aula', ativo: (c: string) => c === '/aluna' || c.startsWith('/aluna/resumo') },
  { href: '/aluna/historico', rotulo: 'Histórico', ativo: (c: string) => c.startsWith('/aluna/historico') },
];

export function MenuAluna() {
  const caminho = usePathname();
  return (
    <nav aria-label="App da aluna" className="fixed inset-x-0 bottom-0 border-t border-borda bg-superficie/95 backdrop-blur">
      <div className="mx-auto flex max-w-md">
        {ITENS.map((i) => (
          <Link
            key={i.href}
            href={i.href}
            aria-current={i.ativo(caminho) ? 'page' : undefined}
            className={`flex-1 py-4 text-center text-sm font-bold ${i.ativo(caminho) ? 'text-rosa' : 'text-suave'}`}
          >
            {i.rotulo}
          </Link>
        ))}
        <form action={sair} className="flex-1">
          <button type="submit" className="w-full py-4 text-sm font-bold text-suave">
            Sair
          </button>
        </form>
      </div>
    </nav>
  );
}
