import Link from 'next/link';
import { BarrasZonas } from '@/components/zonas';
import { barrasZonas, semBatimentos, nomeAula, dataCurta, hora, lugar, minutos, num, type AulaAluna } from '@/lib/aluna';
import type { DetalheAula } from '@/lib/resumo';
import { GraficoBatimentos } from './batimentos';
import { RankingAula } from './ranking';
import { Compartilhar } from './compartilhar';

/** Corpo do resumo (mockup Aluna-Resumo). A meta semanal fica para a integração com o plano (D34). */
export function CorpoResumo({ a, detalhe, aulasSemana, agora, nome = '', foto = null }: {
  a: AulaAluna; detalhe: DetalheAula | null; aulasSemana: number; agora?: Date; nome?: string; foto?: string | null;
}) {
  const titulo = `${nomeAula(a.tipo, a.avulsa)} · ${hora(a.inicio)}`;
  const quando = dataCurta(a.inicio, agora);

  if (a.status !== 'finalizada') {
    return (
      <>
        <Voltar />
        <section className="rounded-3xl bg-superficie p-6">
          <p className="text-xs font-bold tracking-widest text-suave">{quando.toUpperCase()}</p>
          <h1 className="mt-2 text-2xl font-bold">{titulo}</h1>
          <p className="mt-3 text-suave">
            {a.status === 'em_andamento' ? 'A aula está em andamento. O resumo aparece quando ela terminar.' : 'Esta aula ainda não aconteceu.'}
          </p>
        </section>
      </>
    );
  }

  if (semBatimentos(a)) {
    return (
      <>
        <Voltar />
        <section className="rounded-3xl bg-superficie p-6">
          <p className="text-xs font-bold tracking-widest text-suave">{quando.toUpperCase()} · PULSEIRA {a.pulseira}</p>
          <h1 className="mt-2 text-2xl font-bold">{titulo}</h1>
          <p className="mt-3 font-semibold">Sem batimentos registrados</p>
          <p className="mt-1 text-sm text-suave">A pulseira não enviou dados nesta aula. Se você treinou com ela, avise a professora.</p>
        </section>
        <Link href="/aluna/historico" className="flex min-h-11 items-center justify-center text-sm font-semibold text-suave underline">
          Ver histórico de aulas
        </Link>
      </>
    );
  }

  const zonas = barrasZonas(a.min_zona);

  return (
    <>
      <Voltar />
      <section className="rounded-3xl bg-rosa p-6 text-white">
        <p className="text-xs font-bold tracking-widest">
          {quando.toUpperCase()} · {titulo.toUpperCase()}
          {detalhe && detalhe.segundos >= 60 && ` · ${Math.floor(detalhe.segundos / 60)} MIN`}
        </p>
        <div className="mt-3 flex items-center justify-between gap-3">
          <div>
            <p className="text-5xl font-extrabold">{lugar(a.posicao)}</p>
            {a.posicao && a.turma > 1 && a.posicao <= a.turma && <p className="mt-1 font-semibold">de {a.turma} alunas</p>}
          </div>
          <FotoAluna nome={nome} url={foto} />
        </div>
        <div className="mt-6 grid grid-cols-3 gap-2 text-center">
          <Numero valor={Math.round(num(a.calorias))} rotulo="kcal" />
          <Numero valor={Math.round(num(a.pontos))} rotulo="pontos" />
          <Numero valor={Math.round(num(a.min_ativos))} rotulo="min ativos" />
        </div>
      </section>

      <section className="rounded-3xl bg-superficie p-5">
        <div className="mb-4">
          <h2 className="font-bold">Tempo em cada zona</h2>
          {a.zona_alvo > 0 && <p className="text-sm text-suave">{minutos(a.min_alvo)} na zona-alvo Z{a.zona_alvo}</p>}
        </div>
        <BarrasZonas minZona={a.min_zona} zonaAlvo={a.zona_alvo} />
      </section>

      {detalhe && <GraficoBatimentos d={detalhe} zonaAlvo={a.zona_alvo} />}
      {detalhe && <RankingAula turma={detalhe.ranking} />}

      <section className="grid grid-cols-2 gap-3">
        <div className="rounded-3xl bg-superficie p-5">
          <p className="text-xs font-bold tracking-widest text-suave">ESTA SEMANA</p>
          <p className="mt-2 text-2xl font-bold">
            {aulasSemana} {aulasSemana === 1 ? 'aula' : 'aulas'}
          </p>
        </div>
        <div className="rounded-3xl bg-superficie p-5">
          <p className="text-xs font-bold tracking-widest text-suave">PULSEIRA</p>
          <p className="mt-2 text-2xl font-bold">{a.pulseira}</p>
        </div>
      </section>

      <Compartilhar
        dados={{
          titulo, quando, lugar: lugar(a.posicao),
          kcal: Math.round(num(a.calorias)), pontos: Math.round(num(a.pontos)), ativos: Math.round(num(a.min_ativos)),
          zonas: zonas.map((z) => ({ zona: z.zona, min: z.min, fracao: z.fracao })), zonaAlvo: a.zona_alvo, foto,
        }}
      />
      <Link href="/aluna/historico" className="flex min-h-11 items-center justify-center text-sm font-semibold text-suave underline">
        Ver histórico de aulas
      </Link>
    </>
  );
}

function Numero({ valor, rotulo }: { valor: number; rotulo: string }) {
  return (
    <div className="rounded-2xl bg-white/15 py-3">
      <p className="text-2xl font-extrabold tabular-nums">{valor}</p>
      <p className="text-xs font-semibold">{rotulo}</p>
    </div>
  );
}

function Voltar() {
  return (
    <Link href="/aluna" className="-mb-3 -mt-3 flex min-h-11 w-fit items-center pr-4 text-sm font-semibold text-suave">
      ← Voltar
    </Link>
  );
}

/** Foto da aluna no card rosa; sem foto, as iniciais. */
function FotoAluna({ nome, url }: { nome: string; url: string | null }) {
  const iniciais = nome.split(/\s+/).filter(Boolean).slice(0, 2).map((p) => p[0]!.toUpperCase()).join('');
  const classe = 'h-24 w-24 shrink-0 rounded-full border-4 border-white/80 shadow-lg';
  return url ? (
    // eslint-disable-next-line @next/next/no-img-element
    <img src={url} alt="" className={`${classe} object-cover`} />
  ) : (
    <span aria-hidden className={`${classe} flex items-center justify-center bg-white/20 text-3xl font-extrabold`}>
      {iniciais}
    </span>
  );
}
