'use client';
import Link from 'next/link';
import { usePathname } from 'next/navigation';

export function MenuGestao({ secoes }: { secoes: { href: string; rotulo: string; exato?: boolean }[] }) {
  const caminho = usePathname();
  return (
    <div className="flex flex-wrap gap-1 md:flex-col">
      {secoes.map((s) => {
        const ativo = s.exato ? caminho === s.href : caminho === s.href || caminho.startsWith(s.href + '/');
        return (
          <Link
            key={s.href}
            href={s.href}
            aria-current={ativo ? 'page' : undefined}
            className={`rounded-lg px-3 py-2 text-sm font-semibold ${ativo ? 'bg-rosa/15 text-rosa' : 'hover:bg-fundo'}`}
          >
            {s.rotulo}
          </Link>
        );
      })}
    </div>
  );
}
