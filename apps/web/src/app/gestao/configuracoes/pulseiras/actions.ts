'use server';
import { revalidatePath } from 'next/cache';
import { redirect } from 'next/navigation';
import { exigirAdmin, mensagemErroBanco, type EstadoForm } from '@/lib/gestao';
import { supabaseServidor } from '@/lib/supabase/server';
import { esquemaPulseira, primeiroErro } from '@/lib/validacao';

export async function salvarPulseira(id: string | null, _: EstadoForm, form: FormData): Promise<EstadoForm> {
  const eu = await exigirAdmin();
  const r = esquemaPulseira.safeParse(Object.fromEntries(form));
  if (!r.success) return { erro: primeiroErro(r.error) };
  const sb = await supabaseServidor();
  const { error } = id
    ? await sb.from('pulseiras').update(r.data).eq('id', id)
    : await sb.from('pulseiras').insert({ ...r.data, academia_id: eu.academia_id });
  if (error) return { erro: mensagemErroBanco(error) };
  revalidatePath('/gestao/configuracoes/pulseiras');
  if (!id) redirect('/gestao/configuracoes/pulseiras');
  return { ok: r.data.status === 'manutencao' ? 'Salvo. Em manutenção, ela some do app das alunas.' : 'Salvo.' };
}
