import type { Sexo } from './tipos';

/**
 * Gasto calórico em kcal/min pela fórmula de Keytel et al. (2005), versão sem VO2máx.
 * Resultados negativos (FC muito baixa) viram 0. Ver docs/DECISOES.md, D6.
 */
export function kcalPorMinutoKeytel(p: { bpm: number; idade: number; pesoKg: number; sexo: Sexo }): number {
  const { bpm, idade, pesoKg, sexo } = p;
  const kj =
    sexo === 'M'
      ? -55.0969 + 0.6309 * bpm + 0.1988 * pesoKg + 0.2017 * idade
      : -20.4022 + 0.4472 * bpm - 0.1263 * pesoKg + 0.074 * idade;
  return Math.max(0, kj / 4.184);
}
