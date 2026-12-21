/** Textos da exclusão de pulseiras (D25): sem histórico é apagada, com histórico é arquivada. */

function plural(n: number, um: string, varios: string) {
  return `${n} ${n === 1 ? um : varios}`;
}

/** Pergunta antes de excluir, já dizendo o que vai acontecer com cada uma. */
export function textoConfirmacao(semHistorico: number, comHistorico: number): string {
  const partes: string[] = [];
  if (semHistorico) partes.push(`${plural(semHistorico, 'será apagada', 'serão apagadas')} de vez`);
  if (comHistorico)
    partes.push(
      `${plural(comHistorico, 'será arquivada', 'serão arquivadas')} (já ${comHistorico === 1 ? 'foi usada' : 'foram usadas'} em aulas; o histórico fica e dá para restaurar)`,
    );
  const total = semHistorico + comHistorico;
  return `Excluir ${plural(total, 'pulseira', 'pulseiras')}?\n\n${partes.join('\n')}`;
}

/** Resultado mostrado depois da exclusão. */
export function textoResultado(apagadas: number, arquivadas: number): string {
  const partes: string[] = [];
  if (apagadas) partes.push(plural(apagadas, 'apagada', 'apagadas'));
  if (arquivadas) partes.push(`${plural(arquivadas, 'arquivada', 'arquivadas')} (tinha histórico)`);
  return partes.length ? `${partes.join(', ')}.` : 'Nada foi excluído.';
}

// ----------------------------------------------------------- histórico de uso (D40)

export type UsoPulseira = {
  participacao_id: string;
  usuario_id: string;
  nome: string;
  foto_url: string | null;
  aula_id: string;
  inicio: string;
  status: 'agendada' | 'em_andamento' | 'finalizada' | 'cancelada';
  finalizada_em: string | null;
  tipo: string;
  avulsa: boolean;
  sala: string;
  vinculada_em: string;
  ultimo_batimento: string | null;
  batimentos: number;
};

/** Depois do fim da aula, quanto tempo sem sinal na TV antes de pedir para conferir a devolução. */
const MARGEM_MS = 5 * 60_000;
/** O aviso só vale para o uso recente: depois disso a pulseira já teria aparecido em outra aula. */
const JANELA_MS = 24 * 60 * 60_000;

export type SituacaoPulseira =
  | { tipo: 'em_uso'; nome: string }
  | { tipo: 'conferir'; nome: string; ultimoSinal: string | null }
  | null;

/**
 * Situação da pulseira pelo último uso: em uso agora, ou "confira a devolução" quando a aula
 * terminou há menos de 24 h e a TV não viu a pulseira depois do fim (D40).
 */
export function situacaoPulseira(ultimo: UsoPulseira | undefined, ultimoSinalTv: string | null, agora = new Date()): SituacaoPulseira {
  if (!ultimo) return null;
  if (ultimo.status === 'em_andamento') return { tipo: 'em_uso', nome: ultimo.nome };
  if (ultimo.status !== 'finalizada' || !ultimo.finalizada_em) return null;
  const fim = new Date(ultimo.finalizada_em).getTime();
  if (agora.getTime() - fim > JANELA_MS) return null;
  const visto = ultimoSinalTv ? new Date(ultimoSinalTv).getTime() : 0;
  if (visto > fim + MARGEM_MS) return null; // a TV viu a pulseira depois da aula: está na academia
  const candidatos = [ultimo.ultimo_batimento, ultimoSinalTv].filter((t): t is string => !!t);
  const ultimoSinal = candidatos.sort().at(-1) ?? null;
  return { tipo: 'conferir', nome: ultimo.nome, ultimoSinal };
}
