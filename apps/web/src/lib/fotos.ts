import 'server-only';
import { lembrarUrl, urlLembrada } from '@/lib/supabase/memoria';
import { supabaseAdmin, temChaveServico } from '@/lib/supabase/admin';
import { supabaseServidor } from '@/lib/supabase/server';

const VALE_S = 3600;

/**
 * URLs temporárias (1 h) das fotos do bucket privado, por caminho. Ficam guardadas por meia hora: poupa uma ida
 * ao Supabase por tela e deixa o navegador reaproveitar a imagem. O caminho só chega aqui se a RLS o mostrou.
 */
export async function urlsDasFotos(caminhos: (string | null)[], cliente = supabaseServidor): Promise<Map<string, string>> {
  const mapa = new Map<string, string>();
  const faltam: string[] = [];
  for (const c of new Set(caminhos.filter((x): x is string => Boolean(x)))) {
    const url = urlLembrada(c);
    if (url) mapa.set(c, url);
    else faltam.push(c);
  }
  if (faltam.length === 0) return mapa;
  const sb = await cliente();
  const { data } = await sb.storage.from('fotos').createSignedUrls(faltam, VALE_S);
  for (const d of data ?? []) {
    if (!d.path || !d.signedUrl) continue;
    mapa.set(d.path, d.signedUrl);
    lembrarUrl(d.path, d.signedUrl);
  }
  return mapa;
}

/** Fotos das colegas de aula (D57). A aluna não lê a foto das outras; os caminhos vêm de `aluna_aula_detalhe`, que confere a aula. */
export const urlsDasColegas = (caminhos: (string | null)[]) =>
  temChaveServico() ? urlsDasFotos(caminhos, async () => supabaseAdmin()) : Promise.resolve(new Map<string, string>());
