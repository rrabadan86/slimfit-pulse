'use client';
import { useState } from 'react';
import { rotuloSemana, type Semana } from '@/lib/aluna';

const METRICAS = [
  { chave: 'pontos', rotulo: 'Pontos', unidade: 'pontos' },
  { chave: 'calorias', rotulo: 'Calorias', unidade: 'kcal' },
] as const;

/** Um gráfico só, com botão para trocar a métrica, para a lista de aulas aparecer logo (D48). */
export function GraficoSemanas({ semanas }: { semanas: Semana[] }) {
  const [chave, setChave] = useState<'pontos' | 'calorias'>('pontos');
  const m = METRICAS.find((x) => x.chave === chave)!;
  const valor = (s: Semana) => Math.round(s[chave]);
  const maior = Math.max(1, ...semanas.map(valor));
  const atual = semanas.length - 1;
  return (
    <section className="rounded-3xl bg-superficie p-5">
      <div className="mb-4 grid grid-cols-2 gap-1 rounded-xl bg-fundo p-1" role="group" aria-label="O que mostrar no gráfico">
        {METRICAS.map((x) => (
          <button
            key={x.chave}
            type="button"
            aria-pressed={x.chave === chave}
            onClick={() => setChave(x.chave)}
            className={`h-11 rounded-lg text-sm font-semibold ${x.chave === chave ? 'border border-rosa bg-rosa/15 text-pink-300' : 'text-zinc-300'}`}
          >
            {x.rotulo}
          </button>
        ))}
      </div>
      <h2 className="font-bold">{m.rotulo} por semana</h2>
      <p className="mb-3 text-sm text-suave">
        esta semana: <span className="font-bold text-texto">{valor(semanas[atual]!).toLocaleString('pt-BR')}</span> {m.unidade}
      </p>
      <div className="flex h-28 items-end gap-2" role="img" aria-label={`${m.rotulo} por semana: ${semanas.map((s) => `semana de ${rotuloSemana(s.inicio)}, ${valor(s)}`).join('; ')}`}>
        {semanas.map((s, i) => {
          const v = valor(s);
          return (
            <div key={s.inicio} className="flex h-full flex-1 flex-col items-center justify-end gap-1">
              {v > 0 && <span className="text-[11px] tabular-nums text-suave">{v}</span>}
              <span
                className={`w-full rounded-t-md ${i === atual ? 'bg-rosa' : 'bg-rosa/40'}`}
                style={{ height: `${v > 0 ? Math.max(4, (v / maior) * 100) : 0}%` }}
              />
            </div>
          );
        })}
      </div>
      <div className="mt-2 flex gap-2 border-t border-borda pt-1">
        {semanas.map((s) => (
          <span key={s.inicio} className="min-w-0 flex-1 text-center text-[10px] tracking-tighter text-suave min-[360px]:text-[11px]">{rotuloSemana(s.inicio)}</span>
        ))}
      </div>
    </section>
  );
}
