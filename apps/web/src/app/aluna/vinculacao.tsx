'use client';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useCallback, useEffect, useRef, useState } from 'react';
import { Avatar, maiuscula } from '@/components/ui';
import { supabaseNavegador } from '@/lib/supabase/client';
import { diaDaAula, mostraContagem, semBatimentos, textoAbre, nomeAula, contagem, diaLocal, erroVinculo, hora, lugar, num, textoComeco, type AulaAluna, type PulseiraGrade } from '@/lib/aluna';
import { carregarInicio, maisNova, type DadosVez, type InfoAula } from '@/lib/alunaDados';
import { fraseDoDia, saudacao } from '@/lib/saudacao';

const ATUALIZA_MS = 5000;

/** Última leitura vista: ao voltar pelo menu, a tela guardada pode ser de minutos atrás (D49). */
let ultimaLeitura: DadosVez | null = null;

type Props = { inicial: DadosVez; nome: string; foto?: string; bloqueio?: React.ReactNode; aviso?: React.ReactNode };

export function Vinculacao({ inicial, nome, foto, bloqueio = null, aviso = null }: Props) {
  const [dados, setDados] = useState(() => maisNova(inicial, ultimaLeitura));
  const router = useRouter();
  const [agora, setAgora] = useState(() => Date.now());
  const [escolhida, setEscolhida] = useState<string | null>(null);
  const [atrasada, setAtrasada] = useState(false);
  const [trocando, setTrocando] = useState(false);
  const [enviando, setEnviando] = useState(false);
  const [erro, setErro] = useState<string | null>(null);

  const recarregar = useCallback(async () => {
    try {
      const { vez } = await carregarInicio(supabaseNavegador());
      // Uma resposta atrasada não pode desfazer na tela o que acabou de mudar.
      ultimaLeitura = maisNova(vez, ultimaLeitura);
      setDados(ultimaLeitura);
    } catch {
      // Sem internet por um instante: mantém o que está na tela e tenta de novo no próximo ciclo.
    }
  }, []);

  useEffect(() => {
    void recarregar();
    const t = setInterval(recarregar, ATUALIZA_MS);
    return () => clearInterval(t);
  }, [recarregar]);

  useEffect(() => {
    const t = setInterval(() => setAgora(Date.now()), 1000);
    return () => clearInterval(t);
  }, []);

  // A aula dela terminou: o Histórico que o menu carregou antes ficou velho.
  const situacaoUltima = `${dados.ultima?.aula_id}:${dados.ultima?.status}`;
  const situacaoVista = useRef(situacaoUltima);
  useEffect(() => {
    if (situacaoVista.current === situacaoUltima) return;
    situacaoVista.current = situacaoUltima;
    router.refresh();
  }, [situacaoUltima, router]);

  // Quando a contagem chega a zero, confere na hora em vez de esperar o ciclo.
  const faltaMs = dados.abreEm ? new Date(dados.abreEm).getTime() - agora : null;
  useEffect(() => {
    if (dados.estado === 'fechada' && faltaMs !== null && faltaMs <= 0) void recarregar();
  }, [dados.estado, faltaMs, recarregar]);

  // Se a pulseira escolhida foi pega por outra aluna, solta a escolha.
  useEffect(() => {
    if (escolhida && dados.pulseiras.find((p) => p.pulseira_id === escolhida)?.estado !== 'livre') setEscolhida(null);
  }, [dados.pulseiras, escolhida]);

  const minha = dados.pulseiras.find((p) => p.estado === 'minha') ?? null;

  async function vincular() {
    if (!dados.aula || !escolhida) return;
    setEnviando(true);
    setErro(null);
    const { error } = await supabaseNavegador().rpc('vincular_pulseira', { p_aula: dados.aula.id, p_pulseira: escolhida });
    if (error) setErro(erroVinculo(error.message));
    else {
      setEscolhida(null);
      setTrocando(false);
    }
    await recarregar();
    setEnviando(false);
  }

  async function desvincular() {
    if (!dados.aula || !window.confirm('Sair desta aula? A pulseira fica livre para outra aluna.')) return;
    setEnviando(true);
    setErro(null);
    const { error } = await supabaseNavegador().rpc('desvincular_pulseira', { p_aula: dados.aula.id });
    if (error) setErro('Não deu para sair da aula. Tente de novo.');
    await recarregar();
    setEnviando(false);
  }

  const resumoHoje = dados.ultima?.status === 'finalizada' &&
    diaLocal(new Date(dados.ultima.inicio)) === diaLocal(new Date(agora)) ? dados.ultima : null;

  // Na hora de escolher a pulseira, a lista vem primeiro e o resumo de hoje desce.
  const escolhendo = dados.estado === 'aberta' || (dados.estado === 'em_andamento' && atrasada && !minha);

  return (
    <>
      <Saudacao nome={nome} foto={foto} dados={dados} agora={new Date(agora)} />
      {aviso}
      {resumoHoje && !escolhendo && <CartaoUltimoResumo aula={resumoHoje} />}

      {!dados.estado || !dados.aula ? (
        <section className="rounded-3xl bg-superficie p-6">
          <p className="text-xs font-bold tracking-widest text-suave">SUA PRÓXIMA AULA</p>
          <p className="mt-3 text-lg font-semibold">Nenhuma aula prevista por agora.</p>
          <p className="mt-1 text-sm text-suave">Quando houver, ela aparece aqui.</p>
        </section>
      ) : bloqueio && !minha ? (
        bloqueio
      ) : dados.estado === 'fechada' ? (
        <Fechada aula={dados.aula} abreEm={dados.abreEm!} faltaMs={faltaMs} agora={agora} />
      ) : dados.estado === 'em_andamento' && minha ? (
        <NaAula aula={dados.aula} numero={minha.numero} />
      ) : dados.estado === 'em_andamento' && !atrasada ? (
        <Bloqueado
          titulo={dados.proxima ? `Aula das ${hora(dados.proxima.inicio_previsto)}` : 'Aula em andamento'}
          texto={dados.proxima ? 'A escolha da pulseira abre quando a aula atual terminar.' : 'Nenhuma outra aula prevista por agora.'}
          aviso={`Aula das ${hora(dados.aula.inicio_previsto)} em andamento…${dados.proxima ? ` A das ${hora(dados.proxima.inicio_previsto)} libera depois.` : ''}`}
          extra={
            <button type="button" onClick={() => setAtrasada(true)} className="mt-4 min-h-12 w-full rounded-2xl border border-borda px-4 py-3 text-sm font-bold">
              Cheguei atrasada para a aula das {hora(dados.aula.inicio_previsto)}
            </button>
          }
        />
      ) : minha && !trocando ? (
        <Confirmada
          aula={dados.aula} numero={minha.numero} agora={agora} enviando={enviando} erro={erro}
          aoTrocar={() => { setErro(null); setTrocando(true); }} aoSair={desvincular}
        />
      ) : (
        <>
          <section className="rounded-3xl bg-superficie p-5">
            <p className="text-xs font-bold tracking-widest text-suave">{dados.estado === 'em_andamento' ? 'AULA EM ANDAMENTO' : 'SUA PRÓXIMA AULA'}</p>
            <p className="mt-2 text-2xl font-bold">
              {dados.aula.tipo} · {hora(dados.aula.inicio_previsto)}
            </p>
            <p suppressHydrationWarning className="mt-1 text-sm text-suave">
              Hoje · {textoComeco(dados.aula.inicio_previsto, new Date(agora))}
              {dados.aula.zona_alvo ? ` · zona-alvo Z${dados.aula.zona_alvo}` : ''}
            </p>
          </section>

          <section>
            <h2 className="mb-3 text-lg font-bold">{minha ? `Trocar a pulseira ${minha.numero} por qual?` : 'Escolha sua pulseira'}</h2>
            {dados.pulseiras.length === 0 ? (
              <p className="text-sm text-suave">Nenhuma pulseira cadastrada.</p>
            ) : (
              <div className="grid grid-cols-4 gap-3">
                {dados.pulseiras.map((p) => (
                  <BotaoPulseira key={p.pulseira_id} p={p} selecionada={escolhida === p.pulseira_id} aoEscolher={() => setEscolhida(p.pulseira_id)} />
                ))}
              </div>
            )}
            <Legenda />
          </section>

          {/* Fica colado acima do menu enquanto a lista não cabe na tela (D44). */}
          <div className="sticky bottom-[calc(4rem+env(safe-area-inset-bottom))] z-10 -mx-5 flex flex-col gap-3 bg-fundo px-5 py-3">
            {erro && <p role="alert" className="rounded-2xl bg-red-950 px-4 py-3 text-sm font-semibold text-red-300">{erro}</p>}
            <button
              type="button"
              disabled={!escolhida || enviando}
              onClick={vincular}
              className="h-14 w-full rounded-2xl bg-rosa px-4 text-lg font-bold text-white disabled:bg-[#27272A] disabled:text-base disabled:text-suave"
            >
              {enviando
                ? 'Enviando…'
                : escolhida
                  ? `${minha ? 'Trocar para' : 'Vincular'} pulseira ${dados.pulseiras.find((p) => p.pulseira_id === escolhida)?.numero}`
                  : minha ? 'Toque na nova pulseira' : 'Escolha uma pulseira'}
            </button>
          </div>
          {minha ? (
            <button
              type="button" disabled={enviando}
              onClick={() => { setErro(null); setEscolhida(null); setTrocando(false); }}
              className="-mt-3 min-h-11 text-center text-sm font-semibold text-suave underline"
            >
              Continuar com a {minha.numero}
            </button>
          ) : (
            <p className="-mt-3 text-center text-sm text-suave">Seu nome aparece na TV assim que vincular</p>
          )}
        </>
      )}
      {resumoHoje && escolhendo && <CartaoUltimoResumo aula={resumoHoje} />}
    </>
  );
}

/** "Boa tarde, Juliana!" com a foto e uma linha sobre o dia ou a semana dela (D51). */
function Saudacao({ nome, foto, dados, agora }: { nome: string; foto?: string; dados: DadosVez; agora: Date }) {
  return (
    <Link href="/aluna/perfil" aria-label="Meu perfil" className="flex items-center gap-4">
      <span className="shrink-0 rounded-full ring-2 ring-rosa ring-offset-2 ring-offset-fundo">
        <Avatar nome={nome} url={foto} tamanho={60} />
      </span>
      <span className="min-w-0">
        <span suppressHydrationWarning className="block text-balance text-2xl font-bold leading-tight [overflow-wrap:anywhere]">
          {saudacao(agora)}, {nome.split(' ')[0]}!
        </span>
        <span suppressHydrationWarning className="mt-0.5 block text-sm text-suave">{fraseDoDia(dados, agora)}</span>
      </span>
    </Link>
  );
}

function BotaoPulseira({ p, selecionada, aoEscolher }: { p: PulseiraGrade; selecionada: boolean; aoEscolher: () => void }) {
  const estilo =
    selecionada ? 'bg-rosa text-white border-2 border-[#F9A8D4]'
    : p.estado === 'minha' ? 'bg-rosa/20 text-rosa border-2 border-rosa'
    : p.estado === 'em_uso' ? 'border border-dashed border-borda text-[#71717A] line-through'
    : 'border border-[#71717A] bg-[#3F3F46] text-white';
  return (
    <button
      type="button"
      disabled={p.estado !== 'livre'}
      onClick={aoEscolher}
      aria-pressed={selecionada}
      aria-label={`Pulseira ${p.numero}${p.estado === 'em_uso' ? ', em uso' : p.estado === 'minha' ? ', a sua' : ''}`}
      className={`flex h-16 items-center justify-center rounded-2xl text-xl font-bold ${estilo}`}
    >
      {p.numero}
    </button>
  );
}

function Legenda() {
  const item = (cor: string, texto: string) => (
    <span className="flex items-center gap-1.5">
      <span className={`inline-block h-3 w-3 rounded ${cor}`} />
      {texto}
    </span>
  );
  return (
    <div className="mt-3 flex flex-wrap gap-4 text-xs text-suave">
      {item('border border-[#71717A] bg-[#3F3F46]', 'livre')}
      {item('border border-dashed border-[#71717A]', 'em uso')}
      {item('bg-rosa', 'sua escolha')}
    </div>
  );
}

/** Antes de abrir: qual é a próxima aula e quando escolher a pulseira. Sem botão apagado (D48). */
function Fechada({ aula, abreEm, faltaMs, agora }: { aula: InfoAula; abreEm: string; faltaMs: number | null; agora: number }) {
  return (
    <section className="rounded-3xl bg-superficie p-5">
      <p className="text-xs font-bold tracking-widest text-suave">SUA PRÓXIMA AULA</p>
      <h1 className="mt-2 text-2xl font-bold">{aula.tipo} · {hora(aula.inicio_previsto)}</h1>
      <p suppressHydrationWarning className="mt-1 text-sm text-suave">
        {maiuscula(diaDaAula(aula.inicio_previsto, new Date(agora)))}
        {aula.zona_alvo ? ` · zona-alvo Z${aula.zona_alvo}` : ''}
      </p>
      <div className="mt-5 rounded-2xl bg-fundo px-4 py-5 text-center">
        <p suppressHydrationWarning className="text-balance font-bold">{textoAbre(abreEm, new Date(agora))}</p>
        {mostraContagem(faltaMs) && (
          <p suppressHydrationWarning className="mt-3 text-5xl font-bold tabular-nums text-rosa" aria-live="off">{contagem(faltaMs)}</p>
        )}
        <p className="mt-2 text-sm text-suave">A lista abre sozinha aqui.</p>
      </div>
    </section>
  );
}

/** Pulseira vinculada, antes de a aula começar: deixa claro que não falta nada (D48). */
function Confirmada({ aula, numero, agora, enviando, erro, aoTrocar, aoSair }: {
  aula: InfoAula; numero: number; agora: number; enviando: boolean; erro: string | null; aoTrocar: () => void; aoSair: () => void;
}) {
  return (
    <>
      <section role="status" className="flex flex-col items-center rounded-3xl bg-rosa px-6 py-8 text-center text-white">
        <p className="flex items-center gap-2 text-lg font-bold">
          <svg aria-hidden width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="3" strokeLinecap="round" strokeLinejoin="round">
            <path d="M5 13l4 4L19 7" />
          </svg>
          Tudo certo!
        </p>
        <p className="mt-4 text-sm font-semibold">Sua pulseira é a</p>
        <p className="text-7xl font-extrabold leading-tight">{numero}</p>
        <p className="mt-3 text-lg font-bold">{aula.tipo} · {hora(aula.inicio_previsto)}</p>
        <p suppressHydrationWarning className="text-sm font-semibold">
          {textoComeco(aula.inicio_previsto, new Date(agora))}
          {aula.zona_alvo ? ` · zona-alvo Z${aula.zona_alvo}` : ''}
        </p>
        <p className="mt-4 text-sm font-semibold">Coloque no braço. Seu nome já aparece na TV.</p>
      </section>
      {erro && <p role="alert" className="rounded-2xl bg-red-950 px-4 py-3 text-sm font-semibold text-red-300">{erro}</p>}
      <div className="grid grid-cols-2 gap-3">
        <button type="button" disabled={enviando} onClick={aoTrocar} className="min-h-12 rounded-2xl border border-borda px-3 text-sm font-bold">
          Trocar pulseira
        </button>
        <button type="button" disabled={enviando} onClick={aoSair} className="min-h-12 rounded-2xl border border-borda px-3 text-sm font-bold text-suave">
          {enviando ? 'Enviando…' : 'Não vou mais'}
        </button>
      </div>
    </>
  );
}

/** Outra aula em andamento: esta ainda não abriu. */
function Bloqueado({ titulo, texto, aviso, extra }: { titulo: string; texto: string; aviso: string; extra: React.ReactNode }) {
  return (
    <section className="rounded-3xl bg-superficie p-5">
      <h1 className="text-2xl font-bold">{titulo}</h1>
      <p className="mt-1 text-sm text-suave">{texto}</p>
      <p className="mt-5 flex items-start gap-2 rounded-2xl bg-fundo px-4 py-3 text-left text-sm">
        <span aria-hidden className="mt-1.5 inline-block h-2 w-2 shrink-0 animate-pulse rounded-full bg-z4" />
        {aviso}
      </p>
      {extra}
    </section>
  );
}

function NaAula({ aula, numero }: { aula: InfoAula; numero: number }) {
  return (
    <section className="flex flex-col items-center rounded-3xl bg-rosa px-6 py-8 text-center text-white">
      <p className="text-xs font-bold tracking-widest">VOCÊ ESTÁ NA AULA</p>
      <p className="mt-3 text-7xl font-extrabold leading-tight">{numero}</p>
      <p className="text-sm font-semibold">sua pulseira</p>
      <p className="mt-5 text-lg font-bold">{aula.tipo} · {hora(aula.inicio_previsto)}</p>
      {aula.zona_alvo > 0 && <p className="text-sm font-semibold">zona-alvo Z{aula.zona_alvo}</p>}
      <p className="mt-5 text-sm font-semibold">Seu resumo aparece aqui quando a aula terminar.</p>
    </section>
  );
}

function CartaoUltimoResumo({ aula }: { aula: AulaAluna }) {
  return (
    <Link href={`/aluna/resumo/${aula.aula_id}`} className="flex items-center justify-between gap-3 rounded-3xl border border-rosa/40 bg-rosa/10 px-5 py-4">
      <span className="min-w-0">
        <span className="block text-xs font-bold tracking-widest text-rosa">SUA AULA DE HOJE</span>
        <span className="mt-1 block font-bold">{nomeAula(aula.tipo, aula.avulsa)} · {hora(aula.inicio)}</span>
        <span className="block text-sm text-suave">
          {semBatimentos(aula) ? 'Sem batimentos registrados' : (
            <>
              <span className="whitespace-nowrap">{lugar(aula.posicao)}</span> · <span className="whitespace-nowrap">{Math.round(num(aula.calorias))} kcal</span> ·{' '}
              <span className="whitespace-nowrap">{Math.round(num(aula.pontos))} pontos</span>
            </>
          )}
        </span>
      </span>
      <span className="shrink-0 whitespace-nowrap text-sm font-bold text-rosa">Ver →</span>
    </Link>
  );
}
