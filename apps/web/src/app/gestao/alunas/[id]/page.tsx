import Link from 'next/link';
import { AvisoExclusao } from '../avisoExclusao';
import { notFound, redirect } from 'next/navigation';
import { idadeEm } from '@slimfit/shared';
import { Abas, Pilulas } from '@/components/filtros';
import { Avatar, BotaoLink, Cartao, Selo, Voltar, maiuscula } from '@/components/ui';
import { dataCurta, hora, lugar, nomeAula, num, rotuloSemana } from '@/lib/aluna';
import { urlsDasFotos } from '@/lib/fotos';
import { exigirEquipe } from '@/lib/gestao';
import { lerPeriodo, type Periodo } from '@/lib/inicio';
import { diasDaSemana, lerMetricaAula, lerSemana, somarDias, type DiaSemana, type MetricaAula } from '@/lib/perfil';
import { supabaseServidor } from '@/lib/supabase/server';
import type { TermoAluna } from '@/lib/termo';

type Resumo = { aulas: number; calorias: number; pontos: number; min_alvo: number; posicao: number | null; participantes: number };
type Feita = {
  aula_id: string;
  pontos: number;
  calorias: number;
  posicao: number | null;
  aulas: { data: string; inicio_previsto: string; grade_id: string | null; tipos_aula: { nome: string } | null };
};

const PERIODOS: [Periodo, string][] = [['semana', 'Semana'], ['mes', 'Mês'], ['sempre', 'Desde o início']];
const POR_PAGINA = 10;
const inteiro = (v: number | string) => Math.round(num(v)).toLocaleString('pt-BR');
const DATA = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeZone: 'America/Sao_Paulo' });

/** Perfil da aluna para a equipe (D47): resultados e histórico. O cadastro fica em `/editar`. */
export default async function PerfilAluna({
  params,
  searchParams,
}: {
  params: Promise<{ id: string }>;
  searchParams: Promise<Record<string, string | undefined>>;
}) {
  await exigirEquipe();
  const { id } = await params;
  if (!/^[0-9a-f-]{36}$/i.test(id)) notFound();
  const q = await searchParams;
  const periodo = lerPeriodo(q.periodo);
  const metrica = lerMetricaAula(q.grafico);
  const semana = lerSemana(q.semana);
  const atual = lerSemana(undefined);
  const ver = Math.min(500, Math.max(POR_PAGINA, Math.trunc(Number(q.ver)) || POR_PAGINA));

  const sb = await supabaseServidor();
  const feitas = () =>
    sb
      .from('participacoes')
      .select('aula_id, pontos, calorias, posicao, aulas!inner(data, inicio_previsto, grade_id, status, tipos_aula(nome))', { count: 'exact' })
      .eq('usuario_id', id)
      .eq('aulas.status', 'finalizada')
      .eq('fez_aula', true); // na lista sem batimentos não conta, como no resumo e nos rankings (D77)

  const [{ data: p }, resumos, daSemana, historico, termos, { data: sensor }] = await Promise.all([
    sb.from('usuarios').select('nome, treina, nascimento, peso_kg, altura_cm, fc_max, foto_url, ativo, criado_em, inativa_desde').eq('id', id).maybeSingle(),
    sb.rpc('gestao_resumo_aluna', { p_usuario: id, p_periodo: periodo }),
    feitas().gte('aulas.data', semana).lt('aulas.data', somarDias(semana, 7)),
    feitas().order('aulas(inicio_previsto)', { ascending: false }).limit(ver),
    sb.rpc('gestao_termos', { p_usuario: id }),
    sb.from('pulseiras').select('numero, modelo').eq('dona_id', id).is('arquivada_em', null).not('ble_id', 'is', null).maybeSingle(),
  ]);
  if (!p) notFound();
  // Da equipe, só quem faz aula tem histórico (D60).
  if (!p.treina) redirect(`/gestao/alunas/${id}/editar`);

  const r = (resumos.data as Resumo[] | null)?.[0];
  const dias = diasDaSemana(
    semana,
    ((daSemana.data ?? []) as unknown as Feita[]).map((x) => ({ data: x.aulas.data, pontos: x.pontos, calorias: x.calorias })),
  );
  const lista = (historico.data ?? []) as unknown as Feita[];
  const termo = (termos.data as TermoAluna[] | null)?.[0];
  const foto = (await urlsDasFotos([p.foto_url])).get(p.foto_url ?? '');

  /** Mantém os outros filtros ao trocar um deles. */
  const filtro = (muda: Record<string, string>) => {
    const n = new URLSearchParams();
    if (periodo !== 'mes') n.set('periodo', periodo);
    if (metrica !== 'pontos') n.set('grafico', metrica);
    if (semana !== atual) n.set('semana', semana);
    if (ver !== POR_PAGINA) n.set('ver', String(ver));
    for (const [k, v] of Object.entries(muda)) n.set(k, v);
    return `/gestao/alunas/${id}?${n}`;
  };

  const medidas = [
    p.nascimento && `${idadeEm(p.nascimento, new Date())} anos`,
    p.altura_cm && `${(num(p.altura_cm) / 100).toLocaleString('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })} m`,
    p.peso_kg && `${num(p.peso_kg).toLocaleString('pt-BR')} kg`,
    p.fc_max && `FC máx ${p.fc_max}`,
  ].filter(Boolean);

  return (
    <>
      <Voltar href="/gestao/alunas">Alunas</Voltar>
      <div className="flex flex-col gap-5">
        <header className="flex flex-wrap items-center gap-4">
          <Avatar nome={p.nome} url={foto} tamanho={84} />
          <div className="min-w-0 flex-1 basis-48">
            <h1 className="text-2xl font-bold leading-tight sm:text-3xl">
              {p.nome} {!p.ativo && <Selo>inativa</Selo>}
            </h1>
            <p className="mt-1 text-sm text-zinc-300">{medidas.length ? medidas.join(' · ') : 'Sem idade, peso e altura no cadastro'}</p>
            {sensor && <p className="text-sm text-zinc-300">Sensor próprio: {sensor.numero} ({sensor.modelo})</p>}
            <p className="text-sm text-suave">No SlimFit Pulse desde {DATA.format(new Date(p.criado_em))}</p>
          </div>
          <div className="w-full sm:w-auto [&>a]:w-full [&>a]:justify-center">
            <BotaoLink href={`/gestao/alunas/${id}/editar`}>Editar cadastro</BotaoLink>
          </div>
        </header>

        <div className="-mb-4 empty:hidden">
          <AvisoExclusao id={id} nome={p.nome} inativaDesde={p.inativa_desde} admin={false} />
        </div>
        <AvisoTermo id={id} t={termo} />

        <div className="grid items-start gap-5 lg:grid-cols-2">
          <Cartao className="flex min-w-0 flex-col gap-4">
            <h2 className="text-lg font-bold">Resultados</h2>
            <Pilulas
              rotulo="Período"
              opcoes={PERIODOS.map(([v, rotulo]) => ({ href: filtro({ periodo: v }), rotulo, ativo: v === periodo }))}
            />
            <dl className="grid grid-cols-2 gap-2 sm:grid-cols-4 lg:grid-cols-2 xl:grid-cols-4">
              <Numero rotulo="Aulas" valor={inteiro(r?.aulas ?? 0)} />
              <Numero rotulo="Calorias" valor={inteiro(r?.calorias ?? 0)} />
              <Numero rotulo="Pontos" valor={inteiro(r?.pontos ?? 0)} />
              <Numero rotulo={r?.posicao ? `Ranking, de ${r.participantes}` : 'Ranking'} valor={r?.posicao ? `${r.posicao}º` : '—'} />
            </dl>
          </Cartao>

          <Cartao className="flex min-w-0 flex-col gap-4">
            <div className="flex items-center justify-between gap-2">
              <div>
                <h2 className="text-lg font-bold">{semana === atual ? 'Esta semana' : 'Semana'}</h2>
                <p className="text-sm text-suave">{rotuloSemana(semana)} a {rotuloSemana(somarDias(semana, 6))}</p>
              </div>
              <div className="flex gap-2">
                <Seta href={filtro({ semana: somarDias(semana, -7) })} rotulo="Semana anterior">←</Seta>
                <Seta href={semana < atual ? filtro({ semana: somarDias(semana, 7) }) : null} rotulo="Próxima semana">→</Seta>
              </div>
            </div>
            <Abas
              rotulo="Mostrar no gráfico"
              opcoes={[
                { href: filtro({ grafico: 'pontos' }), rotulo: 'Pontos', ativo: metrica === 'pontos' },
                { href: filtro({ grafico: 'calorias' }), rotulo: 'Calorias', ativo: metrica === 'calorias' },
              ]}
            />
            <GraficoSemana dias={dias} metrica={metrica} />
          </Cartao>
        </div>

        <Cartao>
          <h2 className="mb-3 text-lg font-bold">
            Histórico de aulas {historico.count ? <span className="text-sm font-normal text-suave">· {historico.count}</span> : null}
          </h2>
          {lista.length === 0 ? (
            <p className="text-sm text-suave">Ela ainda não terminou nenhuma aula com pulseira.</p>
          ) : (
            <ul className="-mx-2 flex flex-col">
              {lista.map((x) => (
                <li key={x.aula_id}>
                  <Link href={`/gestao/alunas/${id}/aula/${x.aula_id}`} className="flex items-center justify-between gap-3 rounded-xl px-2 py-3 hover:bg-fundo">
                    <span className="min-w-0">
                      <span className="block font-semibold">
                        {maiuscula(dataCurta(x.aulas.inicio_previsto))} · {hora(x.aulas.inicio_previsto)}
                      </span>
                      <span className="block text-sm text-suave">{nomeAula(x.aulas.tipos_aula?.nome ?? 'Aula', x.aulas.grade_id === null)}</span>
                    </span>
                    <span className="flex shrink-0 items-center gap-3">
                      <span className="text-right">
                        <span className="block font-bold">{lugar(x.posicao)}</span>
                        <span className="block text-sm tabular-nums text-suave">{inteiro(x.calorias)} kcal · {inteiro(x.pontos)} pts</span>
                      </span>
                      <span aria-hidden className="text-suave">›</span>
                    </span>
                  </Link>
                </li>
              ))}
            </ul>
          )}
          {(historico.count ?? 0) > lista.length && (
            <Link href={filtro({ ver: String(ver + 20) })} scroll={false} className="mt-2 flex h-11 items-center justify-center rounded-xl border border-borda text-sm font-bold hover:bg-fundo">
              Ver mais
            </Link>
          )}
        </Cartao>
      </div>
    </>
  );
}

function AvisoTermo({ id, t }: { id: string; t?: TermoAluna }) {
  const texto = t?.exclusao_pedida_em
    ? 'Pediu a exclusão dos dados'
    : t?.situacao === 'pendente'
      ? 'Ainda não aceitou o termo de consentimento'
      : t?.situacao === 'revogado'
        ? 'Não autoriza o uso dos batimentos: treina sem pulseira'
        : null;
  if (!texto) return null;
  return (
    <Link
      href={`/gestao/alunas/${id}/editar#termo`}
      className="flex min-h-11 items-center justify-between gap-3 rounded-xl border border-yellow-500/50 bg-yellow-400/10 px-4 py-2 text-sm font-semibold text-yellow-200"
    >
      {texto} <span aria-hidden>→</span>
    </Link>
  );
}

function Numero({ rotulo, valor }: { rotulo: string; valor: string }) {
  return (
    <div className="flex flex-col-reverse justify-end rounded-xl bg-fundo px-3 py-2.5">
      <dt className="text-xs text-suave">{rotulo}</dt>
      <dd className="text-2xl font-bold tabular-nums">{valor}</dd>
    </div>
  );
}

function Seta({ href, rotulo, children }: { href: string | null; rotulo: string; children: React.ReactNode }) {
  const classe = 'flex size-11 items-center justify-center rounded-xl border border-borda text-lg';
  return href ? (
    <Link href={href} scroll={false} aria-label={rotulo} className={`${classe} hover:bg-fundo`}>
      {children}
    </Link>
  ) : (
    <span aria-hidden className={`${classe} opacity-30`}>
      {children}
    </span>
  );
}

/** Uma barra por dia, com o valor em cima. Uma métrica por vez: dois eixos no mesmo gráfico confundem. */
function GraficoSemana({ dias, metrica }: { dias: DiaSemana[]; metrica: MetricaAula }) {
  const unidade = metrica === 'pontos' ? 'pontos' : 'kcal';
  const maior = Math.max(1, ...dias.map((d) => d[metrica]));
  const total = dias.reduce((s, d) => s + d[metrica], 0);
  const aulas = dias.reduce((s, d) => s + d.aulas, 0);
  return (
    <div>
      <p className="mb-3 text-sm text-suave">
        <strong className="text-texto">{inteiro(total)}</strong> {unidade} em {aulas} {aulas === 1 ? 'aula' : 'aulas'}
      </p>
      <div role="img" aria-label={`${unidade} por dia: ${dias.map((d) => `${rotuloSemana(d.dia)}, ${inteiro(d[metrica])}`).join('; ')}`}>
        <div className="flex h-36 items-end gap-2 border-b border-borda">
          {dias.map((d) => (
            <div key={d.dia} className="flex h-full min-w-0 flex-1 flex-col items-center justify-end gap-1">
              {d[metrica] > 0 && <span className="text-xs tabular-nums text-zinc-300">{inteiro(d[metrica])}</span>}
              <span className="w-full max-w-10 rounded-t bg-rosa" style={{ height: `${d[metrica] > 0 ? Math.max(3, (d[metrica] / maior) * 82) : 0}%` }} />
            </div>
          ))}
        </div>
        <div className="mt-1.5 flex gap-2">
          {dias.map((d) => (
            <span key={d.dia} className={`min-w-0 flex-1 text-center text-xs ${d.futuro ? 'text-zinc-600' : 'text-suave'}`}>
              <span className="block font-bold">{d.letra}</span>
              {d.dia.slice(8)}
            </span>
          ))}
        </div>
      </div>
    </div>
  );
}
