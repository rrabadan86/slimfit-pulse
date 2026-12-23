import Link from 'next/link';
import { Abas, LinhaRanking, Pilulas } from '@/components/filtros';
import { Avatar, Cartao, Selo, maiuscula } from '@/components/ui';
import { exigirEquipe, hojeNoFuso } from '@/lib/gestao';
import {
  aulaDaVez, esquecida,
  fimPrevisto,
  hora,
  lerMetrica,
  lerPeriodo,
  situacaoAula,
  valorRanking,
  type AulaInicio,
  type Metrica,
  type Periodo,
  type Tom,
} from '@/lib/inicio';
import { limiteAviso, quandoApaga } from '@/lib/exclusao';
import { doisNomes } from '@/lib/perfil';
import { situacaoPulseira, type UsoPulseira } from '@/lib/pulseiras';
import { temChaveServico } from '@/lib/supabase/admin';
import { acabandoEm } from '@/lib/calendario';
import { supabaseServidor } from '@/lib/supabase/server';
import { urlsDasFotos } from '@/lib/fotos';
import { AtualizarSozinha } from '@/components/atualizarSozinha';
import { AvisoPedidos } from './alunas/avisoPedidos';

type Aula = AulaInicio & {
  grade_id: string | null;
  tipos_aula: { nome: string; zona_alvo: number } | null;
  grades: { vagas: number } | null;
  salas: { nome: string } | null;
  participacoes: { usuarios: { nome: string; foto_url: string | null } | null }[];
};
type UsoRecente = {
  vinculada_em: string;
  usuarios: { nome: string } | null;
  aulas: { status: UsoPulseira['status']; finalizada_em: string | null; inicio_previsto: string } | null;
  pulseiras: { id: string; numero: number; ultimo_sinal: string | null; dona_id: string | null } | null;
};
type Treino = {
  vinculada_em: string;
  aula_status: string;
  usuarios: { id: string; nome: string; foto_url: string | null } | null;
  aulas: { inicio_previsto: string; data: string } | null;
};
type Ranking = { posicao: number; usuario_id: string; nome: string; foto_url: string | null; valor: number };

const SELECT_AULA =
  'id, grade_id, inicio_previsto, duracao_min, status, iniciada_em, finalizada_em, tipos_aula(nome, zona_alvo), grades(vagas), salas(nome), participacoes(usuarios(nome, foto_url))';
const DIA = new Intl.DateTimeFormat('pt-BR', { weekday: 'long', day: 'numeric', month: 'long', timeZone: 'America/Sao_Paulo' });
const DIA_CURTO = new Intl.DateTimeFormat('pt-BR', { weekday: 'long', day: '2-digit', month: '2-digit', timeZone: 'America/Sao_Paulo' });
const COR_TOM: Record<Tom, string> = {
  feita: 'text-green-400',
  vivo: 'text-rosa',
  aberta: 'text-yellow-300',
  proxima: 'text-zinc-300',
  apagado: 'text-zinc-500',
};
const METRICAS: [Metrica, string][] = [['pontos', 'Pontos'], ['calorias', 'Calorias'], ['aulas', 'Aulas']];
const PERIODOS: [Periodo, string][] = [['semana', 'Semana'], ['mes', 'Mês'], ['sempre', 'Desde o início']];

export default async function Gestao({ searchParams }: { searchParams: Promise<Record<string, string | undefined>> }) {
  const u = await exigirEquipe();
  const admin = u.perfil === 'admin';
  const q = await searchParams;
  const metrica = lerMetrica(q.metrica);
  const periodo = lerPeriodo(q.periodo);
  const sb = await supabaseServidor();
  const hoje = hojeNoFuso();
  const agora = new Date();
  const desde30h = new Date(agora.getTime() - 30 * 3600_000).toISOString();

  const [alunas, manutencao, pulseirasAtivas, aulasHoje, proxima, usos, treinos, ranking, ultimaGerada, pedidos, saindo] = await Promise.all([
    sb.from('usuarios').select('id', { count: 'exact', head: true }).eq('perfil', 'aluna').eq('ativo', true),
    sb.from('pulseiras').select('id', { count: 'exact', head: true }).eq('status', 'manutencao').is('arquivada_em', null),
    sb.from('pulseiras').select('id', { count: 'exact', head: true }).eq('status', 'ativa').is('arquivada_em', null).is('dona_id', null),
    // A esquecida aberta de outro dia vem junto: ela segura a sala na TV.
    sb.from('aulas').select(`${SELECT_AULA}, data`).or(`data.eq.${hoje},status.eq.em_andamento`).order('inicio_previsto'),
    sb.from('aulas').select(SELECT_AULA).eq('status', 'agendada').gt('data', hoje).order('inicio_previsto').limit(1).maybeSingle(),
    sb
      .from('participacoes')
      .select('vinculada_em, usuarios(nome), aulas!inner(status, finalizada_em, inicio_previsto), pulseiras(id, numero, ultimo_sinal, dona_id)')
      .neq('aula_status', 'agendada')
      .gte('aulas.inicio_previsto', desde30h)
      .order('vinculada_em', { ascending: false }),
    sb
      .from('participacoes')
      .select('vinculada_em, aula_status, usuarios(id, nome, foto_url), aulas(inicio_previsto, data)')
      .in('aula_status', ['em_andamento', 'finalizada'])
      .order('vinculada_em', { ascending: false })
      .limit(40),
    sb.rpc('gestao_ranking', { p_metrica: metrica, p_periodo: periodo, p_limite: 10 }),
    sb.from('aulas').select('data').not('grade_id', 'is', null).order('data', { ascending: false }).limit(1).maybeSingle(),
    sb.from('pedidos_acesso').select('id', { count: 'exact', head: true }).is('recusado_em', null),
    sb.from('usuarios').select('id, nome, inativa_desde').lte('inativa_desde', limiteAviso(agora)).order('inativa_desde').limit(20),
  ]);

  const carregadas = (aulasHoje.data ?? []) as unknown as (Aula & { data: string })[];
  const listaHoje = carregadas.filter((a) => a.data === hoje);
  const valendo = listaHoje.filter((a) => a.status !== 'cancelada').length;
  const abertas = carregadas.filter((a) => esquecida(a, agora));
  const daVez = aulaDaVez(carregadas, agora) ?? ((proxima.data ?? undefined) as unknown as Aula | undefined);
  const vagasDe = (a: Aula) => (a.grade_id === null ? Math.max(1, pulseirasAtivas.count ?? 0) : (a.grades?.vagas ?? 9));
  const acaba = ultimaGerada.data ? acabandoEm(ultimaGerada.data.data, hoje) : null;
  const feitas = listaHoje.filter((a) => a.status === 'finalizada').length;

  // Pulseiras para conferir a devolução (D40): o último uso de cada uma nas últimas 30 h.
  const ultimoUso = new Map<string, UsoRecente>();
  const usosPorAula = ((usos.data ?? []) as unknown as UsoRecente[]).sort((a, b) => (b.aulas?.inicio_previsto ?? '').localeCompare(a.aulas?.inicio_previsto ?? ''));
  for (const p of usosPorAula) if (p.pulseiras && !p.pulseiras.dona_id && !ultimoUso.has(p.pulseiras.id)) ultimoUso.set(p.pulseiras.id, p);
  const conferir = [...ultimoUso.values()]
    .map((p) => {
      const s = situacaoPulseira(
        {
          nome: p.usuarios?.nome ?? '—',
          status: p.aulas?.status ?? 'agendada',
          finalizada_em: p.aulas?.finalizada_em ?? null,
          ultimo_batimento: null,
        } as UsoPulseira,
        p.pulseiras?.ultimo_sinal ?? null,
        agora,
      );
      return s?.tipo === 'conferir' ? { id: p.pulseiras!.id, numero: p.pulseiras!.numero, nome: s.nome, aula: p.aulas!, ultimoSinal: s.ultimoSinal } : null;
    })
    .filter((x): x is NonNullable<typeof x> => x !== null)
    .sort((a, b) => a.numero - b.numero);

  // Últimas a treinar: uma vez cada, da participação mais recente.
  const vistas = new Set<string>();
  const ultimas: (Treino & { usuarios: NonNullable<Treino['usuarios']> })[] = [];
  for (const t of (treinos.data ?? []) as unknown as Treino[]) {
    if (!t.usuarios || vistas.has(t.usuarios.id)) continue;
    vistas.add(t.usuarios.id);
    ultimas.push(t as (typeof ultimas)[number]);
    if (ultimas.length === 4) break;
  }
  const quando = (t: Treino) =>
    t.aula_status === 'em_andamento' ? 'agora' : t.aulas?.data === hoje ? hora(t.aulas.inicio_previsto) : t.aulas ? DIA_CURTO.format(new Date(t.aulas.inicio_previsto)).split(',')[1]?.trim() ?? '' : '';

  const linhasRanking = (ranking.data ?? []) as Ranking[];
  const naAula = daVez?.participacoes.map((p) => p.usuarios).filter((x): x is NonNullable<typeof x> => !!x) ?? [];
  const fotos = await urlsDasFotos([
    ...naAula.map((p) => p.foto_url),
    ...ultimas.map((t) => t.usuarios.foto_url),
    ...linhasRanking.map((r) => r.foto_url),
  ]);

  const numeros = [
    { rotulo: 'Alunas ativas', curto: 'Alunas', valor: alunas.count ?? 0, href: '/gestao/alunas' },
    {
      rotulo: valendo ? `Aulas hoje · ${feitas} ${feitas === 1 ? 'feita' : 'feitas'}` : 'Aulas hoje',
      curto: valendo ? `Aulas · ${feitas} ${feitas === 1 ? 'feita' : 'feitas'}` : 'Aulas hoje',
      valor: valendo,
      href: '/gestao/horarios',
    },
    ...(conferir.length
      ? [{ rotulo: conferir.length === 1 ? 'Pulseira para conferir' : 'Pulseiras para conferir', curto: 'Conferir', valor: conferir.length, href: admin ? `/gestao/configuracoes/pulseiras/${conferir[0]!.id}` : undefined, alerta: true }]
      : []),
    { rotulo: 'Pulseiras em manutenção', curto: 'Manutenção', valor: manutencao.count ?? 0, href: admin ? '/gestao/configuracoes/pulseiras' : undefined },
  ];

  const filtro = (m: Metrica, p: Periodo) => `/gestao?metrica=${m}&periodo=${p}`;
  const hojeTexto = maiuscula(DIA.format(agora));

  return (
    <div className="mx-auto flex max-w-6xl flex-col gap-5">
      <AtualizarSozinha segundos={30} />
      <header className="flex flex-wrap items-baseline justify-between gap-2">
        <h1 className="text-3xl font-bold">Olá, {u.nome.split(' ')[0]}</h1>
        <span className="text-sm text-suave">{hojeTexto} · atualiza sozinha</span>
      </header>

      <div className="-mb-4 empty:hidden"><AvisoPedidos n={pedidos.count ?? 0} /></div>

      {(saindo.data ?? []).map((s) => (
        <Link key={s.id} href={`/gestao/alunas/${s.id}/editar`} className="flex min-h-12 items-center justify-between gap-3 rounded-xl bg-yellow-400/15 px-4 py-2 text-sm font-semibold text-yellow-200">
          Os dados de {doisNomes(s.nome)} serão apagados {quandoApaga(s.inativa_desde!, agora)} <span className="shrink-0 font-bold">Ver →</span>
        </Link>
      ))}

      {!temChaveServico() && (
        <p className="rounded-xl bg-yellow-400/15 p-4 text-sm text-yellow-200">
          A chave de serviço do Supabase (<code>SUPABASE_SERVICE_ROLE_KEY</code>) não está configurada: dá para cadastrar,
          mas não para gerar o acesso das alunas ao app. Veja o README.
        </p>
      )}

      {/* No celular, os números ficam numa faixa só, com rótulos curtos. */}
      <div className={`grid gap-1.5 sm:gap-3 ${numeros.length === 4 ? 'grid-cols-4' : 'grid-cols-3'}`}>
        {numeros.map((n) => {
          const conteudo = (
            <div
              className={`h-full rounded-xl border bg-superficie px-2 py-2 text-center sm:rounded-2xl sm:px-4 sm:py-3 sm:text-left ${'alerta' in n ? 'border-yellow-700' : 'border-borda'}`}
            >
              <p className={`text-xl font-bold leading-tight sm:text-3xl ${'alerta' in n ? 'text-yellow-300' : ''}`}>{n.valor}</p>
              <p className="text-[11px] leading-tight text-suave sm:text-sm">
                <span className="sm:hidden">{n.curto}</span>
                <span className="hidden sm:inline">{n.rotulo}</span>
              </p>
            </div>
          );
          return n.href ? (
            <Link key={n.rotulo} href={n.href} className="hover:opacity-90">
              {conteudo}
            </Link>
          ) : (
            <div key={n.rotulo}>{conteudo}</div>
          );
        })}
      </div>

      {abertas.map((a) => (
        <Link key={a.id} href={`/gestao/horarios/aula/${a.id}`} className="flex min-h-12 items-center justify-between gap-3 rounded-xl bg-yellow-400 px-4 py-2 text-sm font-semibold text-stone-900">
          <span>A aula das {hora(a.inicio_previsto)}{a.data !== hoje && ` de ${a.data.slice(8, 10)}/${a.data.slice(5, 7)}`} ficou aberta: ninguém finalizou.</span>
          <span className="shrink-0 font-bold">Ver →</span>
        </Link>
      ))}

      {admin && acaba && (
        <Link href="/gestao/horarios" className="flex min-h-12 items-center justify-between gap-3 rounded-xl bg-yellow-400/15 px-4 py-2 text-sm font-semibold text-yellow-200">
          <span>{acaba}</span>
          <span className="shrink-0 font-bold">Gerar aulas →</span>
        </Link>
      )}

      {conferir.map((c) => (
        <div key={c.id} role="status" className="flex flex-wrap items-center justify-between gap-x-3 gap-y-1 rounded-xl bg-yellow-400 px-3 py-2 text-sm font-semibold text-stone-900 sm:px-4 sm:py-3">
          <span>
            Pulseira {c.numero} com {c.nome}: a TV não recebe sinal desde {c.ultimoSinal ? hora(c.ultimoSinal) : 'o fim da aula'}, depois da aula das{' '}
            {hora(c.aula.inicio_previsto)}. Confira se foi devolvida.
          </span>
          {admin && (
            <Link href={`/gestao/configuracoes/pulseiras/${c.id}`} className="underline">
              Conferir pulseira
            </Link>
          )}
        </div>
      ))}

      <div className="flex flex-wrap items-start gap-5">
        <div className="flex min-w-0 flex-[999_1_540px] flex-col gap-5">
          {daVez ? (
            <AulaDaVez aula={daVez} vagas={vagasDe(daVez)} hoje={hoje} agora={agora} fotos={fotos} naAula={naAula} />
          ) : (
            <Cartao>
              <p className="text-xs font-bold tracking-widest text-rosa">AULA DA VEZ</p>
              <p className="mt-2 text-suave">Nenhuma aula agendada. Cadastre os horários e use “Gerar aulas”.</p>
            </Cartao>
          )}

          <section aria-label="Aulas de hoje" className="rounded-2xl border border-borda bg-superficie p-3">
            <div className="flex items-baseline justify-between px-3 pb-2 pt-1">
              <h2 className="text-lg font-bold">Aulas de hoje</h2>
              <Link href="/gestao/horarios" className="text-sm text-pink-300 hover:text-pink-200">
                Ver horários
              </Link>
            </div>
            {listaHoje.length === 0 ? (
              <p className="px-3 pb-3 text-sm text-suave">Nenhuma aula hoje.</p>
            ) : (
              listaHoje.map((a) => {
                const s = situacaoAula(a, agora);
                const apagada = s.tom === 'apagado';
                return (
                  <Link
                    key={a.id}
                    href={`/gestao/horarios/aula/${a.id}`}
                    className="grid grid-cols-[3.5rem_1fr_auto] items-center gap-x-3 rounded-xl px-3 py-2.5 hover:bg-fundo sm:grid-cols-[4rem_1fr_5rem_10rem]"
                  >
                    <span className={`row-span-2 text-xl sm:row-span-1 font-bold tabular-nums ${apagada ? 'text-zinc-500' : ''}`}>{hora(a.inicio_previsto)}</span>
                    <span className={`flex min-w-0 items-center gap-2 font-semibold ${apagada ? 'text-zinc-500' : ''}`}>
                      {a.tipos_aula?.nome ?? 'Aula'}
                      {a.grade_id === null && <Selo>avulsa</Selo>}
                    </span>
                    <span className="row-span-2 text-sm text-suave sm:row-span-1">
                      {a.participacoes.length}/{vagasDe(a)}
                    </span>
                    <span className={`col-start-2 text-sm font-semibold sm:col-start-auto ${COR_TOM[s.tom]}`}>{s.texto}</span>
                  </Link>
                );
              })
            )}
          </section>
        </div>

        <div className="flex min-w-0 flex-[1_1_340px] flex-col gap-5">
          <section aria-label="Últimas a treinar" className="rounded-2xl border border-borda bg-superficie p-4">
            <div className="mb-3 flex items-baseline justify-between">
              <h2 className="text-lg font-bold">Últimas a treinar</h2>
              <Link href="/gestao/alunas" className="text-sm text-pink-300 hover:text-pink-200">
                Alunas
              </Link>
            </div>
            {ultimas.length === 0 ? (
              <p className="text-sm text-suave">Ninguém treinou ainda.</p>
            ) : (
              <div className="grid grid-cols-4 gap-2">
                {ultimas.map((t) => (
                  <Link key={t.usuarios.id} href={`/gestao/alunas/${t.usuarios.id}`} className="flex flex-col items-center gap-1 text-center">
                    <span className="rounded-full ring-2 ring-rosa">
                      <Avatar nome={t.usuarios.nome} url={fotos.get(t.usuarios.foto_url ?? '')} tamanho={52} />
                    </span>
                    <span className="text-xs font-semibold leading-tight">{doisNomes(t.usuarios.nome)}</span>
                    <span className="text-xs text-suave">{quando(t)}</span>
                  </Link>
                ))}
              </div>
            )}
          </section>

          <section aria-label="Ranking da academia" className="flex flex-col gap-3 rounded-2xl border border-borda bg-superficie p-4">
            <h2 className="text-lg font-bold">Ranking da academia</h2>
            <Abas rotulo="Métrica" opcoes={METRICAS.map(([m, rotulo]) => ({ href: filtro(m, periodo), rotulo, ativo: m === metrica }))} />
            <Pilulas rotulo="Período" opcoes={PERIODOS.map(([p, rotulo]) => ({ href: filtro(metrica, p), rotulo, ativo: p === periodo }))} />
            {linhasRanking.length === 0 ? (
              <p className="py-4 text-center text-sm text-suave">Nenhuma aula finalizada neste período.</p>
            ) : (
              <ol className="flex flex-col gap-1.5">
                {linhasRanking.map((r) => (
                  <li key={r.usuario_id}>
                    <LinhaRanking
                      href={`/gestao/alunas/${r.usuario_id}`}
                      posicao={r.posicao}
                      nome={r.nome}
                      foto={fotos.get(r.foto_url ?? '')}
                      valor={valorRanking(metrica, Number(r.valor))}
                    />
                  </li>
                ))}
              </ol>
            )}
            <p className="text-xs text-suave">
              {periodo === 'semana' ? 'Desde segunda-feira.' : periodo === 'mes' ? 'Neste mês.' : 'Desde a primeira aula.'} Só aulas finalizadas.
            </p>
          </section>
        </div>
      </div>

      <p className="text-sm text-suave">
        {ultimaGerada.data
          ? `Aulas geradas até ${new Date(ultimaGerada.data.data + 'T12:00').toLocaleDateString('pt-BR')}.`
          : 'Nenhuma aula gerada ainda: cadastre os horários e use "Gerar aulas".'}
      </p>
    </div>
  );
}

function AulaDaVez({
  aula,
  vagas,
  hoje,
  agora,
  fotos,
  naAula,
}: {
  aula: Aula;
  vagas: number;
  hoje: string;
  agora: Date;
  fotos: Map<string, string>;
  naAula: { nome: string; foto_url: string | null }[];
}) {
  const s = situacaoAula(aula, agora);
  const outroDia = hojeNoFuso('America/Sao_Paulo', new Date(aula.inicio_previsto)) !== hoje;
  const selo =
    s.tom === 'vivo' && aula.iniciada_em
      ? `Ao vivo desde ${hora(aula.iniciada_em)} · ${s.texto.split('· ')[1]}`
      : outroDia
        ? maiuscula(DIA_CURTO.format(new Date(aula.inicio_previsto)))
        : maiuscula(s.texto);
  const corSelo = s.tom === 'vivo' ? 'bg-green-950 text-green-300' : s.tom === 'aberta' ? 'bg-yellow-400/15 text-yellow-300' : 'bg-fundo text-zinc-300';
  return (
    <section aria-label="Aula da vez" className="flex flex-col gap-3 rounded-2xl border border-rosa bg-superficie p-4 sm:gap-4 sm:p-5">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <p className="text-xs font-bold tracking-widest text-pink-300">AULA DA VEZ{aula.salas ? ` · ${aula.salas.nome.toUpperCase()}` : ''}</p>
          <p className="text-2xl font-bold sm:text-3xl">
            {aula.tipos_aula?.nome ?? 'Aula'} · {hora(aula.inicio_previsto)}
            {aula.grade_id === null && <span className="ml-2 align-middle"><Selo>avulsa</Selo></span>}
          </p>
        </div>
        <span className={`inline-flex items-center gap-2 rounded-full px-3 py-1.5 text-sm font-bold ${corSelo}`}>
          {s.tom === 'vivo' && <span className="h-2 w-2 rounded-full bg-green-400" />}
          {selo}
        </span>
      </div>
      <div className="flex flex-wrap items-baseline gap-x-5 gap-y-1 text-sm text-zinc-300">
        <span className="whitespace-nowrap">
          <strong className="text-xl text-texto">{naAula.length}</strong> de {vagas} alunas
        </span>
        {aula.tipos_aula && (
          <span>
            Zona-alvo <strong className="text-orange-300">Z{aula.tipos_aula.zona_alvo}</strong>
          </span>
        )}
        <span>
          {aula.duracao_min} min · termina às {hora(fimPrevisto(aula))}
        </span>
      </div>
      {naAula.length > 0 && (
        <div className="flex flex-wrap gap-2">
          {naAula.map((p, i) => (
            <span key={i} title={p.nome}>
              <Avatar nome={p.nome} url={fotos.get(p.foto_url ?? '')} tamanho={40} />
            </span>
          ))}
        </div>
      )}
      <div className="flex flex-wrap gap-2">
        <Link href={`/gestao/horarios/aula/${aula.id}`} className="inline-flex h-11 items-center rounded-xl bg-rosa px-5 text-sm font-bold text-fundo">
          Abrir aula
        </Link>
      </div>
    </section>
  );
}
