import { notFound } from 'next/navigation';
import { supabaseServidor, usuarioAtual } from '@/lib/supabase/server';
import { porSemana, type AulaAluna } from '@/lib/aluna';
import { CorpoResumo } from './corpo';

export const dynamic = 'force-dynamic';

/** Resumo de uma aula da aluna (mockup Aluna-Resumo, D34). A meta semanal fica para a integração. */
export default async function Resumo({ params }: { params: Promise<{ aula: string }> }) {
  const { aula: id } = await params;
  if (!/^[0-9a-f-]{36}$/i.test(id)) notFound();
  const sb = await supabaseServidor();
  const [{ data }, { data: recentes }, u] = await Promise.all([
    sb.rpc('aluna_aulas', { p_aula: id, p_limite: 1 }),
    sb.rpc('aluna_aulas', { p_aula: null, p_limite: 20 }),
    usuarioAtual(),
  ]);
  const a = (data as AulaAluna[] | null)?.[0];
  if (!a) notFound();

  const semana = porSemana((recentes as AulaAluna[] | null) ?? [], 1)[0]!;
  // Foto do bucket privado: URL temporária (1 h). A aluna lê o próprio cadastro pela RLS.
  const caminho = u?.foto_url ?? null;
  const foto = caminho ? ((await sb.storage.from('fotos').createSignedUrl(caminho, 3600)).data?.signedUrl ?? null) : null;
  return <CorpoResumo a={a} aulasSemana={semana.aulas} nome={u?.nome ?? ''} foto={foto} />;
}
