import Link from 'next/link';
import { sair } from '../login/actions';
import { usuarioAtual } from '@/lib/supabase/server';

const SECOES = [
  { href: '/gestao', rotulo: 'Início' },
  { href: '/gestao/alunas', rotulo: 'Alunas' },
  { href: '/gestao/horarios', rotulo: 'Horários' },
  { href: '/gestao/rankings', rotulo: 'Rankings e desafios' },
  { href: '/gestao/equipamento', rotulo: 'Equipamento' },
];
const SECOES_ADMIN = [
  { href: '/gestao/configuracoes/tipos-aula', rotulo: 'Tipos de aula' },
  { href: '/gestao/configuracoes/pulseiras', rotulo: 'Pulseiras' },
];

export default async function LayoutGestao({ children }: { children: React.ReactNode }) {
  const u = await usuarioAtual();
  const secoes = u?.perfil === 'admin' ? [...SECOES, ...SECOES_ADMIN] : SECOES;
  return (
    <div className="flex min-h-dvh">
      <nav aria-label="Gestão" className="flex w-60 flex-col gap-1 border-r border-borda bg-superficie p-4">
        <p className="mb-4 text-xl font-bold text-rosa">slimfit</p>
        {secoes.map((s) => (
          <Link key={s.href} href={s.href} className="rounded-lg px-3 py-2 text-sm font-semibold hover:bg-fundo">
            {s.rotulo}
          </Link>
        ))}
        <form action={sair} className="mt-auto">
          <button type="submit" className="w-full rounded-lg px-3 py-2 text-left text-sm text-suave hover:bg-fundo">
            Sair {u ? `(${u.nome})` : ''}
          </button>
        </form>
      </nav>
      <main className="flex-1 p-8">{children}</main>
    </div>
  );
}
