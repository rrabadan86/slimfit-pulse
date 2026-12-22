import { describe, expect, it } from 'vitest';
import { cadastroParecido } from './pedidos';

const alunas = [
  { id: '1', nome: 'Júlia Maria Souza', email: null },
  { id: '2', nome: 'Carla Lima', email: 'carla@x.test' },
  { id: '3', nome: 'Rita Dias', email: null },
  { id: '4', nome: 'Rita Alves Dias', email: null },
];
const quem = (nome: string, email = 'z@x.test') => cadastroParecido({ nome, email }, alunas)?.id;

describe('cadastro parecido com o pedido', () => {
  it('casa por e-mail ou por primeiro e último nome', () => {
    expect(quem('Outra Pessoa', 'carla@x.test')).toBe('2');
    expect(quem('julia souza')).toBe('1');
  });
  it('na dúvida, não sugere', () => {
    expect(quem('Rita Dias')).toBeUndefined();
    expect(quem('Carla')).toBeUndefined();
    expect(quem('Carla Souza')).toBeUndefined();
  });
});
