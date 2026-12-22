import Link from 'next/link';
import { Avatar } from './ui';

export type Opcao = { href: string; rotulo: string; ativo: boolean };

/** Abas de métrica (Pontos / Calorias / Aulas). */
export function Abas({ rotulo, opcoes }: { rotulo: string; opcoes: Opcao[] }) {
  return (
    <nav aria-label={rotulo} className="grid auto-cols-fr grid-flow-col gap-1 rounded-xl bg-fundo p-1">
      {opcoes.map((o) => (
        <Link
          key={o.rotulo}
          href={o.href}
          scroll={false}
          aria-current={o.ativo ? 'true' : undefined}
          className={`flex h-11 items-center justify-center rounded-lg text-sm font-semibold ${o.ativo ? 'border border-rosa bg-rosa/15 text-pink-300' : 'text-zinc-300 hover:bg-superficie'}`}
        >
          {o.rotulo}
        </Link>
      ))}
    </nav>
  );
}

/** Pílulas de período (Semana / Mês / Desde o início). */
export function Pilulas({ rotulo, opcoes }: { rotulo: string; opcoes: Opcao[] }) {
  return (
    <nav aria-label={rotulo} className="flex flex-wrap gap-2">
      {opcoes.map((o) => (
        <Link
          key={o.rotulo}
          href={o.href}
          scroll={false}
          aria-current={o.ativo ? 'true' : undefined}
          className={`flex h-9 items-center rounded-full border px-3.5 text-sm font-semibold ${o.ativo ? 'border-rosa bg-rosa/15 text-pink-300' : 'border-borda text-zinc-300 hover:bg-fundo'}`}
        >
          {o.rotulo}
        </Link>
      ))}
    </nav>
  );
}

const PODIO = ['bg-yellow-400/15 text-yellow-300', 'bg-zinc-400/15 text-zinc-200', 'bg-orange-400/15 text-orange-300'];

/** Linha de ranking: posição, foto, nome e valor. `destaque` marca a aluna que está sendo vista. */
export function LinhaRanking({ href, posicao, nome, foto, valor, destaque = false }: {
  href: string; posicao: number; nome: string; foto?: string | null; valor: string; destaque?: boolean;
}) {
  return (
    <Link
      href={href}
      aria-current={destaque ? 'true' : undefined}
      className={`flex items-center gap-2.5 rounded-xl px-2.5 py-2 ${posicao <= 3 ? PODIO[posicao - 1] : 'hover:bg-fundo'} ${destaque ? 'ring-2 ring-rosa' : ''}`}
    >
      <span className={`w-7 shrink-0 font-bold ${posicao <= 3 ? '' : 'text-suave'}`}>{posicao}º</span>
      <Avatar nome={nome} url={foto} tamanho={34} />
      <span className="line-clamp-2 min-w-0 flex-1 text-sm font-semibold leading-tight text-texto">{nome}</span>
      <span className="whitespace-nowrap font-bold tabular-nums text-texto">{valor}</span>
    </Link>
  );
}
