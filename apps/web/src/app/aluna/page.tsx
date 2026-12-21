import { supabaseServidor } from '@/lib/supabase/server';
import { carregarVez, type DadosVez } from '@/lib/alunaDados';
import { Vinculacao } from './vinculacao';

export const dynamic = 'force-dynamic';

/** Início do app da aluna: aula da vez, vinculação da pulseira e o resumo de hoje (D34). */
export default async function Aluna() {
  const sb = await supabaseServidor();
  const { data: salas } = await sb.from('salas').select('id').order('criado_em').limit(1);
  const sala = salas?.[0]?.id as string | undefined;
  if (!sala) {
    return <p className="rounded-3xl bg-superficie p-6 text-suave">A academia ainda não tem sala cadastrada.</p>;
  }
  const inicial: DadosVez = await carregarVez(sb, sala);
  return <Vinculacao salaId={sala} inicial={inicial} />;
}
