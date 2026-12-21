import { notFound } from 'next/navigation';
import { supabaseServidor } from '@/lib/supabase/server';
import { porSemana, type AulaAluna } from '@/lib/aluna';
import { CorpoResumo } from './corpo';

export const dynamic = 'force-dynamic';

/** Resumo de uma aula da aluna (mockup Aluna-Resumo, D34). A meta semanal fica para a integração. */
export default async function Resumo({ params }: { params: Promise<{ aula: string }> }) {
  const { aula: id } = await params;
  if (!/^[0-9a-f-]{36}$/i.test(id)) notFound();
  const sb = await supabaseServidor();
  const [{ data }, { data: recentes }] = await Promise.all([
    sb.rpc('aluna_aulas', { p_aula: id, p_limite: 1 }),
    sb.rpc('aluna_aulas', { p_aula: null, p_limite: 20 }),
  ]);
  const a = (data as AulaAluna[] | null)?.[0];
  if (!a) notFound();

  const semana = porSemana((recentes as AulaAluna[] | null) ?? [], 1)[0]!;
  return <CorpoResumo a={a} aulasSemana={semana.aulas} />;
}
