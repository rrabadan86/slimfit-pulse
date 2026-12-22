import Link from 'next/link';
import { maiuscula } from '@/components/ui';
import { dataCurta, nomeAula, hora, lugar, num, semBatimentos, type AulaAluna, type Semana } from '@/lib/aluna';
import { GraficoSemanas } from './grafico';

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
          <GraficoSemanas semanas={semanas} />
          <section>
            <h2 className="mb-3 font-bold">Aulas</h2>
            <ul className="flex flex-col gap-2">
              {aulas.map((a) => (
                <li key={a.aula_id}>
                  <Link href={`/aluna/resumo/${a.aula_id}`} className="flex items-center justify-between gap-3 rounded-2xl bg-superficie px-4 py-3">
                    <span>
                      <span className="block font-semibold">{nomeAula(a.tipo, a.avulsa)} · {hora(a.inicio)}</span>
                      <span className="block text-sm text-suave">{maiuscula(dataCurta(a.inicio, agora))}</span>
                    </span>
                    {semBatimentos(a) ? (
                      <span className="text-right text-sm text-suave">Sem batimentos</span>
                    ) : (
                      <span className="text-right text-sm">
                        <span className="block font-bold text-rosa">{lugar(a.posicao)}</span>
                        <span className="block text-suave">{Math.round(num(a.calorias))} kcal · {Math.round(num(a.pontos))} pts</span>
                      </span>
                    )}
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
