import { describe, expect, it } from 'vitest';
import { lerInicio, maisNova, type InicioBanco } from './alunaDados';

const base: InicioBanco = { em: '2026-12-22T12:00:00+00:00', sala: 's', termo: null, faltam: null, estado: null, abre_em: null, aula: null, proxima: null, pulseiras: [], ultima: null, ultimas: [], semana: { aulas: 0, pontos: 0 } };

describe('tela inicial da aluna', () => {
  it('monta a aula da vez', () => {
    const { vez } = lerInicio({ ...base, estado: 'aberta', aula: { id: 'a', inicio_previsto: 'x', duracao_min: 50, tipo: 'HIIT', zona_alvo: null, avulsa: false } });
    expect(vez.estado).toBe('aberta');
    expect(vez.aula).toEqual({ id: 'a', inicio_previsto: 'x', duracao_min: 50, tipo: 'HIIT', zona_alvo: 0 });
  });
  it('fica com a leitura mais nova', () => {
    const a = lerInicio(base).vez;
    const b = lerInicio({ ...base, em: '2026-12-22T12:00:05.123456+00:00' }).vez;
    expect(maisNova(a, b)).toBe(b);
    expect(maisNova(b, a)).toBe(b);
    expect(maisNova(a, null)).toBe(a);
  });
});
