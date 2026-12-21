import { describe, expect, it } from 'vitest';
import { kcalPorMinutoKeytel } from '../src';

describe('Keytel', () => {
  it('mulher, 150 bpm, 35 anos, 65 kg', () => {
    expect(kcalPorMinutoKeytel({ bpm: 150, idade: 35, pesoKg: 65, sexo: 'F' })).toBeCloseTo(9.813, 2);
  });
  it('homem, 150 bpm, 35 anos, 80 kg', () => {
    expect(kcalPorMinutoKeytel({ bpm: 150, idade: 35, pesoKg: 80, sexo: 'M' })).toBeCloseTo(14.938, 2);
  });
  it('nunca negativo', () => {
    expect(kcalPorMinutoKeytel({ bpm: 40, idade: 20, pesoKg: 120, sexo: 'F' })).toBe(0);
  });
  it('cresce com a frequência', () => {
    const p = { idade: 30, pesoKg: 60, sexo: 'F' as const };
    expect(kcalPorMinutoKeytel({ ...p, bpm: 160 })).toBeGreaterThan(kcalPorMinutoKeytel({ ...p, bpm: 120 }));
  });
});
