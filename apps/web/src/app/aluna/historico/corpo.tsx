import type { AulaAluna, Semana } from '@/lib/aluna';
import { LinhaAula } from '../linhaAula';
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
                  <LinhaAula a={a} agora={agora} />
                </li>
              ))}
            </ul>
          </section>
        </>
      )}
    </>
  );
}
