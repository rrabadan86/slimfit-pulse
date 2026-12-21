import Link from 'next/link';
import { BotaoLink, Selo, Titulo, Vazio } from '@/components/ui';
import { exigirAdmin } from '@/lib/gestao';
import { supabaseServidor } from '@/lib/supabase/server';

type Pulseira = {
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
};

const QUANDO = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeStyle: 'short', timeZone: 'America/Sao_Paulo' });

export default async function Pulseiras() {
  await exigirAdmin();
  const sb = await supabaseServidor();
  const { data } = await sb.from('pulseiras_resumo').select('*').order('numero');
  const lista = (data ?? []) as Pulseira[];

  return (
    <>
      <Titulo acao={<BotaoLink href="/gestao/configuracoes/pulseiras/nova" destaque>+ Nova pulseira</BotaoLink>}>Pulseiras</Titulo>
      {lista.length === 0 ? (
        <Vazio>Nenhuma pulseira cadastrada.</Vazio>
      ) : (
        <div className="overflow-x-auto rounded-2xl border border-borda bg-superficie">
          <table className="w-full text-sm">
            <thead className="text-left text-suave">
              <tr>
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
                <tr key={p.id} className="hover:bg-fundo">
                  <td className="p-4 text-lg font-bold">
                    <Link href={`/gestao/configuracoes/pulseiras/${p.id}`} className="hover:text-rosa">{p.numero}</Link>
                  </td>
                  <td className="p-4">{p.modelo}</td>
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
                    {p.ultima_aula && (
                      <span className="block text-xs text-suave">{new Date(`${p.ultima_aula}T12:00:00Z`).toLocaleDateString('pt-BR', { timeZone: 'UTC' })}</span>
                    )}
                  </td>
                  <td className="p-4">{p.status === 'ativa' ? <Selo cor="ok">ativa</Selo> : <Selo cor="alerta">manutenção</Selo>}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <p className="mt-4 text-sm text-suave">
        Bateria e último sinal serão atualizados pela TV da sala (próxima etapa). Por enquanto, cadastre o ID Bluetooth
        copiando da tela <strong>Teste de sinal</strong> do app da TV.
      </p>
    </>
  );
}
