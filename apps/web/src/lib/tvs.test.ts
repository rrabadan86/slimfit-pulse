import { describe, expect, it } from 'vitest';
import { tvLigada } from './tvs';
import { esquemaTv } from './validacao';

describe('TVs da sala', () => {
  it('ligada só com aviso nos últimos 90 s', () => {
    const agora = Date.parse('2026-12-22T21:00:00Z');
    expect(tvLigada('2026-12-22T20:58:40Z', agora)).toBe(true);
    expect(tvLigada('2026-12-22T20:58:20Z', agora)).toBe(false);
    expect(tvLigada(null, agora)).toBe(false);
  });

  it('exige nome, sala e modo', () => {
    const tv = { nome: ' TV da recepção ', sala_id: '00000000-0000-0000-0000-0000000005a1', modo: 'espelho' };
    expect(esquemaTv.parse(tv).nome).toBe('TV da recepção');
    expect(esquemaTv.safeParse({ ...tv, modo: 'outra' }).success).toBe(false);
    expect(esquemaTv.safeParse({ ...tv, nome: ' ' }).success).toBe(false);
  });
});
