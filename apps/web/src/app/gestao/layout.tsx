import { sair } from '../login/actions';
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
  { href: '/gestao/configuracoes/app-tv', rotulo: 'App da TV' },
];

export default async function LayoutGestao({ children }: { children: React.ReactNode }) {
  const u = await exigirEquipe();
  const secoes = u.perfil === 'admin' ? [...SECOES, ...SECOES_ADMIN] : SECOES;
  return (
    <div className="flex min-h-dvh flex-col md:flex-row">
      <nav aria-label="Gestão" className="flex flex-col gap-1 border-b border-borda bg-superficie p-4 md:w-60 md:border-b-0 md:border-r">
        <p className="mb-2 text-xl font-bold text-rosa md:mb-4">
          slimfit <span className="text-sm font-semibold text-suave">gestão</span>
        </p>
        <MenuGestao secoes={secoes} />
        <form action={sair} className="md:mt-auto">
          <p className="px-3 pt-4 text-xs text-suave">
            {u.nome} · {u.perfil === 'admin' ? 'admin' : 'professora'}
          </p>
          <button type="submit" className="w-full rounded-lg px-3 py-2 text-left text-sm text-suave hover:bg-fundo">
            Sair
          </button>
        </form>
      </nav>
      <main className="flex-1 p-5 md:p-8">{children}</main>
    </div>
  );
}
