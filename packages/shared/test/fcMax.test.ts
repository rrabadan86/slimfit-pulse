import { describe, expect, it } from 'vitest';
import { fcMaxEfetiva, fcMaxPorIdade, idadeEm } from '../src';

describe('FC máxima', () => {
  it('Tanaka: 208 − 0,7 × idade', () => {
    expect(fcMaxPorIdade(30)).toBe(187);
    expect(fcMaxPorIdade(45)).toBe(177); // 176,5 → 177
  });
  it('idade em anos completos', () => {
    expect(idadeEm('1990-06-15', new Date(2026, 5, 14))).toBe(35);
    expect(idadeEm('1990-06-15', new Date(2026, 5, 15))).toBe(36);
  });
  it('ajuste manual prevalece', () => {
    const ref = new Date(2026, 11, 21);
    expect(fcMaxEfetiva({ nascimento: '1990-01-01', fcMaxManual: 182 }, ref)).toBe(182);
    expect(fcMaxEfetiva({ nascimento: '1990-01-01', fcMaxManual: null }, ref)).toBe(fcMaxPorIdade(36));
  });
  it('rejeita entradas inválidas', () => {
    expect(() => fcMaxPorIdade(0)).toThrow();
    expect(() => idadeEm('abc', new Date())).toThrow();
  });
});
