/** Roda uma vez quando o servidor sobe. */
export async function register() {
  if (process.env.NEXT_RUNTIME === 'nodejs' && process.env.NODE_ENV === 'production') {
    const { manterConexao } = await import('./lib/supabase/conexao');
    manterConexao();
  }
}
