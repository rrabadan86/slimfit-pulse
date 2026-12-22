/** Busca por nome (D59). A mesma regra vale na TV, em `BuscaNome.kt`. */
const simples = (t: string) => t.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().trim();

/**
 * Cada pedaço digitado tem de começar alguma palavra do nome: "ana s" acha "Ana Paula Souza". Acentos e maiúsculas
 * não importam. Quem tem o primeiro nome começando pelo que foi digitado vem antes.
 */
export function buscarNome<T extends { nome: string }>(lista: T[], texto: string): T[] {
  const pedacos = simples(texto).split(/\s+/).filter(Boolean);
  if (pedacos.length === 0) return lista;
  const achadas = lista.filter((x) => {
    const palavras = simples(x.nome).split(/\s+/);
    return pedacos.every((p) => palavras.some((w) => w.startsWith(p)));
  });
  const naFrente = (x: T) => simples(x.nome).startsWith(pedacos[0]!);
  return [...achadas.filter(naFrente), ...achadas.filter((x) => !naFrente(x))];
}
