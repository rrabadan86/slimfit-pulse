const simples = (t: string) => t.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().trim().split(/\s+/);

/**
 * Cadastro sem acesso que parece ser de quem pediu: mesmo e-mail, ou primeiro e último nome iguais.
 * Com duas parecidas, não sugere nenhuma: quem libera decide.
 */
export function cadastroParecido<A extends { nome: string; email: string | null }>(p: { nome: string; email: string }, alunas: A[]): A | null {
  const mesmoEmail = alunas.find((a) => a.email === p.email);
  if (mesmoEmail) return mesmoEmail;
  const pontas = (nome: string) => {
    const n = simples(nome);
    return n.length > 1 ? `${n[0]} ${n.at(-1)}` : null;
  };
  const alvo = pontas(p.nome);
  const iguais = alvo ? alunas.filter((a) => pontas(a.nome) === alvo) : [];
  return iguais.length === 1 ? iguais[0]! : null;
}
