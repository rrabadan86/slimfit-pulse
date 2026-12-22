import Link from 'next/link';
import { dataCurta, nomeAula, hora, lugar, num, rotuloSemana, type AulaAluna, type Semana } from '@/lib/aluna';

export function CorpoHistorico({ aulas, semanas, agora }: { aulas: AulaAluna[]; semanas: Semana[]; agora?: Date }) {
  return (
    <>
      <h1 className="text-2xl font-bold">Histórico</h1>
      {aulas.length === 0 ? (
        <p className="rounded-3xl border border-dashed border-borda p-8 text-center text-suave">
          Suas aulas aparecem aqui depois que terminarem.
        </p>
      ) : (
        <>
          <Grafico titulo="Calorias por semana" unidade="kcal" semanas={semanas} valor={(s) => s.calorias} />
          <Grafico titulo="Pontos por semana" unidade="pontos" semanas={semanas} valor={(s) => s.pontos} />
          <section>
            <h2 className="mb-3 font-bold">Aulas</h2>
            <ul className="flex flex-col gap-2">
              {aulas.map((a) => (
                <li key={a.aula_id}>
                  <Link href={`/aluna/resumo/${a.aula_id}`} className="flex items-center justify-between rounded-2xl bg-superficie px-4 py-3">
                    <span>
                      <span className="block font-semibold">{nomeAula(a.tipo, a.avulsa)} · {hora(a.inicio)}</span>
                      <span className="block text-sm text-suave">{dataCurta(a.inicio, agora)}</span>
                    </span>
                    <span className="text-right text-sm">
                      <span className="block font-bold text-rosa">{lugar(a.posicao)}</span>
                      <span className="block text-suave">{Math.round(num(a.calorias))} kcal · {Math.round(num(a.pontos))} pts</span>
                    </span>
                  </Link>
                </li>
              ))}
            </ul>
          </section>
        </>
      )}
    </>
  );
}

function Grafico({ titulo, unidade, semanas, valor }: { titulo: string; unidade: string; semanas: Semana[]; valor: (s: Semana) => number }) {
  const maior = Math.max(1, ...semanas.map(valor));
  const atual = semanas.length - 1;
  return (
    <section className="rounded-3xl bg-superficie p-5">
      <div className="mb-4">
        <h2 className="font-bold">{titulo}</h2>
        <p className="text-sm text-suave">
          esta semana: <span className="font-bold text-texto">{Math.round(valor(semanas[atual]!))}</span> {unidade}
        </p>
      </div>
      <div className="flex h-32 items-end gap-2" role="img" aria-label={`${titulo}: ${semanas.map((s) => `semana de ${rotuloSemana(s.inicio)}, ${Math.round(valor(s))}`).join('; ')}`}>
        {semanas.map((s, i) => {
          const v = valor(s);
          return (
            <div key={s.inicio} className="flex h-full flex-1 flex-col items-center justify-end gap-1">
              {v > 0 && <span className="text-[10px] tabular-nums text-suave">{Math.round(v)}</span>}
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
          <span key={s.inicio} className="min-w-0 flex-1 text-center text-[9px] tracking-tighter text-suave min-[360px]:text-[10px]">{rotuloSemana(s.inicio)}</span>
        ))}
      </div>
    </section>
  );
}
