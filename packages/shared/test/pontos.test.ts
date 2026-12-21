import { describe, expect, it } from 'vitest';
import { pontosPorMinuto, pontosTotais, type PontosPorZona } from '../src';

const slimfit: PontosPorZona = { 1: 0, 2: 1, 3: 2, 4: 3, 5: 4 };
const circuito: PontosPorZona = { 1: 0, 2: 2, 3: 4, 4: 5, 5: 5 };

describe('pontos', () => {
  it('usa a tabela do tipo de aula', () => {
    expect(pontosPorMinuto(slimfit, 4)).toBe(3);
    expect(pontosPorMinuto(circuito, 4)).toBe(5);
  });
  it('fora de zona não pontua', () => {
    expect(pontosPorMinuto(slimfit, null)).toBe(0);
  });
  it('soma proporcional aos segundos em cada zona', () => {
    expect(pontosTotais(slimfit, { 2: 60, 4: 600, 5: 30 })).toBeCloseTo(1 + 30 + 2);
  });
});
