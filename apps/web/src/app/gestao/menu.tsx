'use client';
import Link from 'next/link';
import { usePathname } from 'next/navigation';
import { useState } from 'react';

type Secao = { href: string; rotulo: string; exato?: boolean };

/** Lateral no computador; no celular e no tablet, uma barra fina com o menu recolhido (D44). */
export function MenuGestao({ secoes, children }: { secoes: Secao[]; children: React.ReactNode }) {
  const caminho = usePathname();
  const [aberto, setAberto] = useState(false);
  const eAtivo = (s: Secao) => (s.exato ? caminho === s.href : caminho === s.href || caminho.startsWith(s.href + '/'));
  const atual = secoes.find(eAtivo);
  return (
    <nav
      aria-label="Gestão"
      className="sticky top-0 z-20 flex print:hidden shrink-0 flex-col border-b border-borda bg-superficie px-4 pt-[env(safe-area-inset-top)] lg:h-dvh lg:w-60 lg:border-b-0 lg:border-r lg:p-4"
    >
      <div className="flex h-14 items-center justify-between lg:mb-2">
        <p className="text-xl font-bold text-rosa">
          slimfit <span className="text-sm font-semibold text-suave">{atual && !aberto ? <span className="lg:hidden">{atual.rotulo}</span> : null}<span className={atual && !aberto ? 'hidden lg:inline' : ''}>gestão</span></span>
        </p>
        <button
          type="button"
          aria-expanded={aberto}
          aria-controls="menu-gestao"
          onClick={() => setAberto((a) => !a)}
          className="-mr-2 flex h-11 items-center gap-2 rounded-lg px-3 text-sm font-semibold lg:hidden"
        >
          {aberto ? 'Fechar' : 'Menu'}
          <svg aria-hidden width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round">
            <path d={aberto ? 'M6 6l12 12M18 6L6 18' : 'M4 7h16M4 12h16M4 17h16'} />
          </svg>
        </button>
      </div>
      <div id="menu-gestao" className={`${aberto ? 'flex' : 'hidden'} max-h-[calc(100dvh-3.5rem)] flex-1 flex-col gap-1 overflow-y-auto pb-3 lg:flex lg:max-h-none lg:pb-0`}>
        {secoes.map((s) => (
          <Link
            key={s.href}
            href={s.href}
            onClick={() => setAberto(false)}
            aria-current={eAtivo(s) ? 'page' : undefined}
            className={`flex min-h-11 items-center rounded-lg px-3 text-sm font-semibold ${eAtivo(s) ? 'bg-rosa/15 text-rosa' : 'hover:bg-fundo'}`}
          >
            {s.rotulo}
          </Link>
        ))}
        {children}
      </div>
    </nav>
  );
}
