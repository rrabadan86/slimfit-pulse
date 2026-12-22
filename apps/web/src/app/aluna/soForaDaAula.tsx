'use client';
import Link from 'next/link';
import { usePathname } from 'next/navigation';

/** Na tela Aula a foto já aparece na saudação (D51). */
export function SoForaDaAula({ children }: { children: React.ReactNode }) {
  const caminho = usePathname();
  if (caminho === '/aluna' || caminho === '/aluna/medidas') return null;
  return (
    <Link href="/aluna/perfil" aria-label="Meu perfil" className="-m-1 rounded-full p-1">
      {children}
    </Link>
  );
}
