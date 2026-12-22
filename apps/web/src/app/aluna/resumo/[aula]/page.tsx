import { notFound } from 'next/navigation';
import { supabaseServidor, usuarioAtual } from '@/lib/supabase/server';
import { porSemana, type AulaAluna } from '@/lib/aluna';
import { urlsDasColegas } from '@/lib/fotos';
import type { DetalheAula } from '@/lib/resumo';
import { CorpoResumo } from './corpo';

export const dynamic = 'force-dynamic';

/** Resumo de uma aula da aluna (mockup Aluna-Resumo, D34). A meta semanal fica para a integração. */
export default async function Resumo({ params }: { params: Promise<{ aula: string }> }) {
  const { aula: id } = await params;
  if (!/^[0-9a-f-]{36}$/i.test(id)) notFound();
  const [sb, u] = await Promise.all([supabaseServidor(), usuarioAtual()]);
  const caminho = u?.foto_url ?? null;
  const [{ data }, { data: recentes }, { data: detalhe, error }, foto] = await Promise.all([
    sb.rpc('aluna_aulas', { p_aula: id, p_limite: 1 }),
    sb.rpc('aluna_aulas', { p_aula: null, p_limite: 20 }),
    sb.rpc('aluna_aula_detalhe', { p_aula: id }),
    // Foto do bucket privado: URL temporária (1 h). A aluna lê o próprio cadastro pela RLS.
    caminho ? sb.storage.from('fotos').createSignedUrl(caminho, 3600).then((r) => r.data?.signedUrl ?? null) : null,
  ]);
  const a = (data as AulaAluna[] | null)?.[0];
  if (!a) notFound();

  const semana = porSemana((recentes as AulaAluna[] | null) ?? [], 1)[0]!;
  // Sem o detalhe, o resumo continua funcionando.
  if (error) console.error('[resumo]', error.message);
  const d = detalhe as DetalheAula | null;
  if (d) {
    const fotos = await urlsDasColegas(d.ranking.map((l) => l.foto));
    d.ranking = d.ranking.map((l) => ({ ...l, foto: fotos.get(l.foto ?? '') ?? null }));
  }
  return <CorpoResumo a={a} detalhe={d} aulasSemana={semana.aulas} nome={u?.nome ?? ''} foto={foto} />;
}
