'use client';
import { useState } from 'react';
import { Avatar } from '@/components/ui';
import { ordenarTurma, resumoTurma, type LinhaRanking, type MetricaTurma } from '@/lib/resumo';

const METRICAS = [['pontos', 'Pontos', 'pts'], ['calorias', 'Calorias', 'kcal']] as const;
const MEDALHA = ['', 'bg-yellow-500 text-black', 'bg-slate-300 text-black', 'bg-orange-400 text-black'];

/** Ranking da turma, só para quem fez a aula. `foto` já chega como URL (D57). */
export function RankingAula({ turma }: { turma: LinhaRanking[] }) {
  const [metrica, setMetrica] = useState<MetricaTurma>('pontos');
  const [todas, setTodas] = useState(false);
  if (turma.length < 2) return null;
  const unidade = METRICAS.find((m) => m[0] === metrica)![2];
  const ordem = ordenarTurma(turma, metrica);
  const lista = todas ? ordem : resumoTurma(ordem);
  return (
    <section className="rounded-3xl bg-superficie p-5">
      <div className="mb-4 flex items-baseline justify-between gap-3">
        <h2 className="font-bold">Ranking da aula</h2>
        <span className="text-sm text-suave">{turma.length} alunas</span>
      </div>
      <div className="mb-3 grid grid-cols-2 gap-1 rounded-xl bg-fundo p-1" role="group" aria-label="Ordenar por">
        {METRICAS.map(([chave, rotulo]) => (
          <button
            key={chave} type="button" aria-pressed={chave === metrica} onClick={() => setMetrica(chave)}
            className={`h-11 rounded-lg text-sm font-semibold ${chave === metrica ? 'border border-rosa bg-rosa/15 text-pink-300' : 'text-zinc-300'}`}
          >
            {rotulo}
          </button>
        ))}
      </div>
      <ol className="-mx-2 flex flex-col gap-0.5">
        {lista.map((l, i) => {
          const pos = l[`pos_${metrica}`];
          return (
            <li key={i} className={`flex items-center gap-3 rounded-2xl px-2 py-1.5 ${l.eu ? 'bg-rosa/15 ring-1 ring-rosa/50' : ''}`}>
              <span className={`flex size-7 shrink-0 items-center justify-center rounded-full text-sm font-bold tabular-nums ${MEDALHA[pos] ?? 'text-suave'}`}>{pos}</span>
              <Avatar nome={l.nome ?? '?'} url={l.foto} tamanho={38} />
              <span className={`min-w-0 flex-1 truncate font-semibold ${l.nome ? '' : 'text-suave'}`}>{l.eu ? 'Você' : l.nome ?? 'Aluna'}</span>
              <span className="shrink-0 font-bold tabular-nums">
                {l[metrica] === null ? <span className="text-suave">—</span> : <>{Math.round(l[metrica])} <span className="text-sm font-normal text-suave">{unidade}</span></>}
              </span>
            </li>
          );
        })}
      </ol>
      {(todas || lista.length < ordem.length) && (
        <button type="button" onClick={() => setTodas(!todas)} className="mt-2 min-h-11 w-full text-sm font-bold text-rosa">
          {todas ? 'Mostrar menos' : `Ver as ${turma.length} alunas`}
        </button>
      )}
    </section>
  );
}
