import type { JWK } from '@supabase/supabase-js';
import { guardarJwks } from './memoria';

/** Conexões prontas para as consultas em paralelo de uma tela. */
const CONEXOES = 3;
const INTERVALO_MS = 60_000;
/** Bem acima do intervalo e abaixo do tempo em que a Cloudflare derruba conexão parada. */
const OCIOSA_MS = 150_000;

/**
 * Mantém conexões abertas com o Supabase (D49). O `fetch` do Node fecha a conexão depois de 4 s parada, e
 * abrir outra custa mais viagens. A visita periódica também renova as chaves do login.
 */
export function manterConexao() {
  const url = process.env.NEXT_PUBLIC_SUPABASE_URL;
  const apikey = process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY;
  if (!url || !apikey) return;

  void globalThis.fetch; // o Node só cria o despachante depois do primeiro acesso ao fetch
  aumentarOcioso();

  const buscar = async (caminho: string) => {
    const r = await fetch(`${url}/auth/v1/${caminho}`, { headers: { apikey }, cache: 'no-store', signal: AbortSignal.timeout(10_000) });
    if (!r.ok) throw new Error(String(r.status));
    return (await r.json()) as { keys?: JWK[] };
  };
  const visitar = async () => {
    // As chaves saem do cache da Cloudflare; `health` vai até o Supabase e aquece também esse trecho.
    await Promise.allSettled(Array.from({ length: CONEXOES }, () => buscar('health')));
    const chaves = await buscar('.well-known/jwks.json').catch(() => null);
    // Sem resposta, volta ao comportamento padrão do cliente em vez de confiar em chave velha.
    guardarJwks(chaves?.keys?.length ? { keys: chaves.keys } : undefined);
  };
  void visitar();
  setInterval(visitar, INTERVALO_MS).unref();
}

/** O `fetch` embutido do Node não tem ajuste público; troca o despachante por outro da mesma classe. */
function aumentarOcioso() {
  const g = globalThis as unknown as Record<symbol, { constructor?: unknown } | undefined>;
  const chave = Symbol.for('undici.globalDispatcher.1');
  const Classe = g[chave]?.constructor as (new (o: object) => object) | undefined;
  if (Classe?.name !== 'Agent') {
    console.warn('[conexao] fetch do Node sem despachante conhecido: as conexões fecham após 4 s paradas');
    return;
  }
  g[chave] = new Classe({ keepAliveTimeout: OCIOSA_MS, keepAliveMaxTimeout: OCIOSA_MS });
}
