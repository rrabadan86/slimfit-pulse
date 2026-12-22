import { describe, expect, it } from 'vitest';
import { diaDaAula, mostraContagem, semBatimentos, textoAbre, nomeAula, barrasZonas, contagem, dataCurta, erroVinculo, minutos, porSemana, segundaDaSemana, textoComeco, type AulaAluna } from './aluna';

const aula = (inicio: string, extra: Partial<AulaAluna> = {}): AulaAluna => ({
  aula_id: inicio, inicio, duracao_min: 50, status: 'finalizada', tipo: 'SlimFit', zona_alvo: 4, pulseira: 40,
  pontos: '20.00', calorias: '300.5', min_zona: { '1': 0, '2': 0, '3': 0, '4': 0, '5': 0 },
  min_alvo: 0, min_ativos: 0, posicao: 1, turma: 3, ...extra,
});

describe('app da aluna', () => {
  it('contagem regressiva em mm:ss, sem negativos', () => {
    expect(contagem(12 * 60_000 + 4_000)).toBe('12:04');
    expect(contagem(500)).toBe('00:01');
    expect(contagem(-5000)).toBe('00:00');
    expect(contagem(3_725_000)).toBe('1:02:05');
  });

  it('texto de quando a aula começa', () => {
    const agora = new Date('2026-12-21T12:24:00Z');
    expect(textoComeco('2026-12-21T12:30:00Z', agora)).toBe('começa em 6 min');
    expect(textoComeco('2026-12-21T12:24:10Z', agora)).toBe('começa agora');
    expect(textoComeco('2026-12-21T12:20:00Z', agora)).toBe('começou há 4 min');
  });

  it('hoje e ontem no fuso de Goiânia', () => {
    const agora = new Date('2026-12-21T02:00:00Z'); // 20/12, 23h em Brasília
    expect(dataCurta('2026-12-20T22:00:00Z', agora)).toBe('Hoje');
    expect(dataCurta('2026-12-19T22:00:00Z', agora)).toBe('Ontem');
  });

  it('barras das zonas proporcionais à maior', () => {
    const b = barrasZonas({ '1': 2, '2': '5', '3': 10, '4': 20, '5': 0 });
    expect(b.map((x) => x.fracao)).toEqual([0.1, 0.25, 0.5, 1, 0]);
    expect(barrasZonas(null).every((x) => x.fracao === 0)).toBe(true);
  });

  it('minutos arredondados', () => {
    expect(minutos('12.4')).toBe('12 min');
    expect(minutos(0.3)).toBe('<1 min');
    expect(minutos(0)).toBe('0 min');
  });

  it('semana começa na segunda, no fuso local', () => {
    expect(segundaDaSemana('2026-12-21T15:00:00Z')).toBe('2026-12-21'); // segunda
    expect(segundaDaSemana('2026-12-27T15:00:00Z')).toBe('2026-12-21'); // domingo
    expect(segundaDaSemana('2026-12-21T02:00:00Z')).toBe('2026-12-14'); // domingo 23h local
  });

  it('soma por semana só as aulas finalizadas, com semanas vazias', () => {
    const agora = new Date('2026-12-23T15:00:00Z');
    const s = porSemana(
      [aula('2026-12-22T12:00:00Z'), aula('2026-12-21T12:00:00Z'), aula('2026-12-16T12:00:00Z'),
       aula('2026-12-23T12:00:00Z', { status: 'em_andamento' }), aula('2026-01-01T12:00:00Z')],
      3, agora,
    );
    expect(s.map((x) => x.inicio)).toEqual(['2026-12-07', '2026-12-14', '2026-12-21']);
    expect(s.map((x) => x.aulas)).toEqual([0, 1, 2]);
    expect(s[2]!.calorias).toBeCloseTo(601);
    expect(s[2]!.pontos).toBe(40);
  });

  it('erros do banco viram texto para a aluna', () => {
    expect(erroVinculo('pulseira 42 já está em uso')).toMatch(/outra aluna/);
    expect(erroVinculo('turma cheia (9 vagas)')).toBe('A turma está cheia.');
    expect(erroVinculo(undefined)).toMatch(/Tente de novo/);
  });

  it('texto de quando a vinculação abre, com amanhã', () => {
    const agora = new Date('2026-12-21T21:05:00Z'); // 18:05 em Goiânia
    expect(textoAbre('2026-12-21T22:45:00Z', agora)).toBe('Escolha sua pulseira a partir das 19:45');
    expect(textoAbre('2026-12-22T09:45:00Z', agora)).toBe('Escolha sua pulseira amanhã, a partir das 06:45');
  });
});

describe('nomeAula (D39)', () => {
  it('marca a aula avulsa', () => {
    expect(nomeAula('SlimFit', true)).toBe('SlimFit avulsa');
    expect(nomeAula('SlimFit', false)).toBe('SlimFit');
    expect(nomeAula('SlimFit')).toBe('SlimFit');
  });
});

describe('app da aluna (D48)', () => {
  const agora = new Date('2026-12-21T12:00:00Z');
  it('diz o dia da próxima aula', () => {
    expect(diaDaAula('2026-12-21T22:45:00Z', agora)).toBe('Hoje');
    expect(diaDaAula('2026-12-22T09:45:00Z', agora)).toBe('Amanhã');
    expect(diaDaAula('2026-12-23T09:45:00Z', agora)).toBe('qua, 23/12');
    expect(textoAbre('2026-12-23T09:45:00Z', agora)).toBe('Escolha sua pulseira qua, 23/12, a partir das 06:45');
  });
  it('só conta o tempo na última hora', () => {
    expect(mostraContagem(null)).toBe(false);
    expect(mostraContagem(3_600_001)).toBe(false);
    expect(mostraContagem(3_600_000)).toBe(true);
  });
  it('reconhece aula sem batimentos', () => {
    expect(semBatimentos({ calorias: '0.00', pontos: 0, min_ativos: '0' })).toBe(true);
    expect(semBatimentos({ calorias: '3.5', pontos: 0, min_ativos: 0 })).toBe(false);
  });
});
