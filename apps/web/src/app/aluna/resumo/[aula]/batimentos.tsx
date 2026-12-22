'use client';
import { useState } from 'react';
import { escalaBpm, faixaAlvo, trechos, type DetalheAula } from '@/lib/resumo';

const L = 320;
const A = 150;
const ESQ = 30;

/** Batimentos dela ao longo da aula, com a faixa da zona-alvo. Tocar ou arrastar mostra o valor daquele minuto (D57). */
export function GraficoBatimentos({ d, zonaAlvo }: { d: DetalheAula; zonaAlvo: number }) {
  const [toque, setToque] = useState<number | null>(null);
  if (d.curva.length < 2) return null;
  const { min, max, marcas } = escalaBpm(d.curva);
  const fim = Math.max(d.segundos, d.curva.at(-1)![0], 1);
  const x = (s: number) => ESQ + (s / fim) * (L - ESQ - 4);
  const y = (b: number) => A - ((b - min) / (max - min)) * A;
  const pico = d.curva.reduce((m, p) => (p[1] > m[1] ? p : m));
  const alvo = faixaAlvo(zonaAlvo, d.fc_max);
  const topo = alvo && Math.min(alvo[1], max);
  const base = alvo && Math.max(alvo[0], min);
  const temFaixa = topo !== null && base !== null && topo > base;
  const p = toque === null ? null : d.curva[toque]!;

  const mover = (e: React.PointerEvent<SVGSVGElement>) => {
    const r = e.currentTarget.getBoundingClientRect();
    const s = (((e.clientX - r.left) / r.width) * L - ESQ) / (L - ESQ - 4) * fim;
    setToque(d.curva.reduce((m, q, i) => (Math.abs(q[0] - s) < Math.abs(d.curva[m]![0] - s) ? i : m), 0));
  };
  const minuto = (s: number) => `${Math.floor(s / 60)} min`;

  return (
    <section className="rounded-3xl bg-superficie p-5">
      <h2 className="font-bold">Batimentos durante a aula</h2>
      <p className="mb-3 mt-1 flex flex-wrap items-baseline gap-x-4 text-sm text-suave">
        {p ? (
          <span><b className="text-xl tabular-nums text-texto">{p[1]}</b> bpm aos {minuto(p[0])}</span>
        ) : (
          <>
            <span><b className="text-xl tabular-nums text-texto">{pico[1]}</b> máximo</span>
            <span><b className="text-xl tabular-nums text-texto">{d.media}</b> médio</span>
          </>
        )}
        {temFaixa && (
          <span className="ml-auto flex items-center gap-1.5"><span aria-hidden className="h-3 w-3 rounded-[3px] bg-z4/35" />zona-alvo</span>
        )}
      </p>
      <svg
        viewBox={`0 -8 ${L} ${A + 30}`} className="w-full touch-pan-y select-none" role="img"
        aria-label={`Batimentos em ${minuto(d.segundos)} de aula: máximo ${pico[1]}, aos ${minuto(pico[0])}; médio ${d.media}.`}
        onPointerDown={mover} onPointerMove={mover} onPointerLeave={() => setToque(null)} onPointerCancel={() => setToque(null)}
      >
        {temFaixa && <rect x={ESQ} width={L - ESQ - 4} y={y(topo)} height={y(base) - y(topo)} className="fill-z4/15" />}
        {marcas.map((m) => (
          <g key={m}>
            <line x1={ESQ} x2={L - 4} y1={y(m)} y2={y(m)} className="stroke-white/10" />
            <text x={0} y={y(m) + 4} fontSize={11} className="fill-suave tabular-nums">{m}</text>
          </g>
        ))}
        {trechos(d.curva).map((t) => {
          const linha = t.map((q, i) => `${i ? 'L' : 'M'}${x(q[0]).toFixed(1)} ${y(q[1]).toFixed(1)}`).join('');
          return (
            <g key={t[0]![0]}>
              <path d={`${linha}L${x(t.at(-1)![0]).toFixed(1)} ${A}L${x(t[0]![0]).toFixed(1)} ${A}Z`} className="fill-rosa/10" />
              <path d={linha} fill="none" strokeWidth={2} strokeLinejoin="round" strokeLinecap="round" className="stroke-rosa" />
            </g>
          );
        })}
        {p && <line x1={x(p[0])} x2={x(p[0])} y1={0} y2={A} className="stroke-white/40" />}
        <circle cx={x((p ?? pico)[0])} cy={y((p ?? pico)[1])} r={5} strokeWidth={2} className="fill-rosa stroke-superficie" />
        <text x={ESQ} y={A + 17} fontSize={11} className="fill-suave">0</text>
        <text x={x(fim / 2)} y={A + 17} fontSize={11} textAnchor="middle" className="fill-suave">{minuto(fim / 2)}</text>
        <text x={L - 4} y={A + 17} fontSize={11} textAnchor="end" className="fill-suave">{minuto(fim)}</text>
      </svg>
    </section>
  );
}
