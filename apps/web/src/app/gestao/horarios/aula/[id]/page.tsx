import Link from 'next/link';
import { notFound } from 'next/navigation';
import { FormAcao } from '@/components/formulario';
import { Avatar, Cartao, Selo, Titulo, Vazio, classeCampo, maiuscula, Voltar } from '@/components/ui';
import { exigirEquipe } from '@/lib/gestao';
import { supabaseServidor } from '@/lib/supabase/server';
import { urlsDasFotos } from '@/lib/fotos';
import { SeloZona } from '../../../configuracoes/tipos-aula/zonas';
import { removerAluna, vincularAluna } from '../actions';

type Aula = {
  id: string;
  data: string;
  inicio_previsto: string;
  duracao_min: number;
  status: 'agendada' | 'em_andamento' | 'finalizada';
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
  usuarios: { nome: string; foto_url: string | null } | null;
  pulseiras: { id: string; numero: number } | null;
};

const HORA = new Intl.DateTimeFormat('pt-BR', { hour: '2-digit', minute: '2-digit', timeZone: 'America/Sao_Paulo' });
const DIA = new Intl.DateTimeFormat('pt-BR', { weekday: 'long', day: '2-digit', month: '2-digit', timeZone: 'UTC' });

export default async function PaginaAula({ params }: { params: Promise<{ id: string }> }) {
  await exigirEquipe();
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
      .select('id, usuario_id, pontos, calorias, min_alvo, posicao, usuarios(nome, foto_url), pulseiras(id, numero)')
      .eq('aula_id', id),
    sb.from('usuarios').select('id, nome').eq('perfil', 'aluna').eq('ativo', true).order('nome'),
    sb.from('pulseiras').select('id, numero').eq('status', 'ativa').is('arquivada_em', null).order('numero'),
  ]);
  const lista = ((parts ?? []) as unknown as Part[]).sort((x, y) =>
    a.status === 'finalizada' ? (x.posicao ?? 99) - (y.posicao ?? 99) : (x.pulseiras?.numero ?? 0) - (y.pulseiras?.numero ?? 0),
  );
  const fotos = await urlsDasFotos(lista.map((p) => p.usuarios?.foto_url ?? null));
  const naAula = new Set(lista.map((p) => p.usuario_id));
  const pulseirasUsadas = new Set(lista.map((p) => p.pulseiras?.id));
  const livres = (pulseiras ?? []).filter((p) => !pulseirasUsadas.has(p.id));
  const foraDaAula = (alunas ?? []).filter((u) => !naAula.has(u.id));
  // Aula avulsa (D39) não tem grade: o limite são as pulseiras ativas.
  const vagas = a.grade_id === null ? Math.max(1, (pulseiras ?? []).length) : (a.grades?.vagas ?? 9);
  const fim = new Date(a.inicio_previsto).getTime() + a.duracao_min * 60_000;
  const editavel = a.status === 'em_andamento' || (a.status === 'agendada' && fim > Date.now());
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
        {a.status === 'agendada' && !editavel && <Selo>não aconteceu</Selo>}
      </div>

      <div className="grid gap-6 lg:grid-cols-[1fr_22rem]">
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
                          rotuloEnviando="…"
                          discreto
                          className="flex flex-wrap items-center gap-2"
                        >
                          <input type="hidden" name="usuario_id" value={p.usuario_id} />
                          <select name="pulseira_id" aria-label={`Nova pulseira para ${p.usuarios?.nome}`} defaultValue="" className={`${classeCampo} !w-40`}>
                            <option value="" disabled>
                              Nova pulseira
                            </option>
                            {livres.map((l) => (
                              <option key={l.id} value={l.id}>
                                {l.numero}
                              </option>
                            ))}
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
        </section>

        {editavel && (
          <Cartao className="h-fit">
            <h2 className="mb-1 font-bold">Adicionar aluna</h2>
            <p className="mb-4 text-sm text-suave">
              {cheia ? 'Turma cheia.' : 'A professora também pode adicionar pela TV, na hora da aula.'}
            </p>
            {!cheia && (
              <FormAcao acao={vincularAluna.bind(null, a.id)} rotulo="Adicionar" rotuloEnviando="Adicionando…" className="flex flex-col gap-4">
                <label className="flex flex-col gap-1 text-sm font-semibold">
                  Aluna
                  <select name="usuario_id" required defaultValue="" className={classeCampo}>
                    <option value="" disabled>
                      Escolha
                    </option>
                    {foraDaAula.map((u) => (
                      <option key={u.id} value={u.id}>
                        {u.nome}
                      </option>
                    ))}
                  </select>
                </label>
                <label className="flex flex-col gap-1 text-sm font-semibold">
                  Pulseira
                  <select name="pulseira_id" required defaultValue="" className={classeCampo}>
                    <option value="" disabled>
                      Escolha
                    </option>
                    {livres.map((l) => (
                      <option key={l.id} value={l.id}>
                        {l.numero}
                      </option>
                    ))}
                  </select>
                </label>
              </FormAcao>
            )}
          </Cartao>
        )}
      </div>
    </>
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
