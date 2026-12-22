import { describe, expect, it } from 'vitest';
import { lugarDe } from './aluna';
import { escalaBpm, faixaAlvo, ordenarTurma, resumoTurma, trechos, type LinhaRanking } from './resumo';

const l = (n: number, eu = false): LinhaRanking => ({ eu, nome: `A${n}`, foto: null, pontos: 100 - n, calorias: n, pos_pontos: n, pos_calorias: 10 - n });

describe('resumo da aula', () => {
  it('ordena por pontos ou calorias', () => {
    const r = [l(2), l(1), l(3)];
    expect(ordenarTurma(r, 'pontos').map((x) => x.nome)).toEqual(['A1', 'A2', 'A3']);
    expect(ordenarTurma(r, 'calorias').map((x) => x.nome)).toEqual(['A3', 'A2', 'A1']);
  });
  it('mostra as primeiras e a dela', () => {
    const r = [1, 2, 3, 4, 5, 6, 7, 8, 9].map((n) => l(n, n === 8));
    expect(resumoTurma(r).map((x) => x.nome)).toEqual(['A1', 'A2', 'A3', 'A4', 'A5', 'A6', 'A8']);
    expect(resumoTurma(r.slice(0, 7))).toHaveLength(7);
  });
  it('faixa da zona-alvo', () => {
    expect(faixaAlvo(4, 180)).toEqual([144, 162]);
    expect(faixaAlvo(5, 180)![1]).toBe(Infinity);
    expect(faixaAlvo(4, null)).toBeNull();
    expect(faixaAlvo(0, 180)).toBeNull();
  });
  it('escala e vazios da curva', () => {
    expect(escalaBpm([[0, 88], [10, 168]])).toEqual({ min: 80, max: 180, marcas: [80, 100, 120, 140, 160, 180] });
    expect(trechos([[0, 90], [10, 92], [200, 100]]).map((t) => t.length)).toEqual([2, 1]);
  });
  it('lugar com o tamanho da turma', () => {
    expect(lugarDe(3, 9)).toBe('3º de 9');
    expect(lugarDe(1, 1)).toBe('1º lugar');
    expect(lugarDe(9, 8)).toBe('9º lugar'); // uma colega teve os dados apagados
    expect(lugarDe(null, 8)).toBe('—');
  });
});
