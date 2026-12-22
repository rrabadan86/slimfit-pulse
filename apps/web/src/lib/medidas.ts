import type { MeuTermo } from './termo';

/** Dados do cadastro que o app pede depois do login, se faltarem (D54). Sem React, para testar. */
export type Falta = 'peso' | 'altura' | 'nascimento' | 'sexo';

/** Cookie do "Agora não": a tela volta em 7 dias. */
export const COOKIE_MEDIDAS = 'medidas_depois';

/** Um pedido por vez: primeiro o termo. Quem não autorizou os batimentos não precisa dar medidas. */
export const pedeMedidas = (faltam: Falta[], termo: Pick<MeuTermo, 'situacao'> | null) =>
  faltam.length > 0 && termo?.situacao !== 'pendente' && termo?.situacao !== 'revogado';

const ROTULO: Record<Falta, string> = { peso: 'seu peso', altura: 'sua altura', nascimento: 'sua data de nascimento', sexo: 'seu sexo' };

/** Por que pedimos, sem prometer o que o dado não muda: a altura não entra em cálculo nenhum. */
export function motivo(faltam: Falta[]) {
  if (faltam.includes('nascimento')) return 'Com esses dados, suas zonas e calorias saem mais certas.';
  if (faltam.includes('peso')) return 'Com o seu peso, as calorias da aula saem mais certas.';
  if (faltam.includes('sexo')) return 'Com esse dado, as calorias da aula saem mais certas.';
  return 'Falta só a sua altura para completar o perfil.';
}

/** "Complete seu peso e altura para as calorias saírem certas". */
export function lembrete(faltam: Falta[]) {
  const nomes = faltam.map((f, i) => (i === 0 ? ROTULO[f] : ROTULO[f].replace(/^(seu|sua) /, '')));
  const lista = nomes.length > 1 ? `${nomes.slice(0, -1).join(', ')} e ${nomes.at(-1)}` : nomes[0];
  const fim = faltam.includes('nascimento') ? ' para suas zonas e calorias saírem certas'
    : faltam.some((f) => f !== 'altura') ? ' para as calorias saírem certas' : ' no perfil';
  return `Complete ${lista}${fim}`;
}
