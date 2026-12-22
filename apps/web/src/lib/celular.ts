/** "+55 (62) 98888-7777" → "62988887777"; null se não for um número brasileiro com DDD. */
export function normalizarCelular(texto: string): string | null {
  let n = texto.replace(/\D/g, '').replace(/^0+/, '');
  if (n.length > 11 && n.startsWith('55')) n = n.slice(2);
  return /^[1-9]\d{9,10}$/.test(n) ? n : null;
}

/** "62988887777" → "(62) 98888-7777". */
export const formatarCelular = (n: string) => `(${n.slice(0, 2)}) ${n.slice(2, -4)}-${n.slice(-4)}`;
