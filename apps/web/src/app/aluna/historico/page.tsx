import { supabaseServidor } from '@/lib/supabase/server';
import { porSemana, type AulaAluna } from '@/lib/aluna';
import { CorpoHistorico } from './corpo';

export const dynamic = 'force-dynamic';

/** Histórico da aluna: gráfico das últimas 8 semanas e a lista de aulas (D34). */
export default async function Historico() {
  const sb = await supabaseServidor();
  const { data, error } = await sb.rpc('aluna_aulas', { p_aula: null, p_limite: 200 });
  if (error) throw new Error(`Não consegui carregar o histórico: ${error.message}`); // "nenhuma aula" seria mentira
  const aulas = ((data as AulaAluna[] | null) ?? []).filter((a) => a.status === 'finalizada');
  const semanas = porSemana(aulas, 8);

  return <CorpoHistorico aulas={aulas} semanas={semanas} />;
}
