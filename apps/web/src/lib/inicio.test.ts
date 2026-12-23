import { describe, expect, it } from 'vitest';
import { aulaDaVez, esquecida, lerMetrica, lerPeriodo, situacaoAula, valorRanking, type AulaInicio } from './inicio';

const agora = new Date('2026-12-21T21:55:00Z'); // 18:55 em Brasília
const aula = (p: Partial<AulaInicio> & { inicio_previsto: string }): AulaInicio => ({
  id: p.inicio_previsto, duracao_min: 60, status: 'agendada', iniciada_em: null, finalizada_em: null, ...p,
});

describe('situação da aula no início da gestão', () => {
  it('feita mostra a duração real', () => {
    const a = aula({ inicio_previsto: '2026-12-21T19:15:00Z', status: 'finalizada', iniciada_em: '2026-12-21T19:50:00Z', finalizada_em: '2026-12-21T20:44:00Z' });
    expect(situacaoAula(a, agora)).toEqual({ texto: 'feita · 54 min', tom: 'feita' });
  });
  it('ao vivo conta desde o início real', () => {
    const a = aula({ inicio_previsto: '2026-12-21T21:30:00Z', status: 'em_andamento', iniciada_em: '2026-12-21T21:32:00Z' });
    expect(situacaoAula(a, agora)).toEqual({ texto: 'ao vivo · 23 min', tom: 'vivo' });
  });
  it('agendada que passou do horário não aconteceu', () => {
    expect(situacaoAula(aula({ inicio_previsto: '2026-12-21T17:00:00Z' }), agora).tom).toBe('apagado');
  });
  it('vinculação abre 15 min antes', () => {
    expect(situacaoAula(aula({ inicio_previsto: '2026-12-21T22:05:00Z' }), agora)).toEqual({ texto: 'vinculação aberta', tom: 'aberta' });
    expect(situacaoAula(aula({ inicio_previsto: '2026-12-21T22:45:00Z' }), agora)).toEqual({ texto: 'abre às 19:30', tom: 'proxima' });
  });
});

describe('aula da vez', () => {
  it('em andamento ganha de tudo', () => {
    const aulas = [aula({ inicio_previsto: '2026-12-21T22:45:00Z' }), aula({ inicio_previsto: '2026-12-21T21:30:00Z', status: 'em_andamento', iniciada_em: '2026-12-21T21:32:00Z' })];
    expect(aulaDaVez(aulas, agora)?.status).toBe('em_andamento');
  });
  it('senão a próxima que ainda não passou, pulando as que não aconteceram', () => {
    const aulas = [aula({ inicio_previsto: '2026-12-21T23:30:00Z' }), aula({ inicio_previsto: '2026-12-21T17:00:00Z' }), aula({ inicio_previsto: '2026-12-21T22:45:00Z' })];
    expect(aulaDaVez(aulas, agora)?.inicio_previsto).toBe('2026-12-21T22:45:00Z');
  });
  it('aula esquecida aberta não esconde a próxima', () => {
    const velha = aula({ inicio_previsto: '2026-12-21T10:00:00Z', status: 'em_andamento', iniciada_em: '2026-12-21T10:00:00Z' });
    const proxima = aula({ inicio_previsto: '2026-12-21T22:45:00Z' });
    expect(esquecida(velha, agora)).toBe(true);
    expect(aulaDaVez([velha, proxima], agora)).toBe(proxima);
  });
  it('nada quando o dia acabou', () => {
    expect(aulaDaVez([aula({ inicio_previsto: '2026-12-21T17:00:00Z', status: 'finalizada' })], agora)).toBeUndefined();
  });
});

describe('ranking', () => {
  it('lê os filtros da URL com padrão', () => {
    expect(lerMetrica('calorias')).toBe('calorias');
    expect(lerMetrica('x')).toBe('pontos');
    expect(lerPeriodo(undefined)).toBe('mes');
  });
  it('formata o valor', () => {
    expect(valorRanking('pontos', 1234.4)).toBe('1.234 pts');
    expect(valorRanking('aulas', 1)).toBe('1 aula');
    expect(valorRanking('calorias', 980)).toBe('980 kcal');
  });
});
