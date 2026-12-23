import type { StatusAula } from './tipos';

/** Antecedência com que a vinculação da próxima aula abre. */
export const ABERTURA_ANTECEDENCIA_MS = 15 * 60_000;

/** Passou disto do fim previsto e ninguém finalizou: a aula ficou esquecida e não segura a sala (D79). */
export const ESQUECIDA_APOS_MS = 60 * 60_000;

export interface AulaAgenda {
  id: string;
  /** Início previsto (epoch ms). */
  inicioPrevisto: number;
  duracaoMin: number;
  status: StatusAula;
  /** Quando a professora iniciou (epoch ms), se iniciou. */
  iniciadaEm?: number | null;
}

export type AulaDaVez =
  /** Há aula acontecendo: é ela a da vez. `proxima` fica trancada (regra 3). */
  | { estado: 'em_andamento'; aula: AulaAgenda; proxima: AulaAgenda | null }
  /** Nenhuma em andamento e a próxima já está na janela de 15 min (ou atrasada). */
  | { estado: 'aberta'; aula: AulaAgenda }
  /** Próxima aula existe mas ainda não abriu. */
  | { estado: 'fechada'; aula: AulaAgenda; abreEm: number }
  | { estado: 'nenhuma' };

/**
 * Regra da "aula da vez" (SPEC → Vinculação; D1):
 * 1. Uma aula `em_andamento` tem prioridade, até 1 h depois do fim previsto dela.
 * 2. Sem aula em andamento, a próxima `agendada` abre 15 min antes do início
 *    previsto e continua aberta até o fim previsto (professora atrasada).
 * 3. Nunca duas ao mesmo tempo: enquanto há aula em andamento, a próxima não abre.
 *
 * `aulas` são as aulas da sala (de qualquer data); `agora` em epoch ms.
 */
export function aulaDaVez(aulas: readonly AulaAgenda[], agora: number): AulaDaVez {
  const fimPrevisto = (a: AulaAgenda) => a.inicioPrevisto + a.duracaoMin * 60_000;
  const agendadas = aulas
    .filter((a) => a.status === 'agendada' && fimPrevisto(a) > agora)
    .sort((a, b) => a.inicioPrevisto - b.inicioPrevisto);

  const emAndamento = aulas
    .filter((a) => a.status === 'em_andamento' && fimPrevisto(a) + ESQUECIDA_APOS_MS >= agora)
    .sort((a, b) => (a.iniciadaEm ?? a.inicioPrevisto) - (b.iniciadaEm ?? b.inicioPrevisto))[0];

  if (emAndamento) {
    const proxima = agendadas.find((a) => a.id !== emAndamento.id) ?? null;
    return { estado: 'em_andamento', aula: emAndamento, proxima };
  }

  const proxima = agendadas[0];
  if (!proxima) return { estado: 'nenhuma' };
  const abreEm = proxima.inicioPrevisto - ABERTURA_ANTECEDENCIA_MS;
  if (agora >= abreEm) return { estado: 'aberta', aula: proxima };
  return { estado: 'fechada', aula: proxima, abreEm };
}

/** A aluna só pode vincular pulseira à aula da vez, quando ela está aberta ou em andamento. */
export function podeVincular(vez: AulaDaVez, aulaId: string): boolean {
  return (vez.estado === 'aberta' || vez.estado === 'em_andamento') && vez.aula.id === aulaId;
}
