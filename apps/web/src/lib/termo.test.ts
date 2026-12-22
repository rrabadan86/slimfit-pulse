import { describe, expect, it } from 'vitest';
import { RASCUNHO_RESUMO, RASCUNHO_TEXTO, blocosDoTermo, temLacuna, termoAbreSozinho, termoBloqueia } from './termo';

describe('termo de consentimento (D45)', () => {
  it('bloqueia revogado sempre e pendente só com o bloqueio ligado', () => {
    expect(termoBloqueia({ situacao: 'revogado', exigido: false })).toBe(true);
    expect(termoBloqueia({ situacao: 'pendente', exigido: false })).toBe(false);
    expect(termoBloqueia({ situacao: 'pendente', exigido: true })).toBe(true);
    expect(termoBloqueia({ situacao: 'aceito', exigido: true })).toBe(false);
    expect(termoBloqueia({ situacao: 'sem_termo', exigido: false })).toBe(false);
    expect(termoBloqueia(null)).toBe(false);
  });
  it('abre sozinho uma vez por versão', () => {
    expect(termoAbreSozinho({ situacao: 'pendente', versao: 2 }, undefined)).toBe(true);
    expect(termoAbreSozinho({ situacao: 'pendente', versao: 2 }, '1')).toBe(true);
    expect(termoAbreSozinho({ situacao: 'pendente', versao: 2 }, '2')).toBe(false);
    expect(termoAbreSozinho({ situacao: 'revogado', versao: 2 }, undefined)).toBe(false);
    expect(termoAbreSozinho({ situacao: 'sem_termo', versao: null }, undefined)).toBe(false);
  });
  it('separa títulos, listas e parágrafos', () => {
    expect(blocosDoTermo('## A\r\num\n\n- x\n- y\ndois')).toEqual([
      { tipo: 'titulo', texto: 'A' },
      { tipo: 'paragrafo', texto: 'um' },
      { tipo: 'lista', itens: ['x', 'y'] },
      { tipo: 'paragrafo', texto: 'dois' },
    ]);
  });
  it('o rascunho ainda não pode ser publicado como está', () => {
    expect(temLacuna(RASCUNHO_TEXTO)).toBe(true);
    expect(temLacuna(RASCUNHO_RESUMO)).toBe(false);
  });
});
