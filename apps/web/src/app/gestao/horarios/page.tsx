import Link from 'next/link';
import { FormAcao } from '@/components/formulario';
import { BotaoLink, Cartao, Selo, Titulo, Vazio, classeCampo, maiuscula } from '@/components/ui';
import { exigirEquipe, hojeNoFuso } from '@/lib/gestao';
import { acabandoEm } from '@/lib/calendario';
import { supabaseServidor } from '@/lib/supabase/server';
import { textoDias } from '@/lib/validacao';
import { SeloZona } from '../configuracoes/tipos-aula/zonas';
import { cancelarDia, gerarAulas, restaurarAula } from './actions';

type Grade = {
  id: string;
  dias_semana: number[];
  hora_inicio: string;
  duracao_min: number;
  vagas: number;
  ativa: boolean;
  tipos_aula: { nome: string; zona_alvo: number } | null;
  salas: { nome: string } | null;
};
type Aula = {
  id: string;
  data: string;
  inicio_previsto: string;
  status: 'agendada' | 'em_andamento' | 'finalizada' | 'cancelada';
  grade_id: string | null;
  tipos_aula: { nome: string } | null;
  participacoes: { count: number }[];
};

const FORMATO_HORA = new Intl.DateTimeFormat('pt-BR', { hour: '2-digit', minute: '2-digit', timeZone: 'America/Sao_Paulo' });
const FORMATO_DIA = new Intl.DateTimeFormat('pt-BR', { weekday: 'long', day: '2-digit', month: '2-digit', timeZone: 'UTC' });

const textoAlunas = (n: number) => `${n} ${n === 1 ? 'aluna' : 'alunas'}`;

export default async function Horarios() {
  const eu = await exigirEquipe();
  const admin = eu.perfil === 'admin';
  const sb = await supabaseServidor();
  const hoje = hojeNoFuso();
  const em7 = new Date(`${hoje}T12:00:00Z`);
  em7.setUTCDate(em7.getUTCDate() + 6);

  const [{ data: grades }, { data: aulas }, { data: canceladas }, { data: ultima }] = await Promise.all([
    sb
      .from('grades')
      .select('id, dias_semana, hora_inicio, duracao_min, vagas, ativa, tipos_aula(nome, zona_alvo), salas(nome)')
      .order('ativa', { ascending: false })
      .order('hora_inicio'),
    sb
      .from('aulas')
      .select('id, data, grade_id, inicio_previsto, status, tipos_aula(nome), participacoes(count)')
      .gte('data', hoje)
      .lte('data', em7.toISOString().slice(0, 10))
      .order('inicio_previsto'),
    sb
      .from('aulas')
      .select('id, data, inicio_previsto, tipos_aula(nome)')
      .eq('status', 'cancelada')
      .gt('inicio_previsto', new Date().toISOString())
      .order('inicio_previsto')
      .limit(60),
    sb.from('aulas').select('data').not('grade_id', 'is', null).order('data', { ascending: false }).limit(1).maybeSingle(),
  ]);
  const listaGrades = (grades ?? []) as unknown as Grade[];
  const listaAulas = (aulas ?? []) as unknown as Aula[];
  const listaCanceladas = (canceladas ?? []) as unknown as Pick<Aula, 'id' | 'data' | 'inicio_previsto' | 'tipos_aula'>[];
  const acaba = listaGrades.some((g) => g.ativa) ? acabandoEm(ultima?.data ?? null, hoje) : null;
  const porDia = new Map<string, Aula[]>();
  for (const a of listaAulas) porDia.set(a.data, [...(porDia.get(a.data) ?? []), a]);

  return (
    <>
      <Titulo acao={admin && <BotaoLink href="/gestao/horarios/novo" destaque>+ Novo horário</BotaoLink>}>Horários</Titulo>

      {listaGrades.length === 0 ? (
        <Vazio>Nenhum horário cadastrado.{admin && ' Comece pelo botão "Novo horário".'}</Vazio>
      ) : (
        <>
        <ul className="grid gap-3 sm:grid-cols-2 lg:hidden">
          {listaGrades.map((g) => {
            const conteudo = (
              <>
                <div className="flex items-center justify-between gap-3">
                  <span className="text-2xl font-bold">{g.hora_inicio.slice(0, 5)}</span>
                  {!g.ativa ? <Selo>inativo</Selo> : g.tipos_aula && <SeloZona id={g.tipos_aula.zona_alvo} />}
                </div>
                <p className="mt-1 font-semibold">{g.tipos_aula?.nome} · {textoDias(g.dias_semana)}</p>
                <div className="mt-1 flex items-center justify-between gap-3 text-sm text-suave">
                  <span>{g.duracao_min} min · {g.vagas} vagas{g.salas && ` · ${g.salas.nome}`}</span>
                  {admin && <span className="shrink-0 font-semibold text-rosa">Editar ›</span>}
                </div>
              </>
            );
            const classe = `block rounded-2xl border border-borda bg-superficie p-4 ${g.ativa ? '' : 'opacity-60'}`;
            return <li key={g.id}>{admin ? <Link href={`/gestao/horarios/${g.id}`} className={classe}>{conteudo}</Link> : <div className={classe}>{conteudo}</div>}</li>;
          })}
        </ul>
        <div className="hidden overflow-x-auto rounded-2xl border border-borda bg-superficie lg:block">
          <table className="w-full text-sm">
            <thead className="text-left text-suave">
              <tr>
                <th className="p-4">Horário</th>
                <th className="p-4">Dias</th>
                <th className="p-4">Tipo</th>
                <th className="p-4">Duração</th>
                <th className="p-4">Vagas</th>
                <th className="p-4">Sala</th>
                <th className="p-4" />
              </tr>
            </thead>
            <tbody className="divide-y divide-borda">
              {listaGrades.map((g) => (
                <tr key={g.id} className={g.ativa ? '' : 'opacity-50'}>
                  <td className="p-4 text-lg font-bold">{g.hora_inicio.slice(0, 5)}</td>
                  <td className="p-4">{textoDias(g.dias_semana)}</td>
                  <td className="p-4">
                    <div className="flex items-center gap-2">
                      {g.tipos_aula?.nome}
                      {g.tipos_aula && <SeloZona id={g.tipos_aula.zona_alvo} />}
                    </div>
                  </td>
                  <td className="p-4">{g.duracao_min} min</td>
                  <td className="p-4">{g.vagas}</td>
                  <td className="p-4 text-suave">{g.salas?.nome}</td>
                  <td className="p-4 text-right">
                    {!g.ativa && <Selo>inativo</Selo>}{' '}
                    {admin && <Link href={`/gestao/horarios/${g.id}`} className="inline-block py-2 font-semibold text-rosa">Editar</Link>}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        </>
      )}

      {admin && (
        <Cartao className="mt-6">
          <h2 className="mb-1 font-bold">Gerar aulas</h2>
          <p className="mb-4 text-sm text-suave">
            Cria as aulas da grade a partir de hoje. Pode repetir: aulas que já existem não são duplicadas, e as canceladas não voltam.
          </p>
          {acaba && <p className="mb-4 text-sm font-semibold text-yellow-300">{acaba}</p>}
          <FormAcao acao={gerarAulas} rotulo="Gerar aulas" rotuloEnviando="Gerando…" className="flex flex-wrap items-end gap-4">
            <label className="flex flex-col gap-1 text-sm font-semibold">
              Período
              <select name="semanas" defaultValue="4" className={`${classeCampo} w-48`}>
                <option value="2">Próximas 2 semanas</option>
                <option value="4">Próximas 4 semanas</option>
                <option value="8">Próximas 8 semanas</option>
                <option value="12">Próximas 12 semanas</option>
              </select>
            </label>
          </FormAcao>
        </Cartao>
      )}

      {admin && (
        <Cartao className="mt-6">
          <h2 className="mb-1 font-bold">Feriado ou folga</h2>
          <p className="mb-4 text-sm text-suave">
            Cancela todas as aulas de um dia que ainda não começaram. Elas somem da TV e do app das alunas. Para cancelar uma só, abra a aula.
          </p>
          <FormAcao
            acao={cancelarDia}
            rotulo="Cancelar aulas do dia"
            rotuloEnviando="Cancelando…"
            perigo
            confirmar="Cancelar todas as aulas desse dia?"
            className="flex flex-wrap items-end gap-4"
          >
            <label className="flex flex-col gap-1 text-sm font-semibold">
              Dia
              <input type="date" name="dia" required min={hoje} className={`${classeCampo} w-48`} />
            </label>
          </FormAcao>
          {listaCanceladas.length > 0 && (
            <details className="mt-5">
              <summary className="min-h-11 cursor-pointer py-2 text-sm font-semibold">Aulas canceladas · {listaCanceladas.length}</summary>
              <ul className="mt-1 divide-y divide-borda text-sm">
                {listaCanceladas.map((a) => (
                  <li key={a.id} className="flex flex-wrap items-center justify-between gap-3 py-2">
                    <span>
                      {maiuscula(FORMATO_DIA.format(new Date(`${a.data}T12:00:00Z`)))} · <strong>{FORMATO_HORA.format(new Date(a.inicio_previsto))}</strong>
                      <span className="text-suave"> · {a.tipos_aula?.nome}</span>
                    </span>
                    <FormAcao acao={restaurarAula.bind(null, a.id)} rotulo="Restaurar" rotuloEnviando="…" discreto className="" />
                  </li>
                ))}
              </ul>
            </details>
          )}
        </Cartao>
      )}

      <h2 className="mb-1 mt-8 text-xl font-bold">Próximos 7 dias</h2>
      <p className="mb-3 text-sm text-suave">Toque numa aula para colocar alunas e pulseiras.</p>
      {porDia.size === 0 ? (
        <Vazio>Nenhuma aula gerada para os próximos dias.</Vazio>
      ) : (
        <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
          {[...porDia.entries()].map(([dia, lista]) => (
            <Cartao key={dia} className="p-4">
              <h3 className="mb-3 font-bold">{maiuscula(FORMATO_DIA.format(new Date(`${dia}T12:00:00Z`)))}</h3>
              <ul className="flex flex-col gap-2 text-sm">
                {lista.map((a) => (
                  <li key={a.id}>
                    <Link href={`/gestao/horarios/aula/${a.id}`} className="-mx-2 flex min-h-11 items-center gap-3 rounded-lg px-2 py-1 hover:bg-fundo">
                      <span className="w-12 font-bold">{FORMATO_HORA.format(new Date(a.inicio_previsto))}</span>
                      <span className="flex-1">{a.tipos_aula?.nome}{a.grade_id === null && <> <Selo>avulsa</Selo></>}</span>
                      {a.status !== 'cancelada' && <span className="text-suave">{textoAlunas(a.participacoes[0]?.count ?? 0)}</span>}
                      {a.status === 'em_andamento' && <Selo cor="rosa">ao vivo</Selo>}
                      {a.status === 'finalizada' && <Selo cor="ok">finalizada</Selo>}
                      {a.status === 'cancelada' && <Selo>cancelada</Selo>}
                      <span className="text-rosa" aria-hidden>›</span>
                    </Link>
                  </li>
                ))}
              </ul>
            </Cartao>
          ))}
        </div>
      )}
    </>
  );
}
