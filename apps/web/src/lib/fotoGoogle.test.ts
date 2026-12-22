import { describe, expect, it } from 'vitest';
import { enderecoFoto } from './fotoGoogle';

const g = (avatar_url: unknown, provider = 'google') => [{ provider, identity_data: { avatar_url } }];

describe('foto do Google', () => {
  it('pede um tamanho maior', () => {
    expect(enderecoFoto(g('https://lh3.googleusercontent.com/a/abc=s96-c'))).toBe('https://lh3.googleusercontent.com/a/abc=s400-c');
  });
  it('só aceita o servidor do Google', () => {
    for (const ruim of ['http://lh3.googleusercontent.com/a', 'https://exemplo.com/a.jpg', 'https://googleusercontent.com.exemplo.com/a', 'nada', 5, null]) {
      expect(enderecoFoto(g(ruim))).toBeNull();
    }
    expect(enderecoFoto(g('https://lh3.googleusercontent.com/a', 'email'))).toBeNull();
    expect(enderecoFoto(undefined)).toBeNull();
  });
});
