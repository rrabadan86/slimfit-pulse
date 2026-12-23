'use client';
import { useRouter } from 'next/navigation';
import { useCallback, useEffect, useState } from 'react';
import { erroSensor, nomesDosSensores, ouvindoAgora, type DadosSensor } from '@/lib/sensor';
import { supabaseNavegador } from '@/lib/supabase/client';

const ATUALIZA_MS = 4000;

export function EscolherSensor({ inicial }: { inicial: DadosSensor }) {
  const router = useRouter();
  const [d, setD] = useState(inicial);
  const [trocando, setTrocando] = useState(false);
  const [escolhido, setEscolhido] = useState<string | null>(null);
  const [enviando, setEnviando] = useState(false);
  const [erro, setErro] = useState<string | null>(null);

  const recarregar = useCallback(async () => {
    const { data } = await supabaseNavegador().rpc('aluna_sensor');
    if (data) setD(data as DadosSensor); // sem internet por um instante: fica o que está na tela
  }, []);
  useEffect(() => {
    const t = setInterval(() => { if (document.visibilityState === 'visible') void recarregar(); }, ATUALIZA_MS);
    return () => clearInterval(t);
  }, [recarregar]);

  // O sensor escolhido saiu de perto da TV: solta a escolha.
  useEffect(() => {
    if (escolhido && !d.perto.some((s) => s.id === escolhido)) setEscolhido(null);
  }, [d.perto, escolhido]);

  async function enviar(acao: () => PromiseLike<{ error: { message: string } | null }>) {
    setEnviando(true);
    setErro(null);
    const { error } = await acao();
    if (error) setErro(erroSensor(error.message));
    else {
      setEscolhido(null);
      setTrocando(false);
      router.refresh(); // o Perfil que o menu guardou ficou velho
    }
    await recarregar();
    setEnviando(false);
  }
  const aviso = erro && <p role="alert" className="rounded-2xl bg-red-950 px-4 py-3 text-sm font-semibold text-red-300">{erro}</p>;

  if (d.meu && !trocando) {
    const ouvindo = ouvindoAgora(d.meu);
    return (
      <>
        <section role="status" className="flex flex-col items-center rounded-3xl bg-rosa px-6 py-8 text-center text-white">
          <p className="text-sm font-semibold">Seu número é o</p>
          <p className="text-7xl font-extrabold leading-tight">{d.meu.numero}</p>
          <p className="mt-2 text-lg font-bold [overflow-wrap:anywhere]">{d.meu.nome}</p>
          <p suppressHydrationWarning className="mt-3 text-sm font-semibold">
            {ouvindo ? `A TV está ouvindo agora${d.meu.bateria != null ? ` · bateria ${d.meu.bateria}%` : ''}` : 'A TV não está ouvindo agora'}
          </p>
        </section>
        <p className="text-sm text-suave">
          Quando a aula abrir, toque em <strong className="text-texto">Meu sensor · {d.meu.numero}</strong>. Se esquecer o sensor ou ele ficar sem bateria,
          escolha uma pulseira do studio naquele dia.
        </p>
        <p className="text-sm text-suave">Antes da aula, feche no celular o app do sensor, o Strava e parecidos: conectados, eles podem impedir a TV de ouvir.</p>
        {aviso}
        <div className="grid grid-cols-2 gap-3">
          <button type="button" disabled={enviando} onClick={() => { setErro(null); setTrocando(true); }} className="min-h-12 rounded-2xl border border-borda px-3 text-sm font-bold">
            Trocar de sensor
          </button>
          <button
            type="button" disabled={enviando}
            onClick={() => { if (window.confirm('Tirar este sensor do seu cadastro? Suas aulas continuam no histórico.')) void enviar(() => supabaseNavegador().rpc('aluna_tirar_sensor')); }}
            className="min-h-12 rounded-2xl border border-borda px-3 text-sm font-bold text-suave"
          >
            {enviando ? 'Enviando…' : 'Tirar'}
          </button>
        </div>
      </>
    );
  }

  const lista = nomesDosSensores(d.perto);
  return (
    <>
      {!trocando && <p className="text-suave">Tem uma cinta ou braçadeira Bluetooth de batimentos? Cadastre uma vez e use nas aulas.</p>}
      <ol className="flex list-decimal flex-col gap-2 rounded-3xl bg-superficie py-5 pl-10 pr-5 text-sm">
        <li>Coloque {trocando ? 'o sensor novo' : 'o sensor'} no corpo e fique perto da TV do studio.</li>
        <li>Feche no celular o app dele, o Strava e parecidos.</li>
        <li>Toque no seu sensor na lista abaixo.</li>
      </ol>

      <section>
        <h2 className="mb-3 flex items-center gap-2 text-lg font-bold">
          Sensores perto da TV
          {d.tv_ligada && <span aria-hidden className="inline-block h-2 w-2 animate-pulse rounded-full bg-rosa" />}
        </h2>
        {!d.tv_ligada ? (
          <p className="rounded-2xl bg-superficie px-4 py-4 text-sm text-suave">A TV do studio está desligada ou sem internet agora. Faça isto quando estiver no studio, com a TV ligada.</p>
        ) : lista.length === 0 ? (
          <p className="rounded-2xl bg-superficie px-4 py-4 text-sm text-suave">Procurando… Pode levar meio minuto para aparecer. A lista atualiza sozinha.</p>
        ) : (
          <ul className="flex flex-col gap-2">
            {lista.map((s) => (
              <li key={s.id}>
                <button
                  type="button" aria-pressed={escolhido === s.id} onClick={() => setEscolhido(s.id)}
                  className={`flex min-h-14 w-full flex-col justify-center rounded-2xl border-2 px-4 py-2 text-left ${escolhido === s.id ? 'border-rosa bg-rosa/20' : 'border-borda bg-superficie'}`}
                >
                  <span className="font-bold [overflow-wrap:anywhere]">{s.nome}</span>
                  {s.detalhe && <span className="text-xs text-suave">{s.detalhe}</span>}
                </button>
              </li>
            ))}
          </ul>
        )}
        <p className="mt-3 text-xs text-suave">Escolha só o que é seu. As pulseiras do studio têm número na etiqueta e não precisam disto. Na dúvida, chame a professora.</p>
      </section>

      {aviso}
      {lista.length > 0 && d.tv_ligada && (
        <button
          type="button" disabled={!escolhido || enviando}
          onClick={() => void enviar(() => supabaseNavegador().rpc('aluna_escolher_sensor', { p_sensor: escolhido }))}
          className="h-14 w-full rounded-2xl bg-rosa px-4 text-lg font-bold text-white disabled:bg-[#27272A] disabled:text-base disabled:text-suave"
        >
          {enviando ? 'Enviando…' : escolhido ? 'Este é o meu' : 'Escolha o seu sensor'}
        </button>
      )}
      {trocando && (
        <button type="button" disabled={enviando} onClick={() => { setErro(null); setEscolhido(null); setTrocando(false); }} className="min-h-11 text-center text-sm font-semibold text-suave underline">
          Continuar com o atual
        </button>
      )}
    </>
  );
}
