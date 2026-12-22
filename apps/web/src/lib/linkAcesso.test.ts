import { describe, expect, it } from 'vitest';
import { formatarCelular, normalizarCelular } from './celular';
import { novoCodigo, resumoCodigo } from './linkAcesso';

describe('celular', () => {
  it('aceita como as pessoas escrevem', () => {
    for (const t of ['(62) 98888-7777', '62 98888 7777', '+55 62 98888-7777', '062988887777']) expect(normalizarCelular(t)).toBe('62988887777');
    expect(normalizarCelular('(55) 98888-7777')).toBe('55988887777'); // DDD 55, do Rio Grande do Sul
  });
  it('recusa sem DDD ou incompleto', () => {
    expect(normalizarCelular('98888-7777')).toBeNull();
    expect(normalizarCelular('629888')).toBeNull();
  });
  it('mostra formatado', () => {
    expect(formatarCelular('62988887777')).toBe('(62) 98888-7777');
    expect(formatarCelular('6232221111')).toBe('(62) 3222-1111');
  });
});

describe('código do link', () => {
  it('é diferente a cada vez e só o resumo vai para o banco', () => {
    const a = novoCodigo();
    expect(a).toMatch(/^[\w-]{43}$/);
    expect(novoCodigo()).not.toBe(a);
    expect(resumoCodigo(a)).toMatch(/^[0-9a-f]{64}$/);
    expect(resumoCodigo(a)).toBe(resumoCodigo(a));
  });
});
