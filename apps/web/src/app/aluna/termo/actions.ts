'use server';
import { revalidatePath } from 'next/cache';
import { cookies } from 'next/headers';
import { redirect } from 'next/navigation';
import { mensagemErroBanco, type EstadoForm } from '@/lib/gestao';
import { supabaseServidor } from '@/lib/supabase/server';
import { COOKIE_DEPOIS } from '@/lib/termo';

export async function aceitarTermo(versao: number, _: EstadoForm, form: FormData): Promise<EstadoForm> {
  if (form.get('aceito') !== 'on') return { erro: 'Marque a caixa para autorizar.' };
  const sb = await supabaseServidor();
  const { error } = await sb.rpc('aceitar_termo', { p_versao: versao });
  if (error) return { erro: mensagemErroBanco(error) };
  revalidatePath('/aluna', 'layout');
  redirect('/aluna');
}

export async function adiarTermo(versao: number) {
  (await cookies()).set(COOKIE_DEPOIS, String(versao), { path: '/aluna', maxAge: 60 * 60 * 24 * 7, sameSite: 'lax', httpOnly: true });
  redirect('/aluna');
}

export async function revogarTermo(_: EstadoForm): Promise<EstadoForm> {
  const sb = await supabaseServidor();
  const { error } = await sb.rpc('revogar_termo');
  if (error) return { erro: mensagemErroBanco(error) };
  revalidatePath('/aluna', 'layout');
  return { ok: 'Autorização retirada.' };
}

export async function pedirExclusao(_: EstadoForm): Promise<EstadoForm> {
  const sb = await supabaseServidor();
  const { error } = await sb.rpc('pedir_exclusao_dados');
  if (error) return { erro: mensagemErroBanco(error) };
  revalidatePath('/aluna', 'layout');
  return { ok: 'Pedido enviado.' };
}
