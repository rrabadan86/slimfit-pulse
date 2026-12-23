import { describe, expect, it } from 'vitest';
import { comRede } from './semRede';

const falha = (e: unknown) => comRede<{ erro?: string } | undefined, null>(async () => { throw e; })(undefined, null);

describe('comRede', () => {
  it('queda da internet vira mensagem', async () => {
    expect((await falha(new TypeError('Failed to fetch')))?.erro).toContain('Sem internet');
    expect((await falha(new TypeError('Load failed')))?.erro).toContain('Sem internet');
  });
  it('servidor reiniciando vira mensagem', async () => {
    expect((await falha(new Error('An unexpected response was received from the server.')))?.erro).toContain('servidor');
  });
  it('redirecionamento, versão antiga e bugs seguem o caminho normal', async () => {
    for (const e of [new Error('NEXT_REDIRECT'), new Error('Server Action "x" was not found on the server'), new TypeError('x is not a function')])
      await expect(falha(e)).rejects.toBe(e);
  });
});
