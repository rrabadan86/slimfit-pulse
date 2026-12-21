import 'server-only';
import { supabaseServidor } from '@/lib/supabase/server';

/** URLs temporárias (1 h) das fotos do bucket privado, por caminho. */
export async function urlsDasFotos(caminhos: (string | null)[]): Promise<Map<string, string>> {
  const validos = [...new Set(caminhos.filter((c): c is string => Boolean(c)))];
  const mapa = new Map<string, string>();
  if (validos.length === 0) return mapa;
  const sb = await supabaseServidor();
  const { data } = await sb.storage.from('fotos').createSignedUrls(validos, 3600);
  for (const d of data ?? []) if (d.path && d.signedUrl) mapa.set(d.path, d.signedUrl);
  return mapa;
}
