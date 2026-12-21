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
