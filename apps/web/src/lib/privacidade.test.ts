import { describe, expect, it } from 'vitest';
import { DADOS_ACADEMIA, textoPrivacidade } from './privacidade';

describe('política de privacidade', () => {
  it('marca o que falta e some com a marca quando preenchido', () => {
    const vazios = { razaoSocial: null, cnpj: null, endereco: null, contato: null, prazo: null, paisServidor: null };
    expect(textoPrivacidade(vazios).match(/\[a preencher/g)).toHaveLength(7);
    const cheio = Object.fromEntries(Object.keys(DADOS_ACADEMIA).map((k) => [k, 'x'])) as typeof DADOS_ACADEMIA;
    expect(textoPrivacidade(cheio)).not.toContain('[a preencher');
  });
});
