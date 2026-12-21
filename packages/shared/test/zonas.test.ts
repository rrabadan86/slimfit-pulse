import { describe, expect, it } from 'vitest';
import { percentualFcMax, textoZona, zonaPorBpm, zonaPorPercentual } from '../src';

describe('zonaPorPercentual', () => {
  it.each([
    [49.9, null],
    [50, 1],
    [59.99, 1],
    [60, 2],
    [69.9, 2],
    [70, 3],
    [80, 4],
    [89.99, 4],
    [90, 5],
    [100, 5],
    [112, 5],
  ] as const)('%s%% → %s', (pct, esperado) => {
    expect(zonaPorPercentual(pct)).toBe(esperado);
  });

  it('valores inválidos não têm zona', () => {
    expect(zonaPorPercentual(Number.NaN)).toBeNull();
    expect(zonaPorPercentual(-5)).toBeNull();
  });
});

describe('percentualFcMax / zonaPorBpm', () => {
  it('calcula o percentual', () => {
    expect(percentualFcMax(152, 190)).toBeCloseTo(80);
    expect(zonaPorBpm(152, 190)).toBe(4);
    expect(zonaPorBpm(171, 190)).toBe(5);
  });
  it('rejeita FC máx inválida', () => {
    expect(() => percentualFcMax(100, 0)).toThrow(RangeError);
  });
});

describe('textoZona', () => {
  it('formata como no card da TV', () => {
    expect(textoZona(4)).toBe('ZONA 4 · INTENSA');
    expect(textoZona(5)).toBe('ZONA 5 · MÁXIMA');
  });
});
