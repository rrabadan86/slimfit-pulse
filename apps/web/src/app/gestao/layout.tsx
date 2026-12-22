import { Suspense } from 'react';
import { BarraNavegacao } from '@/components/barraNavegacao';
import { exigirEquipe } from '@/lib/gestao';
import { MenuGestao } from './menu';

const SECOES = [
  { href: '/gestao', rotulo: 'Início', exato: true },
  { href: '/gestao/alunas', rotulo: 'Alunas' },
  { href: '/gestao/horarios', rotulo: 'Horários' },
];
const SECOES_ADMIN = [
  { href: '/gestao/configuracoes/tipos-aula', rotulo: 'Tipos de aula' },
  { href: '/gestao/configuracoes/pulseiras', rotulo: 'Pulseiras' },
  { href: '/gestao/configuracoes/termo', rotulo: 'Termo' },
  { href: '/gestao/configuracoes/app-tv', rotulo: 'App da TV' },
];

export default async function LayoutGestao({ children }: { children: React.ReactNode }) {
  const u = await exigirEquipe();
  const secoes = u.perfil === 'admin' ? [...SECOES, ...SECOES_ADMIN] : SECOES;
  return (
    <div className="flex min-h-dvh flex-col lg:flex-row">
      <Suspense>
        <BarraNavegacao />
      </Suspense>
      <MenuGestao secoes={secoes}>
        <form action="/sair" method="post" className="flex items-center justify-between gap-3 border-t border-borda pt-3 lg:mt-auto lg:flex-col lg:items-stretch lg:gap-1">
          <p className="min-w-0 truncate px-3 text-xs text-suave">
            {u.nome} · {u.perfil === 'admin' ? 'admin' : 'professora'}
          </p>
          <button type="submit" className="h-11 shrink-0 rounded-lg px-3 text-left text-sm font-semibold text-suave hover:bg-fundo">
            Sair
          </button>
        </form>
      </MenuGestao>
      <main className="print:!p-0 min-w-0 flex-1 p-4 pb-[calc(2rem+env(safe-area-inset-bottom))] sm:p-6 lg:p-8">{children}</main>
    </div>
  );
}
