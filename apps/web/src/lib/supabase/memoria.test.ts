import { beforeEach, describe, expect, it, vi } from 'vitest';
import { esquecerUsuarios, lembrarUsuario, type UsuarioAtual } from './memoria';

const ana: UsuarioAtual = { id: '1', academia_id: 'a', perfil: 'aluna', treina: true, nome: 'Ana Exemplo', foto_url: null };

describe('cadastro guardado no servidor', () => {
  beforeEach(esquecerUsuarios);
  it('busca uma vez, por login, e de novo depois de 5 minutos', async () => {
    const buscar = vi.fn(async () => ana);
    await lembrarUsuario('x', buscar, 0);
    expect(await lembrarUsuario('x', buscar, 299_000)).toEqual(ana);
    expect(buscar).toHaveBeenCalledTimes(1);
    await lembrarUsuario('y', buscar, 1000);
    expect(buscar).toHaveBeenCalledTimes(2);
    await lembrarUsuario('x', buscar, 301_000);
    expect(buscar).toHaveBeenCalledTimes(3);
  });
  it('não guarda "sem cadastro" e esquece quando mandam', async () => {
    const buscar = vi.fn(async (): Promise<UsuarioAtual | null> => null);
    expect(await lembrarUsuario('x', buscar, 0)).toBeNull();
    buscar.mockResolvedValue(ana);
    expect(await lembrarUsuario('x', buscar, 1)).toEqual(ana);
    esquecerUsuarios();
    buscar.mockResolvedValue({ ...ana, perfil: 'coach' });
    expect((await lembrarUsuario('x', buscar, 2))?.perfil).toBe('coach');
  });
});
