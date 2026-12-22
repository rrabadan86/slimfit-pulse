'use client';
import { usePathname, useSearchParams } from 'next/navigation';
import { useEffect, useState } from 'react';

/**
 * Barra fina no topo enquanto a próxima página carrega, para o toque ter resposta na hora.
 * Substitui o `loading.tsx`: com ele, depois de salvar, a tela às vezes não se atualizava e o
 * botão ficava preso em "Salvando…" (D46).
 */
export function BarraNavegacao() {
  const destino = `${usePathname()}?${useSearchParams()}`;
  const [indo, setIndo] = useState(false);

  useEffect(() => setIndo(false), [destino]);

  useEffect(() => {
    const aoClicar = (e: MouseEvent) => {
      const a = (e.target as Element | null)?.closest?.('a');
      if (!a || a.target || a.download || e.button !== 0 || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return;
      if (a.origin === location.origin && a.pathname + a.search !== location.pathname + location.search) setIndo(true);
    };
    document.addEventListener('click', aoClicar);
    return () => document.removeEventListener('click', aoClicar);
  }, []);

  // Se a navegação falhar (sem internet), a barra não fica para sempre.
  useEffect(() => {
    if (!indo) return;
    const id = setTimeout(() => setIndo(false), 10_000);
    return () => clearTimeout(id);
  }, [indo]);

  if (!indo) return null;
  return (
    <div role="status" aria-label="Carregando" className="fixed inset-x-0 top-0 z-50 h-1 bg-rosa/20 pt-[env(safe-area-inset-top)] print:hidden">
      <div className="h-1 w-1/3 animate-[ir_1s_ease-in-out_infinite] bg-rosa" />
    </div>
  );
}
