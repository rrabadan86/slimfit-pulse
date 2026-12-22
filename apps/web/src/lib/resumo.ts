import { ZONAS } from '@slimfit/shared';

/** Resposta de `aluna_aula_detalhe` (D57). Sem React, para testar. */
export type LinhaRanking = {
  eu: boolean;
  /** Nulos: retirou a autorização ou pediu a exclusão. */
  nome: string | null;
  foto: string | null;
  pontos: number | null;
  calorias: number | null;
  pos_pontos: number;
  pos_calorias: number;
};
export type Ponto = [segundos: number, bpm: number];
export type DetalheAula = { segundos: number; fc_max: number | null; media: number | null; curva: Ponto[]; ranking: LinhaRanking[] };
export type MetricaTurma = 'pontos' | 'calorias';

/** Pelas posições do banco: quem está sem números continua no lugar certo. */
export const ordenarTurma = (r: LinhaRanking[], m: MetricaTurma) => [...r].sort((a, b) => a[`pos_${m}`] - b[`pos_${m}`]);

/** Seis primeiras e, se ela estiver abaixo, também a linha dela. */
export const resumoTurma = (r: LinhaRanking[], n = 6) => (r.length <= n + 1 ? r : r.filter((x, i) => i < n || x.eu));

/** Faixa da zona-alvo em bpm. Z5 não tem limite de cima. */
export function faixaAlvo(zona: number, fcMax: number | null): [number, number] | null {
  const z = ZONAS.find((x) => x.id === zona);
  return z && fcMax ? [(z.minPct / 100) * fcMax, (z.maxPct / 100) * fcMax] : null;
}

/** Limites e marcas do eixo de bpm, de 20 em 20 (ou 40 em 40). */
export function escalaBpm(curva: Ponto[]) {
  const v = curva.map((p) => p[1]);
  const min = Math.floor((Math.min(...v) - 5) / 20) * 20;
  const max = Math.ceil((Math.max(...v) + 5) / 20) * 20;
  const passo = max - min > 100 ? 40 : 20;
  const marcas: number[] = [];
  for (let m = min; m <= max; m += passo) marcas.push(m);
  return { min, max, marcas };
}

/** Trechos seguidos da curva: mais de 1 min sem sinal vira um vazio, não uma reta. */
export function trechos(curva: Ponto[], vazio = 60): Ponto[][] {
  const r: Ponto[][] = [];
  for (const p of curva) {
    const t = r.at(-1);
    if (t && p[0] - t.at(-1)![0] <= vazio) t.push(p);
    else r.push([p]);
  }
  return r;
}
