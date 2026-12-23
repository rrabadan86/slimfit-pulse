import Link from 'next/link';
import { notFound } from 'next/navigation';
import { EscolherAluna } from '@/components/escolherAluna';
import { FormAcao } from '@/components/formulario';
import { Avatar, Cartao, Selo, Titulo, Vazio, classeCampo, maiuscula, Voltar } from '@/components/ui';
import { exigirEquipe } from '@/lib/gestao';
import { supabaseServidor } from '@/lib/supabase/server';
import { urlsDasFotos } from '@/lib/fotos';
import { esquecida } from '@/lib/inicio';
import { lerSinal, type Sinal } from '@/lib/sinal';
import { SeloZona } from '../../../configuracoes/tipos-aula/zonas';
import { cancelarAula, restaurarAula } from '../../actions';
import { encerrarAula, removerAluna, vincularAluna } from '../actions';

type Aula = {
  id: string;
  data: string;
  inicio_previsto: string;
  duracao_min: number;
  status: 'agendada' | 'em_andamento' | 'finalizada' | 'cancelada';
  iniciada_em: string | null;
  finalizada_em: string | null;
  tipos_aula: { nome: string; zona_alvo: number } | null;
  grade_id: string | null;
  grades: { vagas: number } | null;
  salas: { nome: string } | null;
};
type Part = {
  id: string;
  usuario_id: string;
  pontos: number;
  calorias: number;
  min_alvo: number;
  posicao: number | null;
  sinal: Sinal | null;
  usuarios: { nome: string; foto_url: string | null } | null;
  pulseiras: { id: string; numero: number } | null;
};

type Livre = { id: string; numero: number; dona_id: string | null; dona: { nome: string } | null };

const HORA = new Intl.DateTimeFormat('pt-BR', { hour: '2-digit', minute: '2-digit', timeZone: 'America/Sao_Paulo' });
const DIA = new Intl.DateTimeFormat('pt-BR', { weekday: 'long', day: '2-digit', month: '2-digit', timeZone: 'UTC' });

export default async function PaginaAula({ params }: { params: Promise<{ id: string }> }) {
  const eu = await exigirEquipe();
  const { id } = await params;
  const sb = await supabaseServidor();
  const { data: a } = await sb
    .from('aulas')
    .select('id, data, grade_id, inicio_previsto, duracao_min, status, iniciada_em, finalizada_em, tipos_aula(nome, zona_alvo), grades(vagas), salas(nome)')
    .eq('id', id)
    .maybeSingle<Aula>();
  if (!a) notFound();

  const [{ data: parts }, { data: alunas }, { data: pulseiras }] = await Promise.all([
    sb
      .from('participacoes')
      .select('id, usuario_id, pontos, calorias, min_alvo, posicao, sinal, usuarios(nome, foto_url), pulseiras(id, numero)')
      .eq('aula_id', id),
    sb.from('usuarios').select('id, nome').eq('treina', true).eq('ativo', true).order('nome'),
    sb
      .from('pulseiras')
      .select('id, numero, dona_id, dona:usuarios!pulseiras_dona_id_fkey(nome)')
      .eq('status', 'ativa')
      .is('arquivada_em', null)
      .or('dona_id.is.null,ble_id.not.is.null')
      .order('numero'),
  ]);
  const lista = ((parts ?? []) as unknown as Part[]).sort((x, y) =>
    a.status === 'finalizada' ? (x.posicao ?? 99) - (y.posicao ?? 99) : (x.pulseiras?.numero ?? 0) - (y.pulseiras?.numero ?? 0),
  );
  const fotos = await urlsDasFotos(lista.map((p) => p.usuarios?.foto_url ?? null));
  const naAula = new Set(lista.map((p) => p.usuario_id));
  const pulseirasUsadas = new Set(lista.map((p) => p.pulseiras?.id));
  const cadastradas = (pulseiras ?? []) as unknown as Livre[];
  const doStudio = cadastradas.filter((p) => !p.dona_id && !pulseirasUsadas.has(p.id));
  // Sensor próprio (D66): só a dona pode usar.
  const proprios = cadastradas.filter((p) => p.dona_id && !naAula.has(p.dona_id));
  const foraDaAula = (alunas ?? []).filter((u) => !naAula.has(u.id));
  // Aula avulsa (D39) não tem grade: o limite são as pulseiras ativas.
  const vagas = a.grade_id === null ? Math.max(1, cadastradas.filter((p) => !p.dona_id).length) : (a.grades?.vagas ?? 9);
  const fim = new Date(a.inicio_previsto).getTime() + a.duracao_min * 60_000;
  const editavel = a.status === 'em_andamento' || (a.status === 'agendada' && fim > Date.now());
  const aberta = esquecida(a);
  const cheia = lista.length >= vagas;

  return (
    <>
      <Voltar href="/gestao/horarios">Horários</Voltar>
      <Titulo>
        {maiuscula(DIA.format(new Date(`${a.data}T12:00:00Z`)))} <span className="whitespace-nowrap">· {HORA.format(new Date(a.inicio_previsto))}</span>
      </Titulo>
      <div className="mb-6 flex flex-wrap items-center gap-3 text-sm">
        <span className="font-semibold">{a.tipos_aula?.nome}</span>
        {a.tipos_aula && <SeloZona id={a.tipos_aula.zona_alvo} />}
        {a.grade_id === null && <Selo>avulsa</Selo>}
        <span className="text-suave">{a.duracao_min} min · {a.salas?.nome}</span>
        <span className="text-suave">
          {lista.length} de {vagas} vagas
        </span>
        {a.status === 'em_andamento' && <Selo cor="rosa">ao vivo</Selo>}
        {a.status === 'finalizada' && <Selo cor="ok">finalizada</Selo>}
        {a.status === 'cancelada' && <Selo>cancelada</Selo>}
        {a.status === 'agendada' && !editavel && <Selo>não aconteceu</Selo>}
      </div>

      {aberta && (
        <Cartao className="mb-6 !border-yellow-500/60">
          <h2 className="mb-1 font-bold">Esta aula ficou aberta</h2>
          <p className="mb-4 text-sm text-suave">
            Se a TV ainda estiver com ela, finalize por lá: é a TV que envia os pontos. Sem a TV, encerre aqui para liberar a sala. Se a TV enviar os
            resultados depois, eles entram do mesmo jeito.
          </p>
          <FormAcao acao={encerrarAula.bind(null, a.id)} rotulo="Encerrar aula" rotuloEnviando="Encerrando…" discreto confirmar="Encerrar esta aula?" />
        </Cartao>
      )}

      {a.status === 'cancelada' && (
        <Cartao className="mb-6">
          <h2 className="mb-1 font-bold">Esta aula foi cancelada</h2>
          <p className="mb-4 text-sm text-suave">Ela não aparece na TV nem no app das alunas.</p>
          {eu.perfil === 'admin' && fim > Date.now() && (
            <FormAcao acao={restaurarAula.bind(null, a.id)} rotulo="Restaurar aula" rotuloEnviando="Restaurando…" discreto />
          )}
        </Cartao>
      )}

      {a.status !== 'cancelada' && <div className="grid gap-6 lg:grid-cols-[1fr_22rem]">
        <section>
          <h2 className="mb-3 text-lg font-bold">Alunas na aula</h2>
          {lista.length === 0 ? (
            <Vazio>Nenhuma aluna nesta aula ainda.</Vazio>
          ) : (
            <ul className="divide-y divide-borda rounded-2xl border border-borda bg-superficie">
              {lista.map((p) => (
                <li key={p.id}>
                  {editavel ? (
                    // Uma linha por aluna; trocar pulseira e remover aparecem ao tocar (D44).
                    <details className="group">
                      <summary className="flex cursor-pointer list-none items-center gap-3 px-4 py-3 hover:bg-fundo [&::-webkit-details-marker]:hidden">
                        <LinhaAluna p={p} foto={fotos.get(p.usuarios?.foto_url ?? '')} status={a.status} />
                        <span className="shrink-0 text-sm font-semibold text-suave">
                          <span className="group-open:hidden">Alterar ▾</span>
                          <span className="hidden group-open:inline">Fechar ▴</span>
                        </span>
                      </summary>
                      <div className="flex flex-wrap items-start gap-3 px-4 pb-4">
                        <FormAcao
                          acao={vincularAluna.bind(null, a.id)}
                          rotulo="Trocar"
                          limpar
                          rotuloEnviando="…"
                          discreto
                          className="flex flex-wrap items-center gap-2"
                        >
                          <input type="hidden" name="usuario_id" value={p.usuario_id} />
                          <select name="pulseira_id" aria-label={`Nova pulseira para ${p.usuarios?.nome}`} defaultValue="" className={`${classeCampo} !w-40`}>
                            <option value="" disabled>
                              Nova pulseira
                            </option>
                            {cadastradas
                              .filter((l) => l.dona_id === p.usuario_id && l.id !== p.pulseiras?.id)
                              .map((l) => <option key={l.id} value={l.id}>{l.numero} · sensor dela</option>)}
                            {doStudio.map((l) => <option key={l.id} value={l.id}>{l.numero}</option>)}
                          </select>
                        </FormAcao>
                        <FormAcao
                          acao={removerAluna.bind(null, a.id, p.usuario_id)}
                          rotulo="Remover da aula"
                          rotuloEnviando="…"
                          perigo
                          confirmar={`Tirar ${p.usuarios?.nome} desta aula?`}
                          className="flex items-center gap-2"
                        />
                      </div>
                    </details>
                  ) : (
                    <Link
                      href={`/gestao/alunas/${p.usuario_id}${a.status === 'finalizada' ? `/aula/${a.id}` : ''}`}
                      className="flex items-center gap-3 px-4 py-3 hover:bg-fundo"
                    >
                      <LinhaAluna p={p} foto={fotos.get(p.usuarios?.foto_url ?? '')} status={a.status} />
                      <span aria-hidden className="text-suave">›</span>
                    </Link>
                  )}
                </li>
              ))}
            </ul>
          )}
          {a.status === 'finalizada' && <SinalDaAula lista={lista} />}
        </section>

        {editavel && (
          <Cartao className="h-fit">
            <h2 className="mb-1 font-bold">Adicionar aluna</h2>
            <p className="mb-4 text-sm text-suave">
              {cheia ? 'Turma cheia.' : 'A professora também pode adicionar pela TV, na hora da aula.'}
            </p>
            {!cheia && (
              <FormAcao acao={vincularAluna.bind(null, a.id)} rotulo="Adicionar" rotuloEnviando="Adicionando…" limpar className="flex flex-col gap-4">
                <EscolherAluna name="usuario_id" rotulo="Aluna" alunas={foraDaAula} obrigatoria />
                <label className="flex flex-col gap-1 text-sm font-semibold">
                  Pulseira
                  <select name="pulseira_id" required defaultValue="" className={classeCampo}>
                    <option value="" disabled>
                      Escolha
                    </option>
                    {doStudio.map((l) => <option key={l.id} value={l.id}>{l.numero}</option>)}
                    {proprios.length > 0 && (
                      <optgroup label="Sensor da própria aluna">
                        {proprios.map((l) => <option key={l.id} value={l.id}>{l.numero} · {l.dona?.nome}</option>)}
                      </optgroup>
                    )}
                  </select>
                </label>
              </FormAcao>
            )}
          </Cartao>
        )}
      </div>}

      {eu.perfil === 'admin' && a.status === 'agendada' && editavel && (
        <div className="mt-8">
          <FormAcao
            acao={cancelarAula.bind(null, a.id)}
            rotulo="Cancelar aula"
            rotuloEnviando="Cancelando…"
            perigo
            confirmar={lista.length ? `Cancelar esta aula? ${lista.length === 1 ? 'A reserva de 1 aluna sai' : `As reservas de ${lista.length} alunas saem`}.` : 'Cancelar esta aula?'}
          />
        </div>
      )}
    </>
  );
}

const COR_SINAL = { bom: 'text-green-400', medio: 'text-yellow-300', ruim: 'text-red-400' };

/** Como cada pulseira se comportou (D73), da pior para a melhor. */
function SinalDaAula({ lista }: { lista: Part[] }) {
  const linhas = lista
    .flatMap((p) => {
      const s = lerSinal(p.sinal);
      return s ? [{ p, s }] : [];
    })
    .sort((x, y) => (x.s.pct ?? -1) - (y.s.pct ?? -1));
  if (linhas.length === 0) return null;
  return (
    <div className="mt-6">
      <h2 className="mb-1 text-lg font-bold">Sinal das pulseiras</h2>
      <p className="mb-3 text-sm text-suave">
        Quanto do tempo a TV recebeu os batimentos, da pior para a melhor. Quedas de até 1 minuto são completadas e não tiram pontos.
      </p>
      <ul className="divide-y divide-borda rounded-2xl border border-borda bg-superficie">
        {linhas.map(({ p, s }) => (
          <li key={p.id} className="flex items-center gap-4 px-4 py-3">
            <span className="w-9 shrink-0 text-lg font-bold">{p.pulseiras?.numero}</span>
            <div className="min-w-0 flex-1">
              <p className="font-semibold leading-tight">{p.usuarios?.nome}</p>
              <p className="text-sm text-suave">{s.detalhe}</p>
            </div>
            <strong className={`shrink-0 text-lg ${COR_SINAL[s.nivel]}`}>{s.pct === null ? 'sem sinal' : `${s.pct}%`}</strong>
          </li>
        ))}
      </ul>
    </div>
  );
}

function LinhaAluna({ p, foto, status }: { p: Part; foto?: string; status: Aula['status'] }) {
  return (
    <>
      {status === 'finalizada' && <span className="w-8 shrink-0 text-lg font-bold text-rosa">{p.posicao ?? '–'}º</span>}
      <Avatar nome={p.usuarios?.nome ?? '?'} url={foto} />
      <div className="min-w-0 flex-1">
        <p className="font-semibold leading-tight">{p.usuarios?.nome}</p>
        <p className="text-sm text-suave">
          Pulseira <strong className="text-texto">{p.pulseiras?.numero}</strong>
          {status === 'finalizada' &&
            ` · ${Number(p.pontos).toLocaleString('pt-BR')} pontos · ${Math.round(Number(p.calorias))} kcal · ${Number(p.min_alvo).toLocaleString('pt-BR')} min na zona-alvo`}
        </p>
      </div>
    </>
  );
}
