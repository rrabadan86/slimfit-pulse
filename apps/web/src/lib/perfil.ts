import { diaLocal, num, segundaDaSemana } from './aluna';

/** Regras puras do perfil da aluna na gestão (D47), para testar sem React. */

export type MetricaAula = 'pontos' | 'calorias';
export const lerMetricaAula = (v: unknown): MetricaAula => (v === 'calorias' ? 'calorias' : 'pontos');

export function somarDias(dia: string, n: number) {
  const d = new Date(`${dia}T12:00:00Z`);
  d.setUTCDate(d.getUTCDate() + n);
  return d.toISOString().slice(0, 10);
}

/** Segunda-feira da semana pedida em `?semana=AAAA-MM-DD`; inválida ou futura vira a semana atual. */
export function lerSemana(v: unknown, agora = new Date()) {
  const atual = segundaDaSemana(agora.toISOString());
  if (typeof v !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(v)) return atual;
  const d = new Date(`${v}T12:00:00Z`);
  if (Number.isNaN(d.getTime()) || d.toISOString().slice(0, 10) !== v) return atual;
  const segunda = segundaDaSemana(d.toISOString());
  return segunda < atual ? segunda : atual;
}

export type DiaSemana = { dia: string; letra: string; aulas: number; pontos: number; calorias: number; futuro: boolean };
const LETRAS = ['S', 'T', 'Q', 'Q', 'S', 'S', 'D'];

/** Os 7 dias a partir de `segunda`, somando as aulas de cada um. */
export function diasDaSemana(
  segunda: string,
  aulas: { data: string; pontos: number | string; calorias: number | string }[],
  agora = new Date(),
): DiaSemana[] {
  const hoje = diaLocal(agora);
  return LETRAS.map((letra, i) => {
    const dia = somarDias(segunda, i);
    const doDia = aulas.filter((a) => a.data === dia);
    return {
      dia,
      letra,
      aulas: doDia.length,
      pontos: doDia.reduce((s, a) => s + num(a.pontos), 0),
      calorias: doDia.reduce((s, a) => s + num(a.calorias), 0),
      futuro: dia > hoje,
    };
  });
}

/** Ordena do maior para o menor; empate divide a posição (1, 2, 2, 4), como no banco. */
export function classificar<T>(lista: T[], valor: (x: T) => number): { item: T; posicao: number }[] {
  const ordem = [...lista].sort((a, b) => valor(b) - valor(a));
  return ordem.map((item) => ({ item, posicao: ordem.findIndex((x) => valor(x) === valor(item)) + 1 }));
}

/** "Juliana da Silva Reis" → "Juliana Silva": dois nomes, sem parar no "da". */
export function doisNomes(nome: string) {
  const partes = nome.trim().split(/\s+/);
  const segundo = partes.slice(1).find((p) => !/^(d[aeo]s?|e)$/i.test(p));
  return segundo ? `${partes[0]} ${segundo}` : (partes[0] ?? '');
}

/** Duração real, de quando começou a quando terminou. */
export const duracaoReal = (a: { iniciada_em: string | null; finalizada_em: string | null; duracao_min: number }) =>
  a.iniciada_em && a.finalizada_em
    ? Math.max(0, Math.round((Date.parse(a.finalizada_em) - Date.parse(a.iniciada_em)) / 60_000))
    : a.duracao_min;
