'use server';
import { revalidatePath } from 'next/cache';
import { redirect } from 'next/navigation';
import { z } from 'zod';
import { exigirAdmin, mensagemErroBanco, type EstadoForm } from '@/lib/gestao';
import { textoResultado } from '@/lib/pulseiras';
import { supabaseServidor } from '@/lib/supabase/server';
import { esquemaPulseira, primeiroErro } from '@/lib/validacao';

const LISTA = '/gestao/configuracoes/pulseiras';

export async function salvarPulseira(id: string | null, _: EstadoForm, form: FormData): Promise<EstadoForm> {
  const eu = await exigirAdmin();
  const r = esquemaPulseira.safeParse(Object.fromEntries(form));
  if (!r.success) return { erro: primeiroErro(r.error) };
  const sb = await supabaseServidor();
  const { error } = id
    ? await sb.from('pulseiras').update(r.data).eq('id', id)
    : await sb.from('pulseiras').insert({ ...r.data, academia_id: eu.academia_id });
  if (error) return { erro: mensagemErroBanco(error) };
  revalidatePath(LISTA);
  if (!id) redirect(LISTA);
  return { ok: r.data.status === 'manutencao' ? 'Salvo. Em manutenção, ela some do app das alunas.' : 'Salvo.' };
}

/** Tira o sensor do número (D62): a pulseira volta a "sem ID" e o sensor pode ir para outra. */
export async function desvincularSensor(id: string, _: EstadoForm): Promise<EstadoForm> {
  await exigirAdmin();
  const sb = await supabaseServidor();
  const { count, error: e1 } = await sb
    .from('participacoes')
    .select('id', { count: 'exact', head: true })
    .eq('pulseira_id', id)
    .eq('aula_status', 'em_andamento');
  if (e1) return { erro: mensagemErroBanco(e1) };
  if (count) return { erro: 'Ela está numa aula em andamento. Troque a pulseira da aluna ou espere a aula terminar.' };
  const { error } = await sb.from('pulseiras').update({ ble_id: null }).eq('id', id);
  if (error) return { erro: mensagemErroBanco(error) };
  revalidatePath(LISTA);
  revalidatePath(`${LISTA}/${id}`);
  return { ok: 'Desvinculada.' };
}

const ids = z.array(z.guid()).min(1, 'Selecione ao menos uma pulseira.').max(500);

/** Apaga as sem histórico e arquiva as com histórico (D25). */
async function excluir(lista: string[]): Promise<{ erro: string } | { texto: string }> {
  await exigirAdmin();
  const r = ids.safeParse(lista);
  if (!r.success) return { erro: primeiroErro(r.error) };
  const sb = await supabaseServidor();
  const { data, error } = await sb.rpc('excluir_pulseiras', { p_ids: r.data }).single<{ apagadas: number; arquivadas: number }>();
  if (error) return { erro: mensagemErroBanco(error) };
  revalidatePath(LISTA);
  revalidatePath('/gestao');
  return { texto: textoResultado(data.apagadas, data.arquivadas) };
}

export async function excluirPulseiras(_: EstadoForm, form: FormData): Promise<EstadoForm> {
  const r = await excluir(form.getAll('ids').map(String));
  return 'erro' in r ? { erro: r.erro } : { ok: r.texto };
}

export async function excluirPulseira(id: string, _: EstadoForm): Promise<EstadoForm> {
  const r = await excluir([id]);
  if ('erro' in r) return { erro: r.erro };
  redirect(`${LISTA}?aviso=${encodeURIComponent(r.texto)}`);
}

export async function restaurarPulseira(id: string, _: EstadoForm): Promise<EstadoForm> {
  await exigirAdmin();
  const sb = await supabaseServidor();
  const { error } = await sb.rpc('restaurar_pulseira', { p_id: id });
  if (error) {
    const m = mensagemErroBanco(error);
    return { erro: error.code === '23505' ? `${m} Mude o número (ou o ID) da outra antes de restaurar.` : m };
  }
  const { data } = await sb.from('pulseiras').select('numero').eq('id', id).maybeSingle();
  revalidatePath(LISTA);
  revalidatePath('/gestao');
  redirect(`${LISTA}?aviso=${encodeURIComponent(`Pulseira ${data?.numero ?? ''} restaurada: ela volta para a TV e o app das alunas.`)}`);
}
