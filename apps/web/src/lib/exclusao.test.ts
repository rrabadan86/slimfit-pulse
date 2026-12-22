import { describe, expect, it } from 'vitest';
import { dataExclusao, fotosParaApagar, quandoApaga } from './exclusao';

describe('exclusão automática', () => {
  const saiu = '2026-12-22T15:00:00Z';
  it('conta 30 dias', () => {
    expect(dataExclusao(saiu)).toBe('21/01/2027');
    expect(quandoApaga(saiu, new Date('2026-12-22T15:01:00Z'))).toBe('em 30 dias');
    expect(quandoApaga(saiu, new Date('2027-01-20T16:00:00Z'))).toBe('em 1 dia');
    expect(quandoApaga(saiu, new Date('2027-01-21T16:00:00Z'))).toBe('nas próximas horas');
  });
  it('escolhe só as fotos dela, de antes da exclusão', () => {
    const ate = '2027-01-21T16:00:00Z';
    expect(fotosParaApagar(['u1-100.jpg', 'u1-200.png', 'u10-100.jpg', 'u2-100.jpg', `u1-${Date.parse(ate) + 1}.jpg`, 'u1-x.jpg'], 'u1', ate)).toEqual(['u1-100.jpg', 'u1-200.png']);
  });
});
