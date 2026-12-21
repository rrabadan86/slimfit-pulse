import type { PontosPorZona, ZonaId } from './tipos';

/** Pontos por minuto na zona, conforme a tabela do tipo de aula. Fora de zona = 0. */
export function pontosPorMinuto(tabela: PontosPorZona, zona: ZonaId | null): number {
  return zona == null ? 0 : tabela[zona] ?? 0;
}

/** Total de pontos a partir dos segundos passados em cada zona. */
export function pontosTotais(tabela: PontosPorZona, segundosPorZona: Partial<Record<ZonaId, number>>): number {
  let total = 0;
  for (const z of [1, 2, 3, 4, 5] as const) {
    total += pontosPorMinuto(tabela, z) * ((segundosPorZona[z] ?? 0) / 60);
  }
  return total;
}
