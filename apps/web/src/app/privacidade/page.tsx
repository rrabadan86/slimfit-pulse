import type { Metadata } from 'next';
import Link from 'next/link';
import { TextoTermo } from '@/components/termo';
import { ATUALIZADA_EM, textoPrivacidade } from '@/lib/privacidade';

export const metadata: Metadata = { title: 'Política de privacidade · SlimFit Pulse' };

/** Pública, sem login: o Google exige este endereço para publicar o "Entrar com Google" (D53). */
export default function Privacidade() {
  return (
    <main className="mx-auto max-w-2xl px-5 pb-[calc(2.5rem+env(safe-area-inset-bottom))] pt-[calc(1.5rem+env(safe-area-inset-top))]">
      <Link href="/" className="inline-flex min-h-11 items-center text-2xl font-extrabold tracking-tight text-rosa">slimfit</Link>
      <h1 className="mt-3 text-3xl font-bold">Política de privacidade</h1>
      <p className="mb-6 mt-1 text-sm text-suave">SlimFit Pulse · atualizada em {ATUALIZADA_EM}</p>
      <TextoTermo texto={textoPrivacidade()} />
    </main>
  );
}
