import Link from 'next/link';
import { BotaoLink, Cartao, Selo, Titulo, Vazio } from '@/components/ui';
import { exigirAdmin } from '@/lib/gestao';
import { supabaseServidor } from '@/lib/supabase/server';
import { tvLigada } from '@/lib/tvs';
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
    sb.from('receptores').select('id, nome, modo, versao_app, ultima_sync, salas(nome)').order('modo', { ascending: false }).order('nome'),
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

        <Cartao>
          <div className="mb-3 flex flex-wrap items-center justify-between gap-3">
            <h2 className="text-lg font-bold">TVs</h2>
            <BotaoLink href="/gestao/configuracoes/app-tv/tv/nova">+ Cadastrar TV</BotaoLink>
          </div>
          <ul className="divide-y divide-borda text-sm">
            {(receptores ?? []).map((r) => (
              <li key={r.id}>
                <Link href={`/gestao/configuracoes/app-tv/tv/${r.id}`} className="flex flex-wrap items-center justify-between gap-2 py-3 hover:text-rosa">
                  <span className="flex flex-wrap items-center gap-2">
                    <span className="font-semibold">{r.nome}</span>
                    <Selo cor={r.modo === 'principal' ? 'rosa' : 'neutro'}>{r.modo}</Selo>
                    {tvLigada(r.ultima_sync) && <Selo cor="ok">ligada agora</Selo>}
                  </span>
                  <span className="text-suave">
                    {(r.salas as unknown as { nome: string } | null)?.nome} · {r.versao_app ?? 'nunca ligou'}
                    {r.ultima_sync && !tvLigada(r.ultima_sync) ? ` · último sinal ${data.format(new Date(r.ultima_sync))}` : ''}
                  </span>
                </Link>
              </li>
            ))}
          </ul>
          <p className="mt-3 text-sm text-suave">
            A TV <strong>principal</strong> lê as pulseiras e grava a aula. A TV <strong>espelho</strong> só mostra a mesma aula em outro lugar,
            pela internet.
          </p>
        </Cartao>

        <section>
          <h2 className="mb-3 text-lg font-bold">Versões publicadas</h2>
          {lista.length === 0 ? (
            <Vazio>Nenhuma versão publicada ainda.</Vazio>
          ) : (
            <ul className="divide-y divide-borda rounded-2xl border border-borda bg-superficie text-sm">
              {lista.map((v, i) => (
                <li key={v.id} className="flex items-start justify-between gap-3 px-4 py-3">
                  <div className="min-w-0">
                    <p className="font-semibold">
                      {v.versao} <span className="font-normal text-suave">(nº {v.version_code})</span> {i === 0 && <Selo cor="ok">atual</Selo>}
                    </p>
                    <p className="text-xs text-suave">{data.format(new Date(v.publicada_em))} · {formatarTamanho(v.tamanho_bytes)}</p>
                    {v.notas && <p className="mt-1 text-zinc-300">{v.notas}</p>}
                  </div>
                  <form action={excluirVersao.bind(null, v.id)}>
                    <button type="submit" className="min-h-10 px-2 text-sm text-red-400 hover:underline">Excluir</button>
                  </form>
                </li>
              ))}
            </ul>
          )}
          <p className="mt-3 text-sm text-suave">Excluir a versão atual faz as TVs pararem de oferecê-la; quem já atualizou continua nela.</p>
        </section>
      </div>
    </>
  );
}
