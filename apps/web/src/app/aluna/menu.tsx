'use client';
import Link from 'next/link';
import { usePathname } from 'next/navigation';

const ITENS = [
  {
    href: '/aluna',
    rotulo: 'Aula',
    ativo: (c: string) => c === '/aluna' || c.startsWith('/aluna/resumo'),
    icone: <path d="M20.8 5.6a5.4 5.4 0 0 0-7.7 0L12 6.7l-1.1-1.1a5.4 5.4 0 0 0-7.7 7.7L12 22l8.8-8.7a5.4 5.4 0 0 0 0-7.7Z" />,
  },
  {
    href: '/aluna/historico',
    rotulo: 'Histórico',
    ativo: (c: string) => c.startsWith('/aluna/historico'),
    icone: <path d="M5 21v-7M12 21V4M19 21V10" />,
  },
  {
    href: '/aluna/perfil',
    rotulo: 'Perfil',
    ativo: (c: string) => c.startsWith('/aluna/perfil') || c.startsWith('/aluna/termo'),
    icone: (
      <>
        <circle cx="12" cy="8" r="4" />
        <path d="M4 21a8 8 0 0 1 16 0" />
      </>
    ),
  },
];

/** Menu fixo embaixo. "Sair" fica no Perfil, para não deslogar com um toque errado (D44). */
export function MenuAluna() {
  const caminho = usePathname();
  if (caminho === '/aluna/medidas') return null; // uma pergunta só, sem distração (D54)
  return (
    <nav
      aria-label="App da aluna"
      className="fixed inset-x-0 bottom-0 z-20 border-t border-borda bg-superficie pb-[env(safe-area-inset-bottom)]"
    >
      <div className="mx-auto flex max-w-md">
        {ITENS.map((i) => (
          <Link
            key={i.href}
            href={i.href}
            prefetch // a tela inteira, com dados: o toque no menu responde na hora (D49)
            aria-current={i.ativo(caminho) ? 'page' : undefined}
            className={`flex h-16 flex-1 flex-col items-center justify-center gap-1 text-xs font-bold ${i.ativo(caminho) ? 'text-rosa' : 'text-suave'}`}
          >
            <svg aria-hidden width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
              {i.icone}
            </svg>
            {i.rotulo}
          </Link>
        ))}
      </div>
    </nav>
  );
}
