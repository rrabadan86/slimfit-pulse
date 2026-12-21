import { describe, expect, it } from 'vitest';
import { situacaoPulseira, textoConfirmacao, textoResultado, type UsoPulseira } from './pulseiras';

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

describe('situacaoPulseira (D40)', () => {
  const uso = (extra: Partial<UsoPulseira> = {}): UsoPulseira => ({
    participacao_id: 'p', usuario_id: 'u', nome: 'Juliana', foto_url: null, aula_id: 'a',
    inicio: '2026-12-21T20:00:00Z', status: 'finalizada', finalizada_em: '2026-12-21T20:50:00Z',
    tipo: 'SlimFit', avulsa: false, sala: 'Sala', vinculada_em: '2026-12-21T19:50:00Z',
    ultimo_batimento: '2026-12-21T20:48:00Z', batimentos: 100, ...extra,
  });
  const agora = new Date('2026-12-21T22:00:00Z');

  it('aula em andamento: em uso agora', () => {
    expect(situacaoPulseira(uso({ status: 'em_andamento', finalizada_em: null }), null, agora)).toEqual({ tipo: 'em_uso', nome: 'Juliana' });
  });
  it('terminou e a TV não viu depois: conferir a devolução, com o último sinal', () => {
    expect(situacaoPulseira(uso(), '2026-12-21T20:49:00Z', agora)).toEqual({ tipo: 'conferir', nome: 'Juliana', ultimoSinal: '2026-12-21T20:49:00Z' });
    expect(situacaoPulseira(uso(), null, agora)).toEqual({ tipo: 'conferir', nome: 'Juliana', ultimoSinal: '2026-12-21T20:48:00Z' });
  });
  it('a TV viu a pulseira depois da aula: sem aviso', () => {
    expect(situacaoPulseira(uso(), '2026-12-21T21:30:00Z', agora)).toBeNull();
  });
  it('uso antigo (mais de 24 h) ou sem uso: sem aviso', () => {
    expect(situacaoPulseira(uso(), null, new Date('2026-12-23T00:00:00Z'))).toBeNull();
    expect(situacaoPulseira(undefined, null, agora)).toBeNull();
  });
});
