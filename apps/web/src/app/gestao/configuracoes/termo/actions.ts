'use server';
import { revalidatePath } from 'next/cache';
import { exigirAdmin, mensagemErroBanco, type EstadoForm } from '@/lib/gestao';
import { supabaseServidor } from '@/lib/supabase/server';
import { temLacuna } from '@/lib/termo';

export async function publicarTermo(_: EstadoForm, form: FormData): Promise<EstadoForm> {
  await exigirAdmin();
  const resumo = String(form.get('resumo') ?? '').trim();
  const texto = String(form.get('texto') ?? '').trim();
  if (!resumo || !texto) return { erro: 'Preencha o resumo e o texto completo.' };
  if (temLacuna(resumo) || temLacuna(texto)) return { erro: 'Ainda há trechos [PREENCHER] no texto.' };
  if (form.get('revisado') !== 'on') return { erro: 'Confirme que o texto foi revisado.' };
  const sb = await supabaseServidor();
  const { data, error } = await sb.rpc('admin_publicar_termo', { p_resumo: resumo, p_texto: texto });
  if (error) return { erro: mensagemErroBanco(error) };
  revalidatePath('/gestao', 'layout');
  return { ok: `Versão ${data} publicada.` };
}

export async function exigirTermo(exigir: boolean, _: EstadoForm): Promise<EstadoForm> {
  await exigirAdmin();
  const sb = await supabaseServidor();
  const { error } = await sb.rpc('admin_exigir_termo', { p_exigir: exigir });
  if (error) return { erro: mensagemErroBanco(error) };
  revalidatePath('/gestao/configuracoes/termo');
  return { ok: exigir ? 'Bloqueio ligado.' : 'Bloqueio desligado.' };
}
