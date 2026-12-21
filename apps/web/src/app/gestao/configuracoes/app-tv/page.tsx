import { Cartao, Selo, Titulo, Vazio } from '@/components/ui';
import { exigirAdmin } from '@/lib/gestao';
import { supabaseServidor } from '@/lib/supabase/server';
import { formatarTamanho } from '@/lib/versoes';
import { excluirVersao } from './actions';
import { EnviarVersao } from './enviar';

type Versao = { id: string; version_code: number; versao: string; tamanho_bytes: number; notas: string | null; publicada_em: string };

const data = new Intl.DateTimeFormat('pt-BR', { timeZone: 'America/Sao_Paulo', dateStyle: 'short', timeStyle: 'short' });

export default async function AppTv() {
  const eu = await exigirAdmin();
  const sb = await supabaseServidor();
  const [{ data: versoes }, { data: receptores }] = await Promise.all([
    sb.from('versoes_tv').select('id, version_code, versao, tamanho_bytes, notas, publicada_em').order('version_code', { ascending: false }),
    sb.from('receptores').select('nome, versao_app, ultima_sync').order('nome'),
  ]);
  const lista = (versoes ?? []) as Versao[];
  const ultima = lista[0];
  return (
    <>
      <Titulo>App da TV</Titulo>
      <div className="flex flex-col gap-6">
        <Cartao>
          <h2 className="mb-1 text-lg font-bold">Publicar nova versão</h2>
          <p className="mb-5 text-sm text-suave">
            A TV confere a cada hora (e ao ligar) se há versão nova, baixa sozinha e mostra <strong>Atualizar</strong>; nunca durante uma
            aula. No aparelho, o Android pede um toque em <strong>Instalar</strong>.
          </p>
          <EnviarVersao academiaId={eu.academia_id} ultimoCodigo={ultima?.version_code ?? 0} />
        </Cartao>

        {(receptores ?? []).length > 0 && (
          <Cartao>
            <h2 className="mb-3 text-lg font-bold">TVs</h2>
            <ul className="divide-y divide-borda text-sm">
              {(receptores ?? []).map((r) => (
                <li key={r.nome} className="flex flex-wrap items-center justify-between gap-2 py-2">
                  <span className="font-semibold">{r.nome}</span>
                  <span className="text-suave">
                    {r.versao_app ?? 'versão desconhecida'}
                    {r.ultima_sync ? ` · último sinal ${data.format(new Date(r.ultima_sync))}` : ''}
                  </span>
                </li>
              ))}
            </ul>
          </Cartao>
        )}

        <section>
          <h2 className="mb-3 text-lg font-bold">Versões publicadas</h2>
          {lista.length === 0 ? (
            <Vazio>Nenhuma versão publicada ainda.</Vazio>
          ) : (
            <div className="overflow-x-auto rounded-2xl border border-borda bg-superficie">
              <table className="w-full text-sm">
                <thead className="text-left text-suave">
                  <tr>
                    <th className="p-4">Versão</th>
                    <th className="p-4">Publicada</th>
                    <th className="p-4">Tamanho</th>
                    <th className="p-4">O que mudou</th>
                    <th className="p-4" />
                  </tr>
                </thead>
                <tbody className="divide-y divide-borda">
                  {lista.map((v, i) => (
                    <tr key={v.id}>
                      <td className="p-4 font-semibold">
                        {v.versao} <span className="text-suave">(nº {v.version_code})</span> {i === 0 && <Selo cor="ok">atual</Selo>}
                      </td>
                      <td className="p-4">{data.format(new Date(v.publicada_em))}</td>
                      <td className="p-4">{formatarTamanho(v.tamanho_bytes)}</td>
                      <td className="p-4 text-suave">{v.notas ?? '—'}</td>
                      <td className="p-4 text-right">
                        <form action={excluirVersao.bind(null, v.id)}>
                          <button type="submit" className="text-sm text-red-400 hover:underline">Excluir</button>
                        </form>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
          <p className="mt-3 text-sm text-suave">Excluir a versão atual faz as TVs pararem de oferecê-la; quem já atualizou continua nela.</p>
        </section>
      </div>
    </>
  );
}
