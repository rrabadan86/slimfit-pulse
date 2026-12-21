import { describe, expect, it } from 'vitest';
import { esquemaGrade, esquemaPessoa, esquemaPulseira, esquemaTipoAula, normalizarBleId, pontosParaBanco, textoDias } from './validacao';

describe('normalizarBleId', () => {
  it('aceita formatos comuns', () => {
    expect(normalizarBleId('c4:8a:1f:00:00:01')).toBe('C4:8A:1F:00:00:01');
    expect(normalizarBleId('C4-8A-1F-00-00-01')).toBe('C4:8A:1F:00:00:01');
    expect(normalizarBleId(' c48a1f000001 ')).toBe('C4:8A:1F:00:00:01');
  });
  it('recusa o que não é MAC', () => {
    expect(normalizarBleId('C4:8A:1F')).toBeNull();
    expect(normalizarBleId('ZZ:8A:1F:00:00:01')).toBeNull();
  });
});

describe('esquemaPessoa', () => {
  const base = { nome: 'Ana Exemplo', perfil: 'aluna', ativo: 'on' };
  it('campos vazios viram null e e-mail vai para minúsculas', () => {
    const p = esquemaPessoa.parse({ ...base, email: 'Ana@Exemplo.Test', nascimento: '', peso_kg: '', sexo: '' });
    expect(p).toMatchObject({ email: 'ana@exemplo.test', nascimento: null, peso_kg: null, sexo: null, ativo: true });
  });
  it('valida limites do banco', () => {
    expect(esquemaPessoa.safeParse({ ...base, peso_kg: '10' }).success).toBe(false);
    expect(esquemaPessoa.safeParse({ ...base, fc_max_manual: '250' }).success).toBe(false);
    expect(esquemaPessoa.safeParse({ ...base, nascimento: '2999-01-01' }).success).toBe(false);
    expect(esquemaPessoa.safeParse({ ...base, email: 'sem-arroba' }).success).toBe(false);
  });
  it('checkbox desmarcado = inativo', () => {
    expect(esquemaPessoa.parse({ nome: 'Ana Exemplo' }).ativo).toBe(false);
  });
});

describe('esquemaTipoAula', () => {
  it('monta o mapa de pontos do banco', () => {
    const t = esquemaTipoAula.parse({ nome: 'SlimFit', zona_alvo: '4', p1: '0', p2: '1', p3: '2', p4: '3', p5: '4' });
    expect(pontosParaBanco(t)).toEqual({ '1': 0, '2': 1, '3': 2, '4': 3, '5': 4 });
  });
});

describe('esquemaGrade', () => {
  const base = {
    tipo_aula_id: '00000000-0000-0000-0000-0000000071a1',
    sala_id: '00000000-0000-0000-0000-0000000005a1',
    hora_inicio: '06:00', duracao_min: '50', vagas: '9', ativa: 'on',
  };
  it('ordena e remove dias repetidos', () => {
    expect(esquemaGrade.parse({ ...base, dias_semana: ['5', '1', '3', '1'] }).dias_semana).toEqual([1, 3, 5]);
  });
  it('exige ao menos um dia e horário válido', () => {
    expect(esquemaGrade.safeParse({ ...base, dias_semana: [] }).success).toBe(false);
    expect(esquemaGrade.safeParse({ ...base, dias_semana: ['1'], hora_inicio: '25:00' }).success).toBe(false);
  });
  it('texto dos dias', () => {
    expect(textoDias([1, 2, 3, 4, 5])).toBe('Seg a Sex');
    expect(textoDias([5, 1, 3])).toBe('Seg, Qua, Sex');
    expect(textoDias([0, 1, 2, 3, 4, 5, 6])).toBe('Todos os dias');
  });
});

describe('esquemaPulseira', () => {
  it('normaliza o ID Bluetooth', () => {
    const p = esquemaPulseira.parse({ numero: '50', modelo: 'Coospo HW9', ble_id: 'c4-8a-1f-00-00-50', ant_id: '', status: 'ativa' });
    expect(p).toMatchObject({ ble_id: 'C4:8A:1F:00:00:50', ant_id: null });
  });
  it('recusa ID Bluetooth inválido', () => {
    expect(esquemaPulseira.safeParse({ numero: '50', modelo: 'HW9', ble_id: 'abc', status: 'ativa' }).success).toBe(false);
  });
});
