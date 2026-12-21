import { describe, expect, it } from 'vitest';
import { textoConfirmacao, textoResultado } from './pulseiras';

describe('textos de exclusão de pulseiras', () => {
  it('confirmação separa apagadas e arquivadas', () => {
    expect(textoConfirmacao(1, 0)).toBe('Excluir 1 pulseira?\n\n1 será apagada de vez');
    const t = textoConfirmacao(3, 1);
    expect(t).toContain('Excluir 4 pulseiras?');
    expect(t).toContain('3 serão apagadas de vez');
    expect(t).toContain('1 será arquivada (já foi usada em aulas');
  });
  it('resultado', () => {
    expect(textoResultado(3, 1)).toBe('3 apagadas, 1 arquivada (tinha histórico).');
    expect(textoResultado(0, 2)).toBe('2 arquivadas (tinha histórico).');
    expect(textoResultado(0, 0)).toBe('Nada foi excluído.');
  });
});
