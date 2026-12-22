import { describe, expect, it } from 'vitest';
import { decidirAcesso } from './permissoes';

describe('decidirAcesso', () => {
  it('rotas públicas', () => {
    expect(decidirAcesso('/login', null)).toEqual({ tipo: 'livre' });
    expect(decidirAcesso('/gestaox', null)).toEqual({ tipo: 'livre' });
  });
  it('exige login nas áreas protegidas', () => {
    expect(decidirAcesso('/gestao', null)).toEqual({ tipo: 'login' });
    expect(decidirAcesso('/aluna/historico', null)).toEqual({ tipo: 'login' });
  });
  it('gestão é de admin e coach', () => {
    expect(decidirAcesso('/gestao/alunas', 'coach')).toEqual({ tipo: 'permitido' });
    expect(decidirAcesso('/gestao/alunas', 'admin')).toEqual({ tipo: 'permitido' });
    expect(decidirAcesso('/gestao', 'aluna')).toEqual({ tipo: 'negado', destino: '/aluna' });
  });
  it('configurações só para admin', () => {
    expect(decidirAcesso('/gestao/configuracoes/tipos', 'coach')).toEqual({ tipo: 'negado', destino: '/gestao' });
    expect(decidirAcesso('/gestao/configuracoes', 'admin')).toEqual({ tipo: 'permitido' });
  });
  it('app da aluna é só da aluna', () => {
    expect(decidirAcesso('/aluna', 'aluna')).toEqual({ tipo: 'permitido' });
    expect(decidirAcesso('/aluna/historico', 'coach', true)).toEqual({ tipo: 'permitido' });
    expect(decidirAcesso('/aluna', 'coach', false)).toEqual({ tipo: 'negado', destino: '/gestao' });
    expect(decidirAcesso('/gestao', 'coach', false)).toEqual({ tipo: 'permitido' });
  });
});
