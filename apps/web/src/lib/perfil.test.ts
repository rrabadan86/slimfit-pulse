import { describe, expect, it } from 'vitest';
import { classificar, diasDaSemana, doisNomes, duracaoReal, lerSemana } from './perfil';

// Terça, 22/12/2026, 12h em Brasília.
const agora = new Date('2026-12-22T15:00:00Z');

describe('perfil da aluna na gestão (D47)', () => {
  it('semana: volta para segunda, nunca futura, ignora lixo', () => {
    expect(lerSemana(undefined, agora)).toBe('2026-12-21');
    expect(lerSemana('2026-12-17', agora)).toBe('2026-12-14');
    expect(lerSemana('2027-03-01', agora)).toBe('2026-12-21');
    expect(lerSemana('2026-02-31', agora)).toBe('2026-12-21');
    expect(lerSemana('x', agora)).toBe('2026-12-21');
  });
  it('domingo à noite em Brasília ainda é a semana que termina', () => {
    expect(lerSemana(undefined, new Date('2026-12-21T01:00:00Z'))).toBe('2026-12-14');
  });
  it('soma as aulas do mesmo dia e marca os dias futuros', () => {
    const d = diasDaSemana('2026-12-21', [
      { data: '2026-12-21', pontos: '10.5', calorias: 100 },
      { data: '2026-12-21', pontos: 5, calorias: 50 },
      { data: '2026-12-14', pontos: 99, calorias: 99 },
    ], agora);
    expect(d).toHaveLength(7);
    expect(d[0]).toMatchObject({ dia: '2026-12-21', aulas: 2, pontos: 15.5, calorias: 150, futuro: false });
    expect(d[1]).toMatchObject({ aulas: 0, futuro: false });
    expect(d[2]!.futuro).toBe(true);
    expect(d[6]!.dia).toBe('2026-12-27');
  });
  it('empate divide a posição', () => {
    expect(classificar([5, 9, 7, 7, 1], (x) => x).map((x) => [x.item, x.posicao])).toEqual([[9, 1], [7, 2], [7, 2], [5, 4], [1, 5]]);
  });
  it('dois nomes sem preposição', () => {
    expect(doisNomes('Juliana da Silva Reis')).toBe('Juliana Silva');
    expect(doisNomes('Ana Paula')).toBe('Ana Paula');
    expect(doisNomes(' Bia ')).toBe('Bia');
  });
  it('duração real, ou a prevista se faltar horário', () => {
    expect(duracaoReal({ iniciada_em: '2026-12-22T10:00:00Z', finalizada_em: '2026-12-22T10:52:10Z', duracao_min: 50 })).toBe(52);
    expect(duracaoReal({ iniciada_em: null, finalizada_em: null, duracao_min: 50 })).toBe(50);
  });
});
