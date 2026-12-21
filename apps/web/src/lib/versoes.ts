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
