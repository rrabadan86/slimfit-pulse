import Link from 'next/link';
import { BotaoLink, Titulo, Vazio } from '@/components/ui';
import { exigirAdmin } from '@/lib/gestao';
import { supabaseServidor } from '@/lib/supabase/server';
import { SeloZona } from './zonas';

export default async function TiposAula() {
  await exigirAdmin();
  const sb = await supabaseServidor();
  const { data } = await sb.from('tipos_aula').select('id, nome, zona_alvo, pontos_por_zona').order('nome');
  return (
    <>
      <Titulo acao={<BotaoLink href="/gestao/configuracoes/tipos-aula/novo" destaque>+ Novo tipo</BotaoLink>}>Tipos de aula</Titulo>
      {!data?.length ? (
        <Vazio>Nenhum tipo de aula cadastrado.</Vazio>
      ) : (
        <>
        <ul className="grid gap-3 sm:grid-cols-2 xl:hidden">
          {data.map((t) => (
            <li key={t.id}>
              <Link href={`/gestao/configuracoes/tipos-aula/${t.id}`} className="block rounded-2xl border border-borda bg-superficie p-4">
                <div className="flex items-center justify-between gap-3">
                  <span className="text-lg font-bold">{t.nome}</span>
                  <SeloZona id={t.zona_alvo} />
                </div>
                <p className="mt-3 text-xs text-suave">Pontos por minuto</p>
                <div className="mt-1 grid grid-cols-5 gap-2 text-center">
                  {(['1', '2', '3', '4', '5'] as const).map((z) => (
                    <span key={z} className="rounded-lg bg-fundo py-1.5">
                      <span className="block text-xs text-suave">Z{z}</span>
                      <strong>{(t.pontos_por_zona as Record<string, number>)[z]}</strong>
                    </span>
                  ))}
                </div>
              </Link>
            </li>
          ))}
        </ul>
        <div className="hidden overflow-x-auto rounded-2xl border border-borda bg-superficie xl:block">
          <table className="w-full text-sm">
            <thead className="text-left text-suave">
              <tr>
                <th className="p-4">Tipo</th>
                <th className="p-4">Zona-alvo</th>
                {[1, 2, 3, 4, 5].map((z) => (
                  <th key={z} className="p-4 text-center">Pontos/min Z{z}</th>
                ))}
              </tr>
            </thead>
            <tbody className="divide-y divide-borda">
              {data.map((t) => (
                <tr key={t.id} className="hover:bg-fundo">
                  <td className="p-4 font-semibold">
                    <Link href={`/gestao/configuracoes/tipos-aula/${t.id}`} className="hover:text-rosa">{t.nome}</Link>
                  </td>
                  <td className="p-4">
                    <SeloZona id={t.zona_alvo} />
                  </td>
                  {(['1', '2', '3', '4', '5'] as const).map((z) => (
                    <td key={z} className="p-4 text-center">{(t.pontos_por_zona as Record<string, number>)[z]}</td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        </>
      )}
      <p className="mt-4 text-sm text-suave">Os pontos por zona ainda são provisórios: toque num tipo para ajustar. Mudanças valem para as próximas aulas.</p>
    </>
  );
}
