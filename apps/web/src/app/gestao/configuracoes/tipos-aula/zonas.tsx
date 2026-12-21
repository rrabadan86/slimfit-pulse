import { ZONAS, type Zona } from '@slimfit/shared';

/** Zona pelo número (1–5). */
export const ZONA_POR_ID: Record<number, Zona> = Object.fromEntries(ZONAS.map((z) => [z.id, z]));

/** Selo "Z4 · INTENSA" na cor da zona. */
export function SeloZona({ id }: { id: number }) {
  const z = ZONA_POR_ID[id];
  if (!z) return null;
  return (
    <span className="whitespace-nowrap rounded-full px-3 py-1 text-xs font-bold text-fundo" style={{ background: z.cor }}>
      Z{z.id} · {z.rotulo}
    </span>
  );
}
