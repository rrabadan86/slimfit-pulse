'use server';
import { revalidatePath } from 'next/cache';
import { z } from 'zod';
import { exigirEquipe, mensagemErroBanco, type EstadoForm } from '@/lib/gestao';
import { supabaseServidor } from '@/lib/supabase/server';
import { primeiroErro } from '@/lib/validacao';

const esquema = z.object({
  usuario_id: z.guid('Escolha a aluna.'),
  pulseira_id: z.guid('Escolha a pulseira.'),
});

function atualizar(aulaId: string) {
  revalidatePath(`/gestao/horarios/aula/${aulaId}`);
  revalidatePath('/gestao/horarios');
}

/** Coloca a aluna na aula com a pulseira escolhida, ou troca a pulseira dela (D26). */
export async function vincularAluna(aulaId: string, _: EstadoForm, form: FormData): Promise<EstadoForm> {
  await exigirEquipe();
  const r = esquema.safeParse(Object.fromEntries(form));
  if (!r.success) return { erro: primeiroErro(r.error) };
  const sb = await supabaseServidor();
  const { error } = await sb.rpc('equipe_vincular', { p_aula: aulaId, p_usuario: r.data.usuario_id, p_pulseira: r.data.pulseira_id });
  if (error) return { erro: mensagemErroBanco(error) };
  atualizar(aulaId);
  return { ok: 'Pronto.' };
}

export async function removerAluna(aulaId: string, usuarioId: string, _: EstadoForm): Promise<EstadoForm> {
  await exigirEquipe();
  const sb = await supabaseServidor();
  const { error } = await sb.rpc('equipe_desvincular', { p_aula: aulaId, p_usuario: usuarioId });
  if (error) return { erro: mensagemErroBanco(error) };
  atualizar(aulaId);
  return { ok: 'Removida.' };
}

/** Fecha a aula que ficou aberta e ninguém finalizou na TV. O fim é o previsto; se a TV mandar os totais depois, eles entram. */
export async function encerrarAula(aulaId: string, _: EstadoForm): Promise<EstadoForm> {
  await exigirEquipe();
  const sb = await supabaseServidor();
  const { data: a } = await sb.from('aulas').select('inicio_previsto, duracao_min').eq('id', aulaId).maybeSingle();
  if (!a) return { erro: 'Aula não encontrada.' };
  const fim = new Date(a.inicio_previsto).getTime() + a.duracao_min * 60_000;
  // O banco aceita horários de até 7 dias atrás.
  const recente = fim > Date.now() - 6 * 24 * 3600_000;
  const { error } = await sb.rpc('tv_finalizar_aula', { p_aula: aulaId, p_finalizada_em: recente ? new Date(fim).toISOString() : null });
  if (error) return { erro: mensagemErroBanco(error) };
  atualizar(aulaId);
  revalidatePath('/gestao');
  return { ok: 'Encerrada.' };
}
