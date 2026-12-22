import Link from 'next/link';
import { notFound } from 'next/navigation';
import { Abas, LinhaRanking } from '@/components/filtros';
import { Avatar, Cartao, Selo, Voltar, maiuscula } from '@/components/ui';
import { BarrasZonas } from '@/components/zonas';
import { dataCurta, hora, lugar, minutos, num } from '@/lib/aluna';
import { urlsDasFotos } from '@/lib/fotos';
import { exigirEquipe } from '@/lib/gestao';
import { valorRanking } from '@/lib/inicio';
import { classificar, duracaoReal, lerMetricaAula } from '@/lib/perfil';
import { supabaseServidor } from '@/lib/supabase/server';

type Aula = {
  inicio_previsto: string;
  duracao_min: number;
  status: string;
  iniciada_em: string | null;
  finalizada_em: string | null;
  grade_id: string | null;
  tipos_aula: { nome: string; zona_alvo: number } | null;
};
type Part = {
  usuario_id: string;
  pontos: number;
  calorias: number;
  min_zona: Record<string, number>;
  min_alvo: number;
  posicao: number | null;
  usuarios: { nome: string; foto_url: string | null } | null;
  pulseiras: { numero: number } | null;
};

const UUID = /^[0-9a-f-]{36}$/i;
const inteiro = (v: number) => Math.round(num(v)).toLocaleString('pt-BR');

/** Uma aula feita pela aluna: números dela, zonas e o ranking da turma (D47). */
export default async function AulaDaAluna({
  params,
  searchParams,
}: {
  params: Promise<{ id: string; aula: string }>;
  searchParams: Promise<{ por?: string }>;
}) {
  await exigirEquipe();
  const { id, aula } = await params;
  if (!UUID.test(id) || !UUID.test(aula)) notFound();
  const por = lerMetricaAula((await searchParams).por);
  const sb = await supabaseServidor();
  const [{ data: a }, { data: partes }] = await Promise.all([
    sb
      .from('aulas')
      .select('inicio_previsto, duracao_min, status, iniciada_em, finalizada_em, grade_id, tipos_aula(nome, zona_alvo)')
      .eq('id', aula)
      .maybeSingle<Aula>(),
    sb
      .from('participacoes')
      .select('usuario_id, pontos, calorias, min_zona, min_alvo, posicao, usuarios(nome, foto_url), pulseiras(numero)')
      .eq('aula_id', aula),
  ]);
  const turma = (partes ?? []) as unknown as Part[];
  const eu = turma.find((p) => p.usuario_id === id);
  if (!a || a.status !== 'finalizada' || !eu) notFound();

  const fotos = await urlsDasFotos(turma.map((p) => p.usuarios?.foto_url ?? null));
  const ranking = classificar(turma, (p) => num(p[por]));
  const zonaAlvo = a.tipos_aula?.zona_alvo ?? 0;
  const pagina = (usuario: string, m = por) => `/gestao/alunas/${usuario}/aula/${aula}${m === 'calorias' ? '?por=calorias' : ''}`;

  return (
    <>
      <Voltar href={`/gestao/alunas/${id}`}>Perfil</Voltar>
      <div className="flex flex-col gap-5">
        <header className="flex items-center gap-4">
          <Avatar nome={eu.usuarios?.nome ?? ''} url={fotos.get(eu.usuarios?.foto_url ?? '')} tamanho={64} />
          <div className="min-w-0">
            <h1 className="text-2xl font-bold leading-tight sm:text-3xl">{eu.usuarios?.nome}</h1>
            <p className="mt-1 flex flex-wrap items-center gap-x-2 text-sm text-zinc-300">
              {a.tipos_aula?.nome} · {maiuscula(dataCurta(a.inicio_previsto))} · {hora(a.inicio_previsto)}
              {a.grade_id === null && <Selo>avulsa</Selo>}
            </p>
            {eu.pulseiras && <p className="text-sm text-suave">Pulseira {eu.pulseiras.numero}</p>}
          </div>
        </header>

        <dl className="grid grid-cols-3 gap-2 sm:gap-4">
          <Numero rotulo="Calorias" valor={inteiro(eu.calorias)} />
          <Numero rotulo="Pontos" valor={inteiro(eu.pontos)} extra={lugar(eu.posicao)} />
          <Numero rotulo="Duração" valor={`${duracaoReal(a)} min`} />
        </dl>

        <div className="grid items-start gap-5 lg:grid-cols-2">
          <Cartao>
            <h2 className="text-lg font-bold">Tempo em cada zona</h2>
            <p className="mb-4 text-sm text-suave">{zonaAlvo > 0 ? `${minutos(eu.min_alvo)} na zona-alvo Z${zonaAlvo}` : 'Aula sem zona-alvo'}</p>
            <BarrasZonas minZona={eu.min_zona} zonaAlvo={zonaAlvo} />
          </Cartao>
          <Cartao className="flex flex-col gap-3">
            <h2 className="text-lg font-bold">Ranking da aula</h2>
            <Abas
              rotulo="Ordenar por"
              opcoes={[
                { href: pagina(id, 'pontos'), rotulo: 'Pontos', ativo: por === 'pontos' },
                { href: pagina(id, 'calorias'), rotulo: 'Calorias', ativo: por === 'calorias' },
              ]}
            />
            <ol className="flex flex-col gap-1.5">
              {ranking.map(({ item: p, posicao }) => (
                <li key={p.usuario_id}>
                  <LinhaRanking
                    href={pagina(p.usuario_id)}
                    posicao={posicao}
                    nome={p.usuarios?.nome ?? ''}
                    foto={fotos.get(p.usuarios?.foto_url ?? '')}
                    valor={valorRanking(por, num(p[por]))}
                    destaque={p.usuario_id === id}
                  />
                </li>
              ))}
            </ol>
            <Link href={`/gestao/horarios/aula/${aula}`} className="flex min-h-11 items-center text-sm font-semibold text-pink-300">
              Abrir a aula →
            </Link>
          </Cartao>
        </div>
      </div>
    </>
  );
}

function Numero({ rotulo, valor, extra }: { rotulo: string; valor: string; extra?: string }) {
  return (
    <div className="flex flex-col rounded-2xl border border-borda bg-superficie px-3 py-3 sm:px-5">
      <dt className="text-xs text-suave sm:text-sm">{rotulo}</dt>
      <dd className="text-xl font-bold tabular-nums sm:text-3xl">{valor}</dd>
      {extra && <dd className="text-xs font-semibold text-pink-300 sm:text-sm">{extra}</dd>}
    </div>
  );
}
