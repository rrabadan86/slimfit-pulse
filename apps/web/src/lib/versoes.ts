import { z } from 'zod';

/**
 * Lê versão e número do nome do APK que a TV gera: slimfit-pulse-tv-0.4.0-v8.apk.
 * Aceita o que vier depois do número, como o " (1)" que o navegador põe em arquivo baixado
 * duas vezes. Devolve null quando o nome não segue o padrão (aí o admin digita).
 */
export function lerNomeApk(nome: string): { versao: string; versionCode: number } | null {
  const m = /(\d+\.\d+\.\d+)-v(\d+)(?!\d)[^/\\]*\.apk$/i.exec(nome.trim());
  if (!m) return null;
  return { versao: m[1]!, versionCode: Number(m[2]) };
}

export function formatarTamanho(bytes: number): string {
  if (bytes >= 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1).replace('.', ',')} MB`;
  return `${Math.max(1, Math.round(bytes / 1024))} KB`;
}

/** Caminho no bucket apps-tv: <academia>/<numero>-<versao>.apk. */
export function caminhoApk(academiaId: string, versionCode: number, versao: string): string {
  return `${academiaId}/${versionCode}-${versao}.apk`;
}

export const esquemaVersao = z.object({
  versao: z.string().regex(/^\d+\.\d+\.\d+$/, 'Versão no formato 1.2.3'),
  versionCode: z.number().int().positive('Número da versão inválido'),
  caminho: z.string().min(1),
  tamanhoBytes: z.number().int().positive(),
  sha256: z.string().regex(/^[0-9a-f]{64}$/, 'Resumo do arquivo inválido'),
  notas: z.string().trim().max(500, 'Notas com no máximo 500 caracteres').optional(),
});
export type DadosVersao = z.infer<typeof esquemaVersao>;

/** O que o envio precisa do Supabase; separado para testar sem rede. */
export type LojaApk = {
  enviar(): Promise<{ message: string } | null>;
  /** true = a versão já está publicada; null = não deu para conferir. */
  registrada(): Promise<boolean | null>;
  apagar(): Promise<{ message: string } | null>;
};

/**
 * Envia o APK. Se o arquivo já está lá mas a versão não foi publicada, é sobra de uma tentativa interrompida: troca pelo novo.
 * Arquivo de versão publicada nunca é mexido, porque as TVs podem estar baixando.
 */
export async function enviarApk(loja: LojaApk): Promise<string | null> {
  const erro = await loja.enviar();
  if (!erro) return null;
  if (!/already exists|duplicate/i.test(erro.message)) return `Falha ao enviar: ${erro.message}`;
  const registrada = await loja.registrada();
  if (registrada === null) return 'Não foi possível conferir se esta versão já foi publicada. Tente de novo.';
  if (registrada) return 'Esta versão já está publicada. Recarregue a página para ver.';
  const aoApagar = await loja.apagar();
  if (aoApagar) return `Falha ao enviar: ${aoApagar.message}`;
  const denovo = await loja.enviar();
  return denovo && `Falha ao enviar: ${denovo.message}`;
}
