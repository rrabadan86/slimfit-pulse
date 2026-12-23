'use client';
import Link from 'next/link';
import { useActionState, useEffect, useState } from 'react';
import { Selo } from '@/components/ui';
import { textoConfirmacao } from '@/lib/pulseiras';
import { excluirPulseiras } from './actions';
import { comRede } from '@/lib/semRede';

export type Pulseira = {
  id: string;
  numero: number;
  modelo: string;
  ble_id: string | null;
  ant_id: number | null;
  status: 'ativa' | 'manutencao';
  bateria: number | null;
  ultimo_sinal: string | null;
  ultima_aluna: string | null;
  ultima_aula: string | null;
  ultimo_batimento: string | null;
  tem_historico: boolean;
  arquivada_em: string | null;
  /** Sensor próprio (D66): a dona. */
  dona_id: string | null;
  dona_nome: string | null;
};

const QUANDO = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeStyle: 'short', timeZone: 'America/Sao_Paulo' });
const caixa = 'h-5 w-5 cursor-pointer accent-rosa';

/** Lista de pulseiras com seleção para excluir em lote. */
export function TabelaPulseiras({ lista }: { lista: Pulseira[] }) {
  const [marcadas, setMarcadas] = useState<Set<string>>(new Set());
  const [estado, executar, enviando] = useActionState(comRede(excluirPulseiras), undefined);

  useEffect(() => {
    if (estado?.ok) setMarcadas(new Set());
  }, [estado]);

  const todas = lista.length > 0 && marcadas.size === lista.length;
  const alternar = (id: string) =>
    setMarcadas((m) => {
      const n = new Set(m);
      if (n.has(id)) n.delete(id);
      else n.add(id);
      return n;
    });
  const escolhidas = lista.filter((p) => marcadas.has(p.id));
  const comHistorico = escolhidas.filter((p) => p.tem_historico).length;

  return (
    <form
      action={executar}
      onSubmit={(e) => {
        if (!window.confirm(textoConfirmacao(escolhidas.length - comHistorico, comHistorico))) e.preventDefault();
      }}
    >
      {[...marcadas].map((id) => (
        <input key={id} type="hidden" name="ids" value={id} />
      ))}

      {(marcadas.size > 0 || estado) && (
        <div className="sticky top-16 z-10 mb-3 lg:top-2 flex flex-wrap items-center gap-4 rounded-xl border border-borda bg-superficie px-4 py-3">
          {marcadas.size > 0 && (
            <>
              <span className="text-sm font-semibold">
                {marcadas.size} selecionada{marcadas.size > 1 ? 's' : ''}
              </span>
              <button
                type="submit"
                disabled={enviando}
                className="h-10 rounded-xl border border-red-500/60 px-5 text-sm font-bold text-red-400 hover:bg-red-500/10 disabled:opacity-60"
              >
                {enviando ? 'Excluindo…' : 'Excluir'}
              </button>
              <button type="button" onClick={() => setMarcadas(new Set())} className="text-sm text-suave hover:text-texto">
                Limpar seleção
              </button>
            </>
          )}
          {estado?.erro && (
            <p role="alert" className="text-sm font-semibold text-red-400">
              {estado.erro}
            </p>
          )}
          {estado?.ok && marcadas.size === 0 && <p className="text-sm font-semibold text-green-400">{estado.ok}</p>}
        </div>
      )}

      <ul className="grid gap-3 sm:grid-cols-2 xl:hidden">
        {lista.map((p) => (
          <li key={p.id} className={`flex rounded-2xl border bg-superficie ${marcadas.has(p.id) ? 'border-rosa' : 'border-borda'}`}>
            <label className="flex items-start py-5 pl-4 pr-3">
              <input
                type="checkbox"
                aria-label={`Selecionar pulseira ${p.numero}`}
                className={caixa}
                checked={marcadas.has(p.id)}
                onChange={() => alternar(p.id)}
              />
            </label>
            <Link href={`/gestao/configuracoes/pulseiras/${p.id}`} className="min-w-0 flex-1 py-4 pr-4">
              <span className="flex items-center justify-between gap-2">
                <span className="flex items-center gap-2 text-xl font-bold">{p.numero} {p.dona_id && <Selo>da aluna</Selo>}</span>
                <span className="flex items-center gap-2 text-sm">
                  {p.bateria != null && <span className={p.bateria <= 15 ? 'font-bold text-red-400' : 'text-suave'}>bateria {p.bateria}%</span>}
                  {p.status === 'ativa' ? <Selo cor="ok">ativa</Selo> : <Selo cor="alerta">manutenção</Selo>}
                </span>
              </span>
              <span className="mt-1 block text-sm">{p.dona_nome ? `Sensor de ${p.dona_nome}` : p.ultima_aluna ? `Última: ${p.ultima_aluna}` : 'Nunca usada'}</span>
              <span className="block text-xs text-suave">
                {p.ultimo_sinal ? `Último sinal ${QUANDO.format(new Date(p.ultimo_sinal))}` : 'Sem sinal ainda'}
              </span>
              <span className="block truncate text-xs text-suave">
                {p.modelo} · {p.ble_id ?? (p.ant_id != null ? `ANT+ ${p.ant_id}` : <span className="text-yellow-300">sem ID</span>)}
              </span>
            </Link>
          </li>
        ))}
      </ul>
      <div className="hidden overflow-x-auto rounded-2xl border border-borda bg-superficie xl:block">
        <table className="w-full text-sm">
          <thead className="text-left text-suave">
            <tr>
              <th className="w-12 p-4">
                <input
                  type="checkbox"
                  aria-label="Selecionar todas"
                  className={caixa}
                  checked={todas}
                  onChange={() => setMarcadas(todas ? new Set() : new Set(lista.map((p) => p.id)))}
                />
              </th>
              <th className="p-4">Nº</th>
              <th className="p-4">Modelo</th>
              <th className="p-4">ID</th>
              <th className="p-4">Bateria</th>
              <th className="p-4">Último sinal</th>
              <th className="p-4">Última aluna</th>
              <th className="p-4">Status</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-borda">
            {lista.map((p) => (
              <tr key={p.id} className={marcadas.has(p.id) ? 'bg-rosa/5' : 'hover:bg-fundo'}>
                <td className="p-4">
                  <input
                    type="checkbox"
                    aria-label={`Selecionar pulseira ${p.numero}`}
                    className={caixa}
                    checked={marcadas.has(p.id)}
                    onChange={() => alternar(p.id)}
                  />
                </td>
                <td className="p-4 text-lg font-bold">
                  <Link href={`/gestao/configuracoes/pulseiras/${p.id}`} className="hover:text-rosa">
                    {p.numero}
                  </Link>
                </td>
                <td className="p-4">
                  {p.modelo}
                  {p.dona_nome && <span className="block text-xs text-suave">sensor de {p.dona_nome}</span>}
                </td>
                <td className="p-4 font-mono text-xs">
                  {p.ble_id && <div>BLE {p.ble_id}</div>}
                  {p.ant_id != null && <div>ANT+ {p.ant_id}</div>}
                  {!p.ble_id && p.ant_id == null && <span className="font-sans text-yellow-300">sem ID</span>}
                </td>
                <td className={`p-4 ${p.bateria != null && p.bateria <= 15 ? 'font-bold text-red-400' : ''}`}>
                  {p.bateria != null ? `${p.bateria}%` : '—'}
                </td>
                <td className="p-4 text-suave">{p.ultimo_sinal ? QUANDO.format(new Date(p.ultimo_sinal)) : '—'}</td>
                <td className="p-4">
                  {p.ultima_aluna ?? '—'}
                  {p.ultimo_batimento ? (
                    <span className="block text-xs text-suave">último batimento {QUANDO.format(new Date(p.ultimo_batimento))}</span>
                  ) : (
                    p.ultima_aula && (
                      <span className="block text-xs text-suave">
                        {new Date(`${p.ultima_aula}T12:00:00Z`).toLocaleDateString('pt-BR', { timeZone: 'UTC' })}
                      </span>
                    )
                  )}
                </td>
                <td className="p-4">{p.status === 'ativa' ? <Selo cor="ok">ativa</Selo> : <Selo cor="alerta">manutenção</Selo>}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </form>
  );
}
