import { describe, expect, it } from 'vitest';
import { lerSinal } from './sinal';

describe('sinal da pulseira', () => {
  it('aula de TV antiga não tem dado', () => expect(lerSinal(null)).toBeNull());
  it('sem nenhum sinal', () => expect(lerSinal({ com: 0, sem: 0, quedas: 0 })).toMatchObject({ pct: null, nivel: 'ruim' }));
  it('perfeita', () => expect(lerSinal({ com: 3000, sem: 0, quedas: 0, rssi: -60 })).toEqual({ pct: 100, nivel: 'bom', detalhe: 'nenhuma queda · sinal forte (-60 dBm)' }));
  it('com quedas e parada antes do fim', () =>
    expect(lerSinal({ com: 2400, sem: 600, est: 40, quedas: 6, fim: 300, rssi: -86 })).toEqual({
      pct: 80,
      nivel: 'ruim',
      detalhe: '6 quedas · 10 min sem sinal (40 s completados por estimativa) · parou 5 min antes do fim · sinal fraco (-86 dBm)',
    }));
  it('não arredonda queda para 100%', () => expect(lerSinal({ com: 3000, sem: 5, quedas: 1 })).toMatchObject({ pct: 99, detalhe: '1 queda · 5 s sem sinal' }));
});
