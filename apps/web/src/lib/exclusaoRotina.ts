import type { SupabaseClient } from '@supabase/supabase-js';
import { fotosParaApagar } from './exclusao';

type Resto = { id: number; academia_id: string; usuario_id: string | null; auth_user_id: string | null; criado_em: string };

/** Uma vez por dia: apaga quem passou do prazo e o que sobrou fora do banco (D55). `sb` usa a chave de serviço. */
export async function rotinaExclusoes(sb: SupabaseClient) {
  const { data, error } = await sb.rpc('servico_exclusoes');
  if (error) console.error('[exclusao] rotina falhou:', error.message);
  else if (Object.values(data as Record<string, number>).some((n) => n > 0)) console.log('[exclusao]', JSON.stringify(data));
  await limparRestos(sb);
}

/** Remove fotos e logins de quem já foi apagada. O que falhar continua na lista e é tentado no dia seguinte. */
export async function limparRestos(sb: SupabaseClient) {
  const { data, error } = await sb.from('exclusoes_restos').select('id, academia_id, usuario_id, auth_user_id, criado_em').order('id').limit(200);
  if (error) return console.error('[exclusao] não li os restos:', error.message);
  for (const r of data as Resto[]) {
    try {
      if (r.usuario_id) await apagarFotos(sb, r.academia_id, r.usuario_id, r.criado_em);
      if (r.auth_user_id) await apagarLogin(sb, r.auth_user_id);
      const { error: e } = await sb.from('exclusoes_restos').delete().eq('id', r.id);
      if (e) throw e;
    } catch (e) {
      console.error(`[exclusao] resto ${r.id} fica para a próxima:`, (e as Error).message);
    }
  }
}

async function apagarFotos(sb: SupabaseClient, academia: string, usuario: string, ate: string) {
  const fotos = sb.storage.from('fotos');
  const { data, error } = await fotos.list(academia, { search: usuario, limit: 1000 });
  if (error) throw error;
  const nomes = fotosParaApagar((data ?? []).map((f) => f.name), usuario, ate).map((n) => `${academia}/${n}`);
  if (nomes.length === 0) return;
  const { error: e } = await fotos.remove(nomes);
  if (e) throw e;
}

async function apagarLogin(sb: SupabaseClient, id: string) {
  // O login pode ter ganhado outro cadastro ou pedido depois da exclusão: aí não é mais resto.
  const [c, p] = await Promise.all([
    sb.from('usuarios').select('id').eq('auth_user_id', id).limit(1),
    sb.from('pedidos_acesso').select('id').eq('auth_user_id', id).limit(1),
  ]);
  if (c.error ?? p.error) throw c.error ?? p.error;
  if (c.data!.length + p.data!.length > 0) return;
  const { error } = await sb.auth.admin.deleteUser(id);
  if (error && error.status !== 404) throw error;
}
