/** FC máxima pela idade — fórmula de Tanaka (ver docs/DECISOES.md, D3). */
export function fcMaxPorIdade(idade: number): number {
  if (!(idade > 0 && idade < 120)) throw new RangeError('idade inválida');
  return Math.round(208 - 0.7 * idade);
}

const DIA_NA_ACADEMIA = new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Sao_Paulo', year: 'numeric', month: '2-digit', day: '2-digit' });

/** Idade em anos completos na data de referência, no fuso da academia (o servidor roda em UTC). Datas ISO `AAAA-MM-DD`. */
export function idadeEm(nascimento: string, referencia: Date): number {
  const [a, m, d] = nascimento.split('-').map(Number);
  if (!a || !m || !d) throw new RangeError('nascimento deve ser AAAA-MM-DD');
  const [anoRef, mesRef, diaRef] = DIA_NA_ACADEMIA.format(referencia).split('-').map(Number) as [number, number, number];
  let idade = anoRef - a;
  if (mesRef < m || (mesRef === m && diaRef < d)) idade--;
  return idade;
}

/** FC máxima a usar: o ajuste manual da gestão prevalece sobre a calculada. */
export function fcMaxEfetiva(opts: { nascimento: string; fcMaxManual?: number | null }, referencia: Date): number {
  if (opts.fcMaxManual != null && opts.fcMaxManual > 0) return opts.fcMaxManual;
  return fcMaxPorIdade(idadeEm(opts.nascimento, referencia));
}
