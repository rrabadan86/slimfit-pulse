/** Regras puras do início da gestão (D42): situação de cada aula do dia e qual é a aula da vez. */

export type AulaInicio = {
  id: string;
  inicio_previsto: string;
  duracao_min: number;
  status: 'agendada' | 'em_andamento' | 'finalizada' | 'cancelada';
  iniciada_em: string | null;
  finalizada_em: string | null;
};

export type Tom = 'feita' | 'vivo' | 'aberta' | 'proxima' | 'apagado';

/** A vinculação abre 15 min antes do início (regra 2 da SPEC). */
const ABRE_ANTES_MS = 15 * 60_000;

const HORA = new Intl.DateTimeFormat('pt-BR', { hour: '2-digit', minute: '2-digit', timeZone: 'America/Sao_Paulo' });
export const hora = (iso: string | number | Date) => HORA.format(new Date(iso));

function minutos(de: string, ate: number) {
  return Math.max(0, Math.round((ate - new Date(de).getTime()) / 60_000));
}

export function fimPrevisto(a: AulaInicio): number {
  return new Date(a.inicio_previsto).getTime() + a.duracao_min * 60_000;
}

/** Texto e tom da situação da aula agora. */
export function situacaoAula(a: AulaInicio, agora = new Date()): { texto: string; tom: Tom } {
  const t = agora.getTime();
  if (a.status === 'finalizada' && a.iniciada_em && a.finalizada_em)
    return { texto: `feita · ${minutos(a.iniciada_em, new Date(a.finalizada_em).getTime())} min`, tom: 'feita' };
  if (a.status === 'em_andamento' && a.iniciada_em) return { texto: `ao vivo · ${minutos(a.iniciada_em, t)} min`, tom: 'vivo' };
  if (a.status === 'cancelada') return { texto: 'cancelada', tom: 'apagado' };
  if (fimPrevisto(a) <= t) return { texto: 'não aconteceu', tom: 'apagado' };
  const abre = new Date(a.inicio_previsto).getTime() - ABRE_ANTES_MS;
  if (abre <= t) return { texto: 'vinculação aberta', tom: 'aberta' };
  return { texto: `abre às ${hora(abre)}`, tom: 'proxima' };
}

/** Ficou aberta: passou mais de 1 h do fim previsto e ninguém finalizou. */
export function esquecida(a: AulaInicio, agora = new Date()): boolean {
  return a.status === 'em_andamento' && fimPrevisto(a) + 60 * 60_000 < agora.getTime();
}

/** A que está acontecendo; se nenhuma, a próxima agendada que ainda não passou do horário. */
export function aulaDaVez<T extends AulaInicio>(aulas: T[], agora = new Date()): T | undefined {
  const emAndamento = aulas.find((a) => a.status === 'em_andamento' && !esquecida(a, agora));
  if (emAndamento) return emAndamento;
  return [...aulas]
    .filter((a) => a.status === 'agendada' && fimPrevisto(a) > agora.getTime())
    .sort((x, y) => x.inicio_previsto.localeCompare(y.inicio_previsto))[0];
}

export type Metrica = 'pontos' | 'calorias' | 'aulas';
export type Periodo = 'semana' | 'mes' | 'sempre';

export function lerMetrica(v: unknown): Metrica {
  return v === 'calorias' || v === 'aulas' ? v : 'pontos';
}
export function lerPeriodo(v: unknown): Periodo {
  return v === 'semana' || v === 'sempre' ? v : 'mes';
}

export function valorRanking(m: Metrica, v: number): string {
  const n = Math.round(v).toLocaleString('pt-BR');
  if (m === 'calorias') return `${n} kcal`;
  if (m === 'aulas') return `${n} ${Math.round(v) === 1 ? 'aula' : 'aulas'}`;
  return `${n} pts`;
}
