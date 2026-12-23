'use server';
import { revalidatePath } from 'next/cache';
import { redirect } from 'next/navigation';
import { exigirAdmin, hojeNoFuso, mensagemErroBanco, type EstadoForm } from '@/lib/gestao';
import { supabaseServidor } from '@/lib/supabase/server';
import { esquemaDia, esquemaGrade, primeiroErro } from '@/lib/validacao';

/** Soma dias a uma data AAAA-MM-DD. */
function maisDias(data: string, dias: number): string {
  const d = new Date(`${data}T12:00:00Z`);
  d.setUTCDate(d.getUTCDate() + dias);
  return d.toISOString().slice(0, 10);
}

export async function salvarGrade(id: string | null, _: EstadoForm, form: FormData): Promise<EstadoForm> {
  const eu = await exigirAdmin();
  const r = esquemaGrade.safeParse({ ...Object.fromEntries(form), dias_semana: form.getAll('dias_semana') });
  if (!r.success) return { erro: primeiroErro(r.error) };
  const sb = await supabaseServidor();

  const { data: g, error } = id
    ? await sb.from('grades').update(r.data).eq('id', id).select('id').single()
    : await sb.from('grades').insert({ ...r.data, academia_id: eu.academia_id }).select('id').single();
  if (error) return { erro: mensagemErroBanco(error) };
  // Atualiza as aulas já criadas e completa o calendário até onde ele já ia (D24).
  const { error: e2 } = await sb.rpc('gestao_aplicar_horario', { p_grade: g.id });
  if (e2) return { erro: `O horário foi salvo, mas as aulas já criadas não mudaram: ${mensagemErroBanco(e2)}. Salve de novo.` };
  revalidatePath('/gestao');
  revalidatePath('/gestao/horarios');
  if (!id) redirect('/gestao/horarios');
  return { ok: r.data.ativa ? 'Salvo. Aulas futuras sem alunas foram atualizadas.' : 'Horário desativado e aulas futuras sem alunas removidas.' };
}

export async function gerarAulas(_: EstadoForm, form: FormData): Promise<EstadoForm> {
  const eu = await exigirAdmin();
  const semanas = Math.min(Math.max(Number(form.get('semanas') ?? 4), 1), 12);
  const sb = await supabaseServidor();
  const hoje = hojeNoFuso();
  const { data, error } = await sb.rpc('gerar_aulas', {
    p_academia: eu.academia_id,
    p_de: hoje,
    p_ate: maisDias(hoje, semanas * 7 - 1),
  });
  if (error) return { erro: mensagemErroBanco(error) };
  revalidatePath('/gestao/horarios');
  revalidatePath('/gestao');
  return { ok: data ? `${data} aula(s) nova(s) gerada(s).` : 'Nada novo: as aulas desse período já existiam.' };
}

function atualizarAulas(aulaId?: string) {
  revalidatePath('/gestao');
  revalidatePath('/gestao/horarios');
  if (aulaId) revalidatePath(`/gestao/horarios/aula/${aulaId}`);
}

/** Feriado ou folga: cancela o que ainda não começou naquele dia (D81). */
export async function cancelarDia(_: EstadoForm, form: FormData): Promise<EstadoForm> {
  await exigirAdmin();
  const r = esquemaDia.safeParse(form.get('dia'));
  if (!r.success) return { erro: primeiroErro(r.error) };
  if (r.data < hojeNoFuso()) return { erro: 'Esse dia já passou.' };
  const sb = await supabaseServidor();
  const { data: aulas, error: e1 } = await sb.from('aulas').select('id').eq('data', r.data).eq('status', 'agendada').gt('inicio_previsto', new Date().toISOString());
  if (e1) return { erro: mensagemErroBanco(e1) };
  if (!aulas.length) return { erro: 'Nenhuma aula marcada nesse dia. Se ele ainda não foi gerado, gere as aulas antes de cancelar.' };
  const { data: n, error } = await sb.rpc('gestao_cancelar_aulas', { p_aulas: aulas.map((a) => a.id) });
  if (error) return { erro: mensagemErroBanco(error) };
  atualizarAulas();
  return { ok: n === 1 ? '1 aula cancelada.' : `${n} aulas canceladas.` };
}

export async function cancelarAula(aulaId: string, _: EstadoForm): Promise<EstadoForm> {
  await exigirAdmin();
  const sb = await supabaseServidor();
  const { error } = await sb.rpc('gestao_cancelar_aulas', { p_aulas: [aulaId] });
  if (error) return { erro: mensagemErroBanco(error) };
  atualizarAulas(aulaId);
  return { ok: 'Cancelada.' };
}

export async function restaurarAula(aulaId: string, _: EstadoForm): Promise<EstadoForm> {
  await exigirAdmin();
  const sb = await supabaseServidor();
  const { error } = await sb.rpc('gestao_restaurar_aula', { p_aula: aulaId });
  if (error) return { erro: mensagemErroBanco(error) };
  atualizarAulas(aulaId);
  return { ok: 'A aula voltou.' };
}
