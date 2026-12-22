'use server';
import { revalidatePath } from 'next/cache';
import { redirect } from 'next/navigation';
import { mensagemErroBanco, type EstadoForm } from '@/lib/gestao';
import { supabaseServidor } from '@/lib/supabase/server';
import { esquemaPedido, primeiroErro } from '@/lib/validacao';

export async function pedirAcesso(_: EstadoForm, form: FormData): Promise<EstadoForm> {
  const r = esquemaPedido.safeParse(Object.fromEntries(form));
  if (!r.success) return { erro: primeiroErro(r.error) };
  const sb = await supabaseServidor();
  const { error } = await sb.rpc('pedir_acesso', {
    p_nome: r.data.nome, p_nascimento: r.data.nascimento, p_sexo: r.data.sexo, p_altura: r.data.altura_cm, p_peso: r.data.peso_kg,
  });
  if (error) return { erro: mensagemErroBanco(error) };
  revalidatePath('/pedir-acesso');
  redirect('/pedir-acesso');
}
