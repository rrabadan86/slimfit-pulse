/** Roda uma vez quando o servidor sobe. */
export async function register() {
  if (process.env.NEXT_RUNTIME === 'nodejs' && process.env.NODE_ENV === 'production') {
    const { manterConexao } = await import('./lib/supabase/conexao');
    manterConexao();
    const { temChaveServico, supabaseAdmin } = await import('./lib/supabase/admin');
    if (!temChaveServico()) {
      console.warn('[exclusao] sem SUPABASE_SERVICE_ROLE_KEY: a exclusão automática não roda (D55)');
      return;
    }
    const { rotinaExclusoes } = await import('./lib/exclusaoRotina');
    const rodar = () => void rotinaExclusoes(supabaseAdmin()).catch((e) => console.error('[exclusao]', e));
    setTimeout(rodar, Number(process.env.EXCLUSAO_ESPERA_MS ?? 60_000)).unref();
    setInterval(rodar, 24 * 3600_000).unref();
  }
}
