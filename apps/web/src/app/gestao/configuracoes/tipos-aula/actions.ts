'use server';
import { revalidatePath } from 'next/cache';
import { redirect } from 'next/navigation';
import { exigirAdmin, mensagemErroBanco, type EstadoForm } from '@/lib/gestao';
import { supabaseServidor } from '@/lib/supabase/server';
import { esquemaTipoAula, pontosParaBanco, primeiroErro } from '@/lib/validacao';

export async function salvarTipoAula(id: string | null, _: EstadoForm, form: FormData): Promise<EstadoForm> {
  const eu = await exigirAdmin();
  const r = esquemaTipoAula.safeParse(Object.fromEntries(form));
  if (!r.success) return { erro: primeiroErro(r.error) };
  const linha = { nome: r.data.nome, zona_alvo: r.data.zona_alvo, pontos_por_zona: pontosParaBanco(r.data) };
  const sb = await supabaseServidor();
  const { error } = id
    ? await sb.from('tipos_aula').update(linha).eq('id', id)
    : await sb.from('tipos_aula').insert({ ...linha, academia_id: eu.academia_id });
  if (error) return { erro: mensagemErroBanco(error) };
  revalidatePath('/gestao/configuracoes/tipos-aula');
  if (!id) redirect('/gestao/configuracoes/tipos-aula');
  return { ok: 'Salvo. Vale para as próximas aulas.' };
}
