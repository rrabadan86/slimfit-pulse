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
