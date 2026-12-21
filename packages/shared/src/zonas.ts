import type { ZonaId } from './tipos';

export interface Zona {
  id: ZonaId;
  nome: string;
  /** Rótulo em caixa alta usado na TV ("INTENSA"). */
  rotulo: string;
  /** Limite inferior, inclusivo, em % da FC máxima. */
  minPct: number;
  /** Limite superior, exclusivo, em % da FC máxima (Z5 vai até o infinito). */
  maxPct: number;
  /** Cor do card (mesma paleta do mockup). */
  cor: string;
}

export const ZONAS: readonly Zona[] = [
  { id: 1, nome: 'Muito leve', rotulo: 'MUITO LEVE', minPct: 50, maxPct: 60, cor: '#CBD5E1' },
  { id: 2, nome: 'Leve', rotulo: 'LEVE', minPct: 60, maxPct: 70, cor: '#60A5FA' },
  { id: 3, nome: 'Moderada', rotulo: 'MODERADA', minPct: 70, maxPct: 80, cor: '#4ADE80' },
  { id: 4, nome: 'Intensa', rotulo: 'INTENSA', minPct: 80, maxPct: 90, cor: '#FB923C' },
  { id: 5, nome: 'Máxima', rotulo: 'MÁXIMA', minPct: 90, maxPct: Number.POSITIVE_INFINITY, cor: '#DC2626' },
] as const;

/** Percentual mínimo para contar como "minuto ativo" (acima de 60% da FC máx). */
export const PCT_MINUTO_ATIVO = 60;

export function zona(id: ZonaId): Zona {
  return ZONAS[id - 1]!;
}

/** Percentual da FC máxima (0–∞). */
export function percentualFcMax(bpm: number, fcMax: number): number {
  if (!(fcMax > 0)) throw new RangeError('fcMax deve ser positiva');
  if (!(bpm >= 0)) return 0;
  return (bpm / fcMax) * 100;
}

/**
 * Zona pelo percentual da FC máxima. Limites inferiores são inclusivos
 * (60% exato já é Z2). Abaixo de 50% retorna `null` (não está em zona).
 */
export function zonaPorPercentual(pct: number): ZonaId | null {
  if (!Number.isFinite(pct) || pct < ZONAS[0]!.minPct) return null;
  for (let i = ZONAS.length - 1; i >= 0; i--) {
    const z = ZONAS[i]!;
    if (pct >= z.minPct) return z.id;
  }
  return null;
}

export function zonaPorBpm(bpm: number, fcMax: number): ZonaId | null {
  return zonaPorPercentual(percentualFcMax(bpm, fcMax));
}

/** Texto principal do card: "ZONA 4 · INTENSA". */
export function textoZona(id: ZonaId): string {
  return `ZONA ${id} · ${zona(id).rotulo}`;
}
