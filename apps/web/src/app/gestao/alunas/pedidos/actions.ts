'use server';
import { revalidatePath } from 'next/cache';
import { redirect } from 'next/navigation';
import { trazerFotoGoogle } from '@/lib/fotoGoogle';
import { exigirEquipe, mensagemErroBanco, type EstadoForm } from '@/lib/gestao';
import { supabaseAdmin, temChaveServico } from '@/lib/supabase/admin';
import { esquecerUsuarios } from '@/lib/supabase/memoria';
import { supabaseServidor } from '@/lib/supabase/server';

/** Cria a aluna a partir do pedido ou, com `usuario` escolhido, liga ao cadastro que já existe (D52). */
export async function aprovarPedido(pedido: string, _: EstadoForm, form: FormData): Promise<EstadoForm> {
  esquecerUsuarios(); // confere o perfil no banco, não na memória
  await exigirEquipe();
  const sb = await supabaseServidor();
  const { data, error } = await sb.rpc('equipe_aprovar_pedido', { p_pedido: pedido, p_usuario: String(form.get('usuario') ?? '') || null });
  if (error) return { erro: mensagemErroBanco(error) };
  if (temChaveServico()) {
    const { data: u } = await sb.from('usuarios').select('auth_user_id').eq('id', data as string).maybeSingle();
    if (u?.auth_user_id) await trazerFotoGoogle(supabaseAdmin(), u.auth_user_id);
  }
  esquecerUsuarios();
  revalidatePath('/gestao', 'layout');
  redirect(`/gestao/alunas/pedidos?liberada=${data}`);
}

export async function recusarPedido(pedido: string, _: EstadoForm): Promise<EstadoForm> {
  esquecerUsuarios();
  await exigirEquipe();
  const sb = await supabaseServidor();
  const { error } = await sb.rpc('equipe_recusar_pedido', { p_pedido: pedido });
  if (error) return { erro: mensagemErroBanco(error) };
  revalidatePath('/gestao', 'layout');
  redirect('/gestao/alunas/pedidos');
}
