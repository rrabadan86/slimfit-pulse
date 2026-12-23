import { describe, expect, it } from 'vitest';
import { acabandoEm } from './calendario';

describe('acabandoEm (D81)', () => {
  it('com folga não avisa', () => expect(acabandoEm('2027-01-15', '2026-12-23')).toBeNull());
  it('avisa nos últimos 14 dias, virando o ano', () => expect(acabandoEm('2027-01-05', '2026-12-28')).toContain('05/01'));
  it('no último dia ainda avisa como acabando', () => expect(acabandoEm('2027-01-05', '2027-01-05')).toContain('05/01'));
  it('acabou ou nunca foi gerado', () => {
    expect(acabandoEm('2027-01-04', '2027-01-05')).toContain('acabaram');
    expect(acabandoEm(null, '2027-01-05')).toContain('acabaram');
  });
});
