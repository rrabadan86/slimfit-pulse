/** FC máxima pela idade — fórmula de Tanaka (ver docs/DECISOES.md, D3). */
export function fcMaxPorIdade(idade: number): number {
  if (!(idade > 0 && idade < 120)) throw new RangeError('idade inválida');
  return Math.round(208 - 0.7 * idade);
}

/** Idade em anos completos na data de referência. Datas ISO `AAAA-MM-DD`. */
export function idadeEm(nascimento: string, referencia: Date): number {
  const [a, m, d] = nascimento.split('-').map(Number);
  if (!a || !m || !d) throw new RangeError('nascimento deve ser AAAA-MM-DD');
  let idade = referencia.getFullYear() - a;
  const mesRef = referencia.getMonth() + 1;
  if (mesRef < m || (mesRef === m && referencia.getDate() < d)) idade--;
  return idade;
}

/** FC máxima a usar: o ajuste manual da gestão prevalece sobre a calculada. */
export function fcMaxEfetiva(opts: { nascimento: string; fcMaxManual?: number | null }, referencia: Date): number {
  if (opts.fcMaxManual != null && opts.fcMaxManual > 0) return opts.fcMaxManual;
  return fcMaxPorIdade(idadeEm(opts.nascimento, referencia));
}
