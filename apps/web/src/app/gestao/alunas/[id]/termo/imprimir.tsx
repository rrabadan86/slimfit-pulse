'use client';

export function Imprimir() {
  return (
    <button type="button" onClick={() => window.print()} className="h-11 rounded-xl bg-rosa px-6 text-sm font-bold text-fundo">
      Imprimir
    </button>
  );
}
