'use server';
import { redirect } from 'next/navigation';
import type { EstadoForm } from '@/lib/gestao';
import { resumoCodigo, type Conferencia } from '@/lib/linkAcesso';
import { supabaseAdmin, temChaveServico } from '@/lib/supabase/admin';
import { esquecerUsuarios } from '@/lib/supabase/memoria';
import { supabaseServidor } from '@/lib/supabase/server';

const TENTE = { erro: 'Não consegui abrir o seu acesso agora. Tente de novo em instantes.' };

/**
 * Confere nascimento e fim do celular (D61) e só então cria o login, abre a sessão e leva para "Criar sua senha".
 * O token do Supabase nasce e é gasto aqui: nunca vai no link, então não há como pular a conferência.
 */
export async function confirmarAcesso(codigo: string, _: EstadoForm, form: FormData): Promise<EstadoForm> {
  const nascimento = String(form.get('nascimento') ?? '');
  const final = String(form.get('final') ?? '').trim();
  if (!/^\d{4}-\d{2}-\d{2}$/.test(nascimento) || Number.isNaN(Date.parse(nascimento))) return { erro: 'Informe a data de nascimento.' };
  if (!/^\d{4}$/.test(final)) return { erro: 'Informe os 4 últimos números do celular.' };
  if (!temChaveServico()) return TENTE;

  const admin = supabaseAdmin();
  const { data, error } = await admin.rpc('servico_conferir_link', { p_hash: resumoCodigo(codigo), p_nascimento: nascimento, p_final: final });
  if (error) {
    console.error('[link] conferência falhou:', error.message);
    return TENTE;
  }
  const c = data as Conferencia;
  if (c.situacao === 'errado') {
    return { erro: `Os dados não conferem com o cadastro. ${c.restam === 1 ? 'Resta 1 tentativa.' : `Restam ${c.restam} tentativas.`}` };
  }
  if (c.situacao !== 'ok') redirect(`/auth/confirmar?c=${encodeURIComponent(codigo)}`); // a página explica

  // Primeiro acesso cria o login; quem já tem recebe um token de nova senha.
  let tipo: 'invite' | 'recovery' = 'invite';
  let r = await admin.auth.admin.generateLink({ type: 'invite', email: c.email });
  if (r.error) {
    tipo = 'recovery';
    r = await admin.auth.admin.generateLink({ type: 'recovery', email: c.email });
  }
  if (r.error || !r.data.user) {
    console.error('[link] token falhou:', r.error?.message);
    return TENTE;
  }
  const { error: e2 } = await admin.from('usuarios').update({ auth_user_id: r.data.user.id }).eq('id', c.usuario_id);
  if (e2) {
    console.error('[link] ligação falhou:', e2.message);
    return { erro: 'Este e-mail já está em outro cadastro. Fale com a recepção da SlimFit.' };
  }
  esquecerUsuarios();
  const sb = await supabaseServidor();
  const { error: e3 } = await sb.auth.verifyOtp({ type: tipo, token_hash: r.data.properties.hashed_token });
  if (e3) {
    console.error('[link] sessão falhou:', e3.message);
    return TENTE;
  }
  await admin.from('links_acesso').delete().eq('usuario_id', c.usuario_id);
  // redirect() do Next usa caminho relativo: atrás do Caddy, nada de "0.0.0.0:3000".
  redirect('/definir-senha');
}
