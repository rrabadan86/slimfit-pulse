import { describe, expect, it } from 'vitest';
import {
  alertaSobrecarga,
  filtrarPicos,
  msAtivos,
  preencherQuedas,
  resumirParticipacao,
  type LeituraFc,
} from '../src';

const s = (seg: number) => seg * 1000;
const serie = (bpms: number[], inicio = 0): LeituraFc[] => bpms.map((bpm, i) => ({ ts: inicio + s(i), bpm }));

describe('filtrarPicos', () => {
  it('descarta salto impossível de 90 para 190 em 1 s', () => {
    const r = filtrarPicos(serie([90, 92, 190, 93, 95]));
    expect(r.map((l) => l.bpm)).toEqual([90, 92, 93, 95]);
  });
  it('aceita subidas rápidas mas possíveis', () => {
    const r = filtrarPicos(serie([120, 140, 160, 175]));
    expect(r).toHaveLength(4);
  });
  it('descarta valores fora da faixa fisiológica', () => {
    const r = filtrarPicos(serie([0, 255, 100, 29, 101]));
    expect(r.map((l) => l.bpm)).toEqual([100, 101]);
  });
  it('a tolerância cresce com o intervalo entre leituras', () => {
    const r = filtrarPicos([{ ts: 0, bpm: 100 }, { ts: s(4), bpm: 190 }]);
    expect(r).toHaveLength(2); // 90 bpm em 4 s ≤ 25 × 4
  });
  it('aceita novo patamar confirmado por 3 leituras coerentes', () => {
    const r = filtrarPicos(serie([80, 81, 150, 152, 151, 153]));
    expect(r.map((l) => l.bpm)).toEqual([80, 81, 150, 152, 151, 153]);
  });
  it('não confirma picos incoerentes entre si', () => {
    const r = filtrarPicos(serie([80, 180, 140, 200, 82]));
    expect(r.map((l) => l.bpm)).toEqual([80, 82]);
  });
  it('ordena por timestamp', () => {
    const r = filtrarPicos([{ ts: s(2), bpm: 102 }, { ts: 0, bpm: 100 }, { ts: s(1), bpm: 101 }]);
    expect(r.map((l) => l.ts)).toEqual([0, s(1), s(2)]);
  });
});

describe('preencherQuedas', () => {
  it('mantém o último valor em quedas de até 10 s', () => {
    const a = preencherQuedas([{ ts: 0, bpm: 140 }, { ts: s(10), bpm: 142 }], { inicio: 0, fim: s(11) });
    expect(a.every((x) => x.bpm != null)).toBe(true);
    expect(a[5]).toEqual({ ts: s(5), bpm: 140, preenchida: true });
    expect(a[10]).toEqual({ ts: s(10), bpm: 142, preenchida: false });
  });
  it('acima de 10 s fica sem sinal', () => {
    const a = preencherQuedas([{ ts: 0, bpm: 140 }], { inicio: 0, fim: s(13) });
    expect(a[10]!.bpm).toBe(140);
    expect(a[11]!.bpm).toBeNull();
    expect(a[12]!.bpm).toBeNull();
  });
  it('antes da primeira leitura não há sinal', () => {
    const a = preencherQuedas([{ ts: s(2), bpm: 100 }], { inicio: 0, fim: s(3) });
    expect(a.map((x) => x.bpm)).toEqual([null, null, 100]);
  });
});

describe('minutos ativos', () => {
  it('conta só o tempo a partir de 60% da FC máx', () => {
    const fcMax = 200;
    const amostras = preencherQuedas(serie([100, 119, 120, 150, 190]), { inicio: 0, fim: s(5) });
    expect(msAtivos(amostras, fcMax)).toBe(s(3));
  });
});

describe('resumirParticipacao', () => {
  const perfil = { idade: 30, pesoKg: 60, sexo: 'F' as const, fcMax: 200 };
  const tipo = { zonaAlvo: 4 as const, pontosPorZona: { 1: 0, 2: 1, 3: 2, 4: 3, 5: 4 } };

  it('agrega 10 min em Z4 com pontos, calorias e minutos', () => {
    const leituras = Array.from({ length: 600 }, (_, i) => ({ ts: s(i), bpm: 170 }));
    const r = resumirParticipacao({ leituras, inicio: 0, fim: s(600), perfil, tipo });
    expect(r.segundosPorZona[4]).toBe(600);
    expect(r.segundosAlvo).toBe(600);
    expect(r.segundosAtivos).toBe(600);
    expect(r.pontos).toBeCloseTo(30);
    expect(r.calorias).toBeGreaterThan(80);
    expect(r.bpmMedio).toBe(170);
  });

  it('sem sinal não pontua', () => {
    const leituras = [{ ts: 0, bpm: 170 }];
    const r = resumirParticipacao({ leituras, inicio: 0, fim: s(60), perfil, tipo });
    expect(r.segundosPorZona[4]).toBe(11); // 0..10 s preenchidos
    expect(r.segundosSemSinal).toBe(49);
    expect(r.pontos).toBeCloseTo((11 / 60) * 3);
  });

  it('ignora picos ao agregar', () => {
    const leituras = serie([120, 120, 199, 120, 120]);
    const r = resumirParticipacao({ leituras, inicio: 0, fim: s(5), perfil, tipo });
    expect(r.segundosPorZona[5]).toBe(0);
    expect(r.bpmMax).toBe(120);
  });
});

describe('alertaSobrecarga', () => {
  const fcMax = 200;
  it('dispara após mais de 2 min acima de 95%', () => {
    const a = preencherQuedas(
      Array.from({ length: 125 }, (_, i) => ({ ts: s(i), bpm: 192 })),
      { inicio: 0, fim: s(125) },
    );
    expect(alertaSobrecarga(a, fcMax)).toBe(true);
    expect(alertaSobrecarga(a.slice(0, 100), fcMax)).toBe(false);
  });
  it('a sequência zera quando a FC cai', () => {
    const bpms = [...Array(100).fill(192), 180, ...Array(60).fill(192)];
    const a = preencherQuedas(serie(bpms), { inicio: 0, fim: s(bpms.length) });
    expect(alertaSobrecarga(a, fcMax)).toBe(false);
  });
});
