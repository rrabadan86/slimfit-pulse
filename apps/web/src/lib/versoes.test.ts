import { describe, expect, it } from 'vitest';
import { caminhoApk, esquemaVersao, formatarTamanho, lerNomeApk } from './versoes';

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
