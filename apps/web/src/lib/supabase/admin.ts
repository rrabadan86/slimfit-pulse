import 'server-only';
import { createClient } from '@supabase/supabase-js';
import { SUPABASE_URL } from '../env';

/** Há chave de serviço configurada? Sem ela, não dá para criar logins. */
export const temChaveServico = () => Boolean(process.env.SUPABASE_SERVICE_ROLE_KEY);

/**
 * Cliente com a chave de serviço: ignora a RLS. Só no servidor (o import de
 * `server-only` quebra o build se alguém o usar num componente de navegador).
 * Use apenas para o que a RLS não cobre: criar logins e ligá-los ao cadastro.
 */
export function supabaseAdmin() {
  const chave = process.env.SUPABASE_SERVICE_ROLE_KEY;
  if (!chave) throw new Error('SUPABASE_SERVICE_ROLE_KEY não definida (ver .env.example).');
  return createClient(SUPABASE_URL(), chave, { auth: { persistSession: false, autoRefreshToken: false } });
}
