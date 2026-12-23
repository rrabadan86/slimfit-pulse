import { describe, expect, it } from 'vitest';
import { aulaDaVez, podeVincular, type AulaAgenda } from '../src';

const min = (m: number) => m * 60_000;
const H9 = Date.UTC(2026, 11, 21, 12, 0); // 09:00 em Goiânia (UTC−3)

const aula = (id: string, inicioMin: number, extra: Partial<AulaAgenda> = {}): AulaAgenda => ({
  id,
  inicioPrevisto: H9 + min(inicioMin),
  duracaoMin: 50,
  status: 'agendada',
  ...extra,
});

describe('aulaDaVez', () => {
  it('esquecida aberta há mais de 1 h do fim previsto não trava a seguinte (D79)', () => {
    const aulas = [aula('velha', 0, { status: 'em_andamento', iniciadaEm: H9 }), aula('b', 115)];
    expect(aulaDaVez(aulas, H9 + min(110))).toMatchObject({ estado: 'em_andamento', aula: { id: 'velha' } });
    expect(aulaDaVez(aulas, H9 + min(111))).toMatchObject({ estado: 'aberta', aula: { id: 'b' } });
  });

  it('sem aulas → nenhuma', () => {
    expect(aulaDaVez([], H9)).toEqual({ estado: 'nenhuma' });
  });

  it('próxima fica fechada até 15 min antes, com horário de abertura', () => {
    const r = aulaDaVez([aula('a', 30)], H9);
    expect(r).toEqual({ estado: 'fechada', aula: aula('a', 30), abreEm: H9 + min(15) });
  });

  it('abre exatamente 15 min antes', () => {
    expect(aulaDaVez([aula('a', 30)], H9 + min(15)).estado).toBe('aberta');
  });

  it('continua aberta se a professora atrasar o início', () => {
    const r = aulaDaVez([aula('a', 0)], H9 + min(5));
    expect(r).toMatchObject({ estado: 'aberta', aula: { id: 'a' } });
  });

  it('aula em andamento tem prioridade e a próxima fica trancada (regra 3)', () => {
    const aulas = [aula('a', 0, { status: 'em_andamento', iniciadaEm: H9 }), aula('b', 60)];
    const r = aulaDaVez(aulas, H9 + min(50)); // faltam 10 min para b
    expect(r).toMatchObject({ estado: 'em_andamento', aula: { id: 'a' }, proxima: { id: 'b' } });
    expect(podeVincular(r, 'a')).toBe(true);
    expect(podeVincular(r, 'b')).toBe(false);
  });

  it('aula em andamento que passou do horário continua sendo a da vez', () => {
    const aulas = [aula('a', 0, { status: 'em_andamento' }), aula('b', 55)];
    expect(aulaDaVez(aulas, H9 + min(70))).toMatchObject({ estado: 'em_andamento', aula: { id: 'a' } });
  });

  it('depois de finalizada, a próxima abre se estiver na janela', () => {
    const aulas = [aula('a', 0, { status: 'finalizada' }), aula('b', 60)];
    expect(aulaDaVez(aulas, H9 + min(50))).toMatchObject({ estado: 'aberta', aula: { id: 'b' } });
  });

  it('nunca retorna duas: escolhe a mais cedo entre agendadas', () => {
    const aulas = [aula('c', 120), aula('b', 60)];
    expect(aulaDaVez(aulas, H9 + min(50))).toMatchObject({ estado: 'aberta', aula: { id: 'b' } });
  });

  it('ignora agendadas cujo horário já terminou', () => {
    const aulas = [aula('velha', -120), aula('b', 60)];
    expect(aulaDaVez(aulas, H9)).toMatchObject({ estado: 'fechada', aula: { id: 'b' } });
  });

  it('não permite vincular aula fechada', () => {
    const r = aulaDaVez([aula('a', 30)], H9);
    expect(podeVincular(r, 'a')).toBe(false);
  });
});
