import { describe, expect, it } from 'vitest';
import type { AulaAluna } from './aluna';
import { fraseDoDia, horaFalada, saudacao } from './saudacao';

const em = (t: string) => new Date(`2026-12-${t}:00-03:00`);
const base = { estado: null, aula: null, pulseiras: [], ultima: null, semana: { aulas: 0, pontos: 0 } };
const aula = { id: 'a', inicio_previsto: '2026-12-22T21:00:00Z', duracao_min: 50, tipo: 'HIIT', zona_alvo: 4 };
const minha = [{ pulseira_id: 'p', numero: 43, estado: 'minha' as const }];
const ultima = (inicio: string) => ({ status: 'finalizada', inicio }) as AulaAluna;

describe('saudação', () => {
  it('muda com a hora de São Paulo', () => {
    expect(['22T04:59', '22T05:00', '22T11:59', '22T12:00', '22T17:59', '22T18:00', '22T23:30'].map((t) => saudacao(em(t)))).toEqual([
      'Boa noite', 'Bom dia', 'Bom dia', 'Boa tarde', 'Boa tarde', 'Boa noite', 'Boa noite',
    ]);
  });
  it('fala a hora', () => {
    expect(horaFalada('2026-12-22T21:00:00Z')).toBe('18h');
    expect(horaFalada('2026-12-22T09:05:00Z')).toBe('6h05');
  });
  it('escolhe a frase', () => {
    const agora = em('22T15:00');
    expect(fraseDoDia({ ...base, estado: 'aberta', aula, pulseiras: minha }, agora)).toBe('Sua aula é hoje às 18h');
    expect(fraseDoDia({ ...base, estado: 'em_andamento', aula, pulseiras: minha }, agora)).toBe('Aproveite a aula!');
    // Aula do dia sem pulseira dela não é "sua aula".
    expect(fraseDoDia({ ...base, estado: 'aberta', aula, semana: { aulas: 2, pontos: '147.6' } }, agora)).toBe('2 aulas nesta semana · 148 pontos');
    expect(fraseDoDia({ ...base, ultima: ultima('2026-12-22T10:00:00Z'), semana: { aulas: 1, pontos: 90 } }, agora)).toBe('Aula concluída, mandou bem!');
    expect(fraseDoDia({ ...base, ultima: ultima('2026-12-21T10:00:00Z'), semana: { aulas: 1, pontos: 0 } }, agora)).toBe('1 aula nesta semana');
    expect(fraseDoDia(base, em('21T07:00'))).toBe('Bora começar a semana?');
    expect(fraseDoDia(base, em('25T07:00'))).toBe('Ainda dá tempo de treinar nesta semana!');
    expect(fraseDoDia(base, em('27T23:30'))).toBe('Ainda dá tempo de treinar nesta semana!');
  });
});
