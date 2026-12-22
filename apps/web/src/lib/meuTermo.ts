import 'server-only';
import { cache } from 'react';
import { supabaseServidor } from './supabase/server';
import type { MeuTermo } from './termo';

/** Situação do termo da aluna logada (uma consulta por requisição). */
export const meuTermo = cache(async (): Promise<MeuTermo | null> => {
  const sb = await supabaseServidor();
  const { data } = await sb.rpc('meu_termo');
  return (data as MeuTermo | null) ?? null;
});
