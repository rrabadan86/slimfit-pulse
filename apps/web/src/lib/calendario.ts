/** Avisa com esta antecedência que as aulas geradas estão acabando. */
export const AVISO_DIAS = 14;

/** Frase de aviso quando o calendário acaba em até 14 dias (ou já acabou); null se ainda há folga. Datas AAAA-MM-DD. */
export function acabandoEm(ultima: string | null, hoje: string): string | null {
  if (!ultima || ultima < hoje) return 'As aulas geradas acabaram: a TV e o app estão sem próximas aulas.';
  const dias = Math.round((Date.parse(ultima) - Date.parse(hoje)) / 86_400_000);
  if (dias > AVISO_DIAS) return null;
  return `As aulas geradas vão só até ${ultima.slice(8, 10)}/${ultima.slice(5, 7)}. Gere as próximas.`;
}
