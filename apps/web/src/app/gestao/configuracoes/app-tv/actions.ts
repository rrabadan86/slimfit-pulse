'use server';
import { revalidatePath } from 'next/cache';
import { redirect } from 'next/navigation';
import { z } from 'zod';
import { exigirAdmin, mensagemErroBanco, type EstadoForm } from '@/lib/gestao';
import { supabaseServidor } from '@/lib/supabase/server';
import { esquemaTv, primeiroErro } from '@/lib/validacao';
import { caminhoApk, esquemaVersao, type DadosVersao } from '@/lib/versoes';

const PAGINA = '/gestao/configuracoes/app-tv';

/** Registra a versão depois que o navegador enviou o APK para o bucket (D29). */
export async function registrarVersao(dados: DadosVersao): Promise<{ erro?: string; ok?: string }> {
  const eu = await exigirAdmin();
  const r = esquemaVersao.safeParse(dados);
  if (!r.success) return { erro: primeiroErro(r.error) };
  if (r.data.caminho !== caminhoApk(eu.academia_id, r.data.versionCode, r.data.versao)) return { erro: 'Caminho do arquivo inválido.' };
  const sb = await supabaseServidor();
  const { error } = await sb.from('versoes_tv').insert({
    academia_id: eu.academia_id,
    version_code: r.data.versionCode,
    versao: r.data.versao,
    caminho: r.data.caminho,
    tamanho_bytes: r.data.tamanhoBytes,
    sha256: r.data.sha256,
    notas: r.data.notas || null,
  });
  if (error) {
    // Número já publicado: o arquivo pode ser o da versão no ar, que as TVs baixam.
    if (error.code !== '23505') await sb.storage.from('apps-tv').remove([r.data.caminho]);
    return { erro: error.code === '23505' ? `A versão número ${r.data.versionCode} já foi publicada.` : mensagemErroBanco(error) };
  }
  revalidatePath(PAGINA);
  return { ok: `Versão ${r.data.versao} publicada. As TVs atualizam na próxima verificação (até 1 h, nunca durante a aula).` };
}

export async function excluirVersao(id: string): Promise<void> {
  await exigirAdmin();
  if (!z.guid().safeParse(id).success) return;
  const sb = await supabaseServidor();
  const { data } = await sb.from('versoes_tv').delete().eq('id', id).select('caminho').maybeSingle();
  if (data?.caminho) await sb.storage.from('apps-tv').remove([data.caminho]);
  revalidatePath(PAGINA);
}

/** Cadastra ou altera uma TV: principal (lê as pulseiras) ou espelho (só mostra), D64. */
export async function salvarTv(id: string | null, _: EstadoForm, form: FormData): Promise<EstadoForm> {
  const eu = await exigirAdmin();
  const r = esquemaTv.safeParse(Object.fromEntries(form));
  if (!r.success) return { erro: primeiroErro(r.error) };
  const sb = await supabaseServidor();
  const { error } = id
    ? await sb.from('receptores').update(r.data).eq('id', id)
    : await sb.from('receptores').insert({ ...r.data, tipo: 'ble', academia_id: eu.academia_id });
  if (error) {
    return { erro: error.code === '23505' ? 'Esta sala já tem uma TV principal. Cadastre esta como espelho.' : mensagemErroBanco(error) };
  }
  revalidatePath(PAGINA);
  if (!id) redirect(PAGINA);
  return { ok: 'Salvo. A TV percebe a mudança em até 2 minutos, fora da aula.' };
}

/** Só espelho: sem a principal a sala fica sem quem leia as pulseiras. */
export async function excluirTv(id: string, _: EstadoForm): Promise<EstadoForm> {
  await exigirAdmin();
  const sb = await supabaseServidor();
  const { data, error } = await sb.from('receptores').delete().eq('id', id).eq('modo', 'espelho').select('id');
  if (error) return { erro: mensagemErroBanco(error) };
  if (!data?.length) return { erro: 'Só TVs espelho podem ser excluídas.' };
  revalidatePath(PAGINA);
  redirect(PAGINA);
}
