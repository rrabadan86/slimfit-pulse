'use server';
import { revalidatePath } from 'next/cache';
import { redirect } from 'next/navigation';
import { exigirAdmin, hojeNoFuso, mensagemErroBanco, type EstadoForm } from '@/lib/gestao';
import { supabaseServidor } from '@/lib/supabase/server';
import { esquemaGrade, primeiroErro } from '@/lib/validacao';

type Sb = Awaited<ReturnType<typeof supabaseServidor>>;

/** Soma dias a uma data AAAA-MM-DD. */
function maisDias(data: string, dias: number): string {
  const d = new Date(`${data}T12:00:00Z`);
  d.setUTCDate(d.getUTCDate() + dias);
  return d.toISOString().slice(0, 10);
}

/**
 * Apaga as aulas futuras ainda agendadas e sem nenhuma aluna vinculada de uma
 * grade, para serem geradas de novo com o horário/tipo atualizado.
 */
async function limparAulasFuturas(sb: Sb, gradeId: string): Promise<number> {
  const { data: aulas } = await sb
    .from('aulas')
    .select('id')
    .eq('grade_id', gradeId)
    .eq('status', 'agendada')
    .gt('inicio_previsto', new Date().toISOString());
  const ids = (aulas ?? []).map((a) => a.id);
  if (ids.length === 0) return 0;
  const { data: ocupadas } = await sb.from('participacoes').select('aula_id').in('aula_id', ids);
  const comAluna = new Set((ocupadas ?? []).map((p) => p.aula_id));
  const apagar = ids.filter((i) => !comAluna.has(i));
  if (apagar.length) await sb.from('aulas').delete().in('id', apagar);
  return apagar.length;
}

async function horizonteAtual(sb: Sb): Promise<string | null> {
  const { data } = await sb.from('aulas').select('data').order('data', { ascending: false }).limit(1).maybeSingle();
  return data?.data ?? null;
}

export async function salvarGrade(id: string | null, _: EstadoForm, form: FormData): Promise<EstadoForm> {
  const eu = await exigirAdmin();
  const r = esquemaGrade.safeParse({ ...Object.fromEntries(form), dias_semana: form.getAll('dias_semana') });
  if (!r.success) return { erro: primeiroErro(r.error) };
  const sb = await supabaseServidor();

  if (!id) {
    const { error } = await sb.from('grades').insert({ ...r.data, academia_id: eu.academia_id });
    if (error) return { erro: mensagemErroBanco(error) };
  } else {
    const { error } = await sb.from('grades').update(r.data).eq('id', id);
    if (error) return { erro: mensagemErroBanco(error) };
    await limparAulasFuturas(sb, id);
  }
  // Mantém o calendário até onde já estava gerado.
  const ate = await horizonteAtual(sb);
  const hoje = hojeNoFuso();
  if (ate && ate >= hoje) await sb.rpc('gerar_aulas', { p_academia: eu.academia_id, p_de: hoje, p_ate: ate });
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
