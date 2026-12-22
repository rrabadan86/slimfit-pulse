import { describe, expect, it } from 'vitest';
import { buscarNome } from './busca';

const l = ['Ana Paula Souza', 'Bruna Corrêa', 'Júlia Maria Anjos', 'Mariana Lima'].map((nome) => ({ nome }));
const acha = (t: string) => buscarNome(l, t).map((x) => x.nome);

describe('busca por nome', () => {
  it('ignora acentos e maiúsculas', () => {
    expect(acha('CORREA')).toEqual(['Bruna Corrêa']);
    expect(acha('julia')).toEqual(['Júlia Maria Anjos']);
  });
  it('procura no começo de qualquer palavra, com o primeiro nome na frente', () => {
    expect(acha('an')).toEqual(['Ana Paula Souza', 'Júlia Maria Anjos']);
    expect(acha('ana s')).toEqual(['Ana Paula Souza']);
    expect(acha('souza ana')).toEqual(['Ana Paula Souza']);
  });
  it('vazio mostra todas; sem resultado, nenhuma', () => {
    expect(acha('  ')).toHaveLength(4);
    expect(acha('xyz')).toEqual([]);
  });
});
