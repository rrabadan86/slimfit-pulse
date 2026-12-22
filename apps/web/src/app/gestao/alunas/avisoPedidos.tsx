import Link from 'next/link';

/** Faixa para o Início e a lista de alunas quando alguém pediu acesso pelo Google (D52). */
export function AvisoPedidos({ n }: { n: number }) {
  if (n === 0) return null;
  return (
    <Link href="/gestao/alunas/pedidos" className="mb-4 flex min-h-12 items-center justify-between gap-3 rounded-xl bg-rosa/15 px-4 py-2 text-sm font-semibold text-pink-200 hover:bg-rosa/25">
      {n === 1 ? '1 pessoa pediu acesso ao app' : `${n} pessoas pediram acesso ao app`} <span className="shrink-0 font-bold">Ver →</span>
    </Link>
  );
}
