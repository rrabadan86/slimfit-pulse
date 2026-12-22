import 'server-only';
import type { SupabaseClient } from '@supabase/supabase-js';

/** Resposta de `entrar_com_google` (D52). `recepcao`: há algo que só a equipe resolve. */
export type SituacaoGoogle = 'ok' | 'sem_cadastro' | 'pendente' | 'recusado' | 'recepcao';

/** Liga o login ao cadastro de mesmo e-mail, se for o caso, e diz em que pé está quem entrou. */
export async function situacaoGoogle(sb: SupabaseClient): Promise<SituacaoGoogle> {
  const { data, error } = await sb.rpc('entrar_com_google');
  if (error || !data) throw new Error(`Não consegui conferir o acesso: ${error?.message ?? 'sem resposta'}`);
  return data as SituacaoGoogle;
}
