import { describe, expect, it } from 'vitest';
import { lembrete, motivo, pedeMedidas } from './medidas';

describe('dados que faltam', () => {
  it('espera o termo e respeita quem não autorizou', () => {
    expect(pedeMedidas(['peso'], null)).toBe(true);
    expect(pedeMedidas(['peso'], { situacao: 'aceito' })).toBe(true);
    expect(pedeMedidas(['peso'], { situacao: 'sem_termo' })).toBe(true);
    expect(pedeMedidas(['peso'], { situacao: 'pendente' })).toBe(false);
    expect(pedeMedidas(['peso'], { situacao: 'revogado' })).toBe(false);
    expect(pedeMedidas([], null)).toBe(false);
  });
  it('monta os textos', () => {
    expect(lembrete(['peso', 'altura'])).toBe('Complete seu peso e altura para as calorias saírem certas');
    expect(lembrete(['altura'])).toBe('Complete sua altura no perfil');
    expect(lembrete(['peso', 'altura', 'nascimento'])).toBe('Complete seu peso, altura e data de nascimento para suas zonas e calorias saírem certas');
    expect(motivo(['altura'])).toContain('altura');
  });
});
