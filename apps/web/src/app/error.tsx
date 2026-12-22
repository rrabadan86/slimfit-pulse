'use client';
import { useEffect } from 'react';

/** Página aberta desde antes de uma atualização do site: o código antigo some do servidor. */
function eDeVersaoAntiga(e: Error) {
  return /Server Action|ChunkLoadError|Loading chunk|Failed to fetch dynamically imported module/i.test(`${e.name} ${e.message}`);
}

export default function Erro({ error, reset }: { error: Error & { digest?: string }; reset: () => void }) {
  useEffect(() => {
    // Recarrega uma vez sozinho (sem entrar em laço) quando o site foi atualizado com a página aberta.
    const ultima = Number(sessionStorage.getItem('slimfit-recarregou') ?? 0);
    if (eDeVersaoAntiga(error) && Date.now() - ultima > 60_000) {
      sessionStorage.setItem('slimfit-recarregou', String(Date.now()));
      window.location.reload();
    }
  }, [error]);
  return (
    <div className="mx-auto flex min-h-dvh max-w-md flex-col items-center justify-center gap-4 p-6 text-center">
      <p className="text-2xl font-extrabold text-rosa">slimfit</p>
      <p className="text-lg font-semibold">Algo deu errado nesta tela.</p>
      <p className="text-sm text-suave">Se o site acabou de ser atualizado, recarregar resolve.</p>
      <div className="flex gap-2">
        <button
          type="button"
          onClick={() => {
            sessionStorage.removeItem('slimfit-recarregou');
            window.location.reload();
          }}
          className="h-11 rounded-xl bg-rosa px-5 text-sm font-bold text-fundo"
        >
          Recarregar
        </button>
        <button type="button" onClick={reset} className="h-11 rounded-xl border border-borda px-5 text-sm font-bold">
          Tentar de novo
        </button>
      </div>
    </div>
  );
}
