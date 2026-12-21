import { kcalPorMinutoKeytel } from './calorias';
import { pontosPorMinuto } from './pontos';
import type { LeituraFc, PerfilFisiologico, TipoAula, ZonaId } from './tipos';
import { PCT_MINUTO_ATIVO, percentualFcMax, zonaPorPercentual } from './zonas';

/** Parâmetros de limpeza (ver docs/DECISOES.md, D4). */
export const LIMPEZA_PADRAO = {
  bpmMin: 30,
  bpmMax: 230,
  /** Variação máxima aceitável por segundo entre leituras. */
  maxDeltaBpmPorSeg: 25,
  /** Leituras rejeitadas seguidas e coerentes entre si que confirmam um novo patamar. */
  confirmacoes: 3,
  toleranciaConfirmacao: 10,
  /** Queda de sinal que ainda é preenchida com o último valor. */
  maxQuedaMs: 10_000,
} as const;

export type OpcoesLimpeza = Partial<typeof LIMPEZA_PADRAO>;

/**
 * Remove leituras impossíveis: fora da faixa fisiológica ou com salto maior do que
 * `maxDeltaBpmPorSeg` em relação à última leitura aceita. Se `confirmacoes` leituras
 * rejeitadas seguidas concordam entre si, o novo patamar é aceito.
 * Retorna as leituras aceitas, ordenadas por `ts`.
 */
export function filtrarPicos(leituras: readonly LeituraFc[], opcoes: OpcoesLimpeza = {}): LeituraFc[] {
  const o = { ...LIMPEZA_PADRAO, ...opcoes };
  const ordenadas = [...leituras].sort((a, b) => a.ts - b.ts);
  const aceitas: LeituraFc[] = [];
  let candidatas: LeituraFc[] = [];

  for (const l of ordenadas) {
    if (!Number.isFinite(l.bpm) || l.bpm < o.bpmMin || l.bpm > o.bpmMax) continue;
    const ultima = aceitas[aceitas.length - 1];
    if (!ultima) {
      aceitas.push(l);
      continue;
    }
    const dtSeg = Math.max(1, (l.ts - ultima.ts) / 1000);
    if (Math.abs(l.bpm - ultima.bpm) <= o.maxDeltaBpmPorSeg * dtSeg) {
      // Candidatas pendentes coerentes com a leitura aceita também eram reais.
      const coerentes = candidatas.filter((c) => Math.abs(c.bpm - l.bpm) <= o.toleranciaConfirmacao);
      if (coerentes.length === candidatas.length) aceitas.push(...coerentes);
      aceitas.push(l);
      candidatas = [];
      continue;
    }
    candidatas.push(l);
    const bpms = candidatas.map((c) => c.bpm);
    if (Math.max(...bpms) - Math.min(...bpms) > o.toleranciaConfirmacao) {
      candidatas = [l];
    } else if (candidatas.length >= o.confirmacoes) {
      aceitas.push(...candidatas);
      candidatas = [];
    }
  }
  return aceitas;
}

/** Uma amostra por passo de tempo. `bpm` nulo = sem sinal. */
export interface Amostra {
  ts: number;
  bpm: number | null;
  /** true quando o valor foi repetido de uma leitura anterior (queda ≤ 10 s). */
  preenchida: boolean;
}

/**
 * Converte leituras irregulares numa série regular de `inicio` (inclusivo) a `fim`
 * (exclusivo). Em cada passo usa a leitura mais recente; se ela tiver mais de
 * `maxQuedaMs`, a amostra fica sem sinal.
 */
export function preencherQuedas(
  leituras: readonly LeituraFc[],
  janela: { inicio: number; fim: number; passoMs?: number },
  opcoes: Pick<OpcoesLimpeza, 'maxQuedaMs'> = {},
): Amostra[] {
  const passo = janela.passoMs ?? 1000;
  const maxQueda = opcoes.maxQuedaMs ?? LIMPEZA_PADRAO.maxQuedaMs;
  if (!(passo > 0)) throw new RangeError('passoMs deve ser positivo');
  const ordenadas = [...leituras].sort((a, b) => a.ts - b.ts);
  const out: Amostra[] = [];
  let i = -1;
  for (let t = janela.inicio; t < janela.fim; t += passo) {
    while (i + 1 < ordenadas.length && ordenadas[i + 1]!.ts <= t) i++;
    const l = i >= 0 ? ordenadas[i]! : undefined;
    if (!l || t - l.ts > maxQueda) {
      out.push({ ts: t, bpm: null, preenchida: false });
    } else {
      out.push({ ts: t, bpm: l.bpm, preenchida: t - l.ts >= passo });
    }
  }
  return out;
}

/** Tempo em ms em que a aluna esteve acima de `PCT_MINUTO_ATIVO` (inclusive). */
export function msAtivos(amostras: readonly Amostra[], fcMax: number, passoMs = 1000): number {
  return amostras.filter((a) => a.bpm != null && percentualFcMax(a.bpm, fcMax) >= PCT_MINUTO_ATIVO).length * passoMs;
}

export interface ResumoParticipacao {
  segundosPorZona: Record<ZonaId, number>;
  segundosAlvo: number;
  segundosAtivos: number;
  segundosSemSinal: number;
  pontos: number;
  calorias: number;
  bpmMedio: number | null;
  bpmMax: number | null;
}

/**
 * Agrega as leituras de uma participação: limpa picos, preenche quedas e acumula
 * segundo a segundo. Sem sinal não conta ponto, caloria nem minuto (D4/D5).
 */
export function resumirParticipacao(p: {
  leituras: readonly LeituraFc[];
  inicio: number;
  fim: number;
  perfil: PerfilFisiologico;
  tipo: Pick<TipoAula, 'zonaAlvo' | 'pontosPorZona'>;
  opcoes?: OpcoesLimpeza;
}): ResumoParticipacao {
  const limpas = filtrarPicos(p.leituras, p.opcoes);
  const amostras = preencherQuedas(limpas, { inicio: p.inicio, fim: p.fim, passoMs: 1000 }, p.opcoes);
  const r: ResumoParticipacao = {
    segundosPorZona: { 1: 0, 2: 0, 3: 0, 4: 0, 5: 0 },
    segundosAlvo: 0,
    segundosAtivos: 0,
    segundosSemSinal: 0,
    pontos: 0,
    calorias: 0,
    bpmMedio: null,
    bpmMax: null,
  };
  let soma = 0;
  let n = 0;
  for (const a of amostras) {
    if (a.bpm == null) {
      r.segundosSemSinal++;
      continue;
    }
    const pct = percentualFcMax(a.bpm, p.perfil.fcMax);
    const z = zonaPorPercentual(pct);
    if (z != null) r.segundosPorZona[z]++;
    if (z === p.tipo.zonaAlvo) r.segundosAlvo++;
    if (pct >= PCT_MINUTO_ATIVO) r.segundosAtivos++;
    r.pontos += pontosPorMinuto(p.tipo.pontosPorZona, z) / 60;
    r.calorias += kcalPorMinutoKeytel({ bpm: a.bpm, ...p.perfil }) / 60;
    soma += a.bpm;
    n++;
    r.bpmMax = Math.max(r.bpmMax ?? 0, a.bpm);
  }
  r.bpmMedio = n ? soma / n : null;
  return r;
}

/**
 * Alerta de segurança: a aluna está acima de `pct`% da FC máx há mais de `duracaoMs`
 * sem interrupção, contando a partir da amostra mais recente. Sem sinal interrompe.
 */
export function alertaSobrecarga(
  amostras: readonly Amostra[],
  fcMax: number,
  opts: { pct?: number; duracaoMs?: number } = {},
): boolean {
  const limite = opts.pct ?? 95;
  const duracao = opts.duracaoMs ?? 120_000;
  const ultima = amostras[amostras.length - 1];
  if (!ultima) return false;
  let inicioSequencia: number | null = null;
  for (let i = amostras.length - 1; i >= 0; i--) {
    const a = amostras[i]!;
    if (a.bpm == null || percentualFcMax(a.bpm, fcMax) <= limite) break;
    inicioSequencia = a.ts;
  }
  return inicioSequencia != null && ultima.ts - inicioSequencia >= duracao;
}
