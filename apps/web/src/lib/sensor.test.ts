import { describe, expect, it } from 'vitest';
import { erroSensor, nomesDosSensores, ouvindoAgora } from './sensor';

describe('meu sensor', () => {
  it('só mostra o fim do ID quando o nome se repete', () => {
    const n = nomesDosSensores([
      { id: 'a', nome: 'Polar H10', fim: '2A1C' },
      { id: 'b', nome: 'HRM', fim: '0001' },
      { id: 'c', nome: 'HRM', fim: '0002' },
    ]);
    expect(n.map((x) => x.detalhe)).toEqual([null, 'ID termina em 0001', 'ID termina em 0002']);
  });

  it('ouvindo agora só com sinal recente', () => {
    const s = { numero: 100, nome: 'H10', bateria: null, em_aula: false };
    const agora = Date.parse('2026-12-23T12:00:00Z');
    expect(ouvindoAgora({ ...s, visto_em: '2026-12-23T11:59:00Z' }, agora)).toBe(true);
    expect(ouvindoAgora({ ...s, visto_em: '2026-12-23T11:50:00Z' }, agora)).toBe(false);
    expect(ouvindoAgora({ ...s, visto_em: null }, agora)).toBe(false);
  });

  it('traduz os erros do banco', () => {
    expect(erroSensor('a TV não está mais ouvindo este sensor')).toContain('escolha de novo');
    expect(erroSensor('este sensor já é o número 104')).toContain('já está cadastrado');
    expect(erroSensor('o sensor está numa aula: troque a pulseira ou espere terminar')).toContain('numa aula');
    expect(erroSensor(undefined)).toBe('Não deu certo. Tente de novo.');
  });
});
