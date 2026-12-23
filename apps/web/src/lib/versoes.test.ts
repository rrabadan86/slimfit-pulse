import { describe, expect, it } from 'vitest';
import { caminhoApk, enviarApk, esquemaVersao, formatarTamanho, lerNomeApk } from './versoes';

describe('versões do app da TV', () => {
  it('lê versão e número do nome do APK', () => {
    expect(lerNomeApk('slimfit-pulse-tv-0.4.0-v8.apk')).toEqual({ versao: '0.4.0', versionCode: 8 });
    expect(lerNomeApk('slimfit-pulse-tv-1.10.2-v31-release.apk')).toEqual({ versao: '1.10.2', versionCode: 31 });
    expect(lerNomeApk('0.4.1-v9 (1).apk')).toEqual({ versao: '0.4.1', versionCode: 9 });
    expect(lerNomeApk('0.4.1-v9(2).APK')).toEqual({ versao: '0.4.1', versionCode: 9 });
    expect(lerNomeApk('app-release.apk')).toBeNull();
  });
  it('tamanho e caminho', () => {
    expect(formatarTamanho(11_511_961)).toBe('11,0 MB');
    expect(formatarTamanho(2048)).toBe('2 KB');
    expect(caminhoApk('acad', 8, '0.4.0')).toBe('acad/8-0.4.0.apk');
  });
  it('valida os dados', () => {
    const ok = { versao: '0.4.0', versionCode: 8, caminho: 'a/8-0.4.0.apk', tamanhoBytes: 10, sha256: 'a'.repeat(64) };
    expect(esquemaVersao.safeParse(ok).success).toBe(true);
    expect(esquemaVersao.safeParse({ ...ok, versao: 'nova' }).success).toBe(false);
    expect(esquemaVersao.safeParse({ ...ok, sha256: 'xyz' }).success).toBe(false);
  });
});

describe('envio do APK', () => {
  const jaExiste = { message: 'The resource already exists' };
  function loja(envios: ({ message: string } | null)[], registrada: boolean | null = false) {
    const passos: string[] = [];
    return {
      passos,
      enviar: async () => (passos.push('enviar'), envios.shift() ?? null),
      registrada: async () => (passos.push('conferir'), registrada),
      apagar: async () => (passos.push('apagar'), null),
    };
  }
  it('sem sobra, envia uma vez', async () => {
    const l = loja([null]);
    expect(await enviarApk(l)).toBeNull();
    expect(l.passos).toEqual(['enviar']);
  });
  it('troca a sobra de uma tentativa que não publicou', async () => {
    const l = loja([jaExiste, null]);
    expect(await enviarApk(l)).toBeNull();
    expect(l.passos).toEqual(['enviar', 'conferir', 'apagar', 'enviar']);
  });
  it('não apaga o arquivo de versão publicada, nem quando não dá para conferir', async () => {
    for (const r of [true, null]) {
      const l = loja([jaExiste], r);
      expect(await enviarApk(l)).toMatch(/publicada/);
      expect(l.passos).toEqual(['enviar', 'conferir']);
    }
  });
  it('outro erro aparece como veio', async () => {
    expect(await enviarApk(loja([{ message: 'Failed to fetch' }]))).toBe('Falha ao enviar: Failed to fetch');
  });
});
