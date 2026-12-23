import { beforeEach, describe, expect, it, vi } from 'vitest';

const eu = { id: 'coach', academia_id: 'a1', perfil: 'coach', treina: true, nome: 'Professora', foto_url: null };
const mudarLogin = vi.fn(async () => ({ error: null as { message: string } | null }));
let antes: { email: string; auth_user_id: string; perfil: string };
let gravou: { id: string }[];
const gravados: unknown[] = [];
const limites: unknown[] = [];

vi.mock('next/cache', () => ({ revalidatePath: vi.fn() }));
vi.mock('next/navigation', () => ({ redirect: vi.fn() }));
vi.mock('@/lib/supabase/memoria', () => ({ esquecerUsuarios: vi.fn() }));
vi.mock('@/lib/gestao', () => ({ exigirEquipe: async () => eu, exigirAdmin: async () => eu, origemDoSite: vi.fn(), mensagemErroBanco: () => 'erro' }));
vi.mock('@/lib/supabase/admin', () => ({ temChaveServico: () => true, supabaseAdmin: () => ({ auth: { admin: { updateUserById: mudarLogin } } }) }));
vi.mock('@/lib/exclusaoRotina', () => ({ limparRestos: vi.fn() }));
vi.mock('@/lib/supabase/server', () => ({
  supabaseServidor: async () => ({
    from: () => ({
      upsert: async (d: unknown) => (limites.push(d), { error: null }),
      delete: () => ({ eq: async (_: string, id: string) => (limites.push(`tirou ${id}`), { error: null }) }),
      select: () => ({ eq: () => ({ maybeSingle: async () => ({ data: antes }) }) }),
      update: (d: unknown) => ({
        eq: () => {
          gravados.push(d);
          return { select: async () => ({ data: gravou, error: null }) };
        },
      }),
    }),
  }),
}));

const { salvarPessoa } = await import('./actions');
const form = () => {
  const f = new FormData();
  f.set('nome', 'Nome Exemplo');
  f.set('email', 'novo@exemplo.test');
  f.set('ativo', 'on');
  return f;
};

describe('salvarPessoa', () => {
  beforeEach(() => {
    antes = { email: 'antigo@exemplo.test', auth_user_id: 'login', perfil: 'aluna' };
    gravou = [{ id: 'x' }];
    eu.perfil = 'coach';
    gravados.length = 0;
    limites.length = 0;
    mudarLogin.mockClear();
    mudarLogin.mockResolvedValue({ error: null });
  });
  it('a professora muda o e-mail de login da aluna', async () => {
    expect(await salvarPessoa('x', undefined, form())).toEqual({ ok: 'Salvo.' });
    expect(mudarLogin).toHaveBeenCalledOnce();
  });
  it('a professora não toca no login do admin (D74)', async () => {
    antes.perfil = 'admin';
    expect((await salvarPessoa('x', undefined, form()))?.erro).toBeTruthy();
    expect(mudarLogin).not.toHaveBeenCalled();
  });
  it('ninguém desativa o próprio cadastro (D80)', async () => {
    eu.perfil = 'admin';
    antes.perfil = 'admin';
    const f = form();
    f.set('perfil', 'admin');
    f.delete('ativo');
    expect((await salvarPessoa('coach', undefined, f))?.erro).toContain('desativar');
    expect(gravados).toEqual([]);
    expect(await salvarPessoa('outra', undefined, f)).toEqual({ ok: 'Salvo.' });
  });
  it('se o banco não gravou nada, o login não muda', async () => {
    gravou = [];
    expect((await salvarPessoa('x', undefined, form()))?.erro).toBeTruthy();
    expect(mudarLogin).not.toHaveBeenCalled();
  });
  it('o limite de bpm vai para a tabela da equipe, não para o cadastro (D83)', async () => {
    const f = form();
    f.set('fc_limite', '140');
    expect(await salvarPessoa('x', undefined, f)).toEqual({ ok: 'Salvo.' });
    expect(limites).toEqual([{ usuario_id: 'x', bpm: 140, registrado_por: 'coach' }]);
    expect(gravados[0]).not.toHaveProperty('fc_limite');
    f.set('fc_limite', '');
    await salvarPessoa('x', undefined, f);
    expect(limites.at(-1)).toBe('tirou x');
  });
  it('se o login não mudou, o cadastro volta ao e-mail antigo', async () => {
    mudarLogin.mockResolvedValue({ error: { message: 'x' } });
    expect((await salvarPessoa('x', undefined, form()))?.erro).toBeTruthy();
    expect(gravados.at(-1)).toEqual({ email: 'antigo@exemplo.test' });
  });
});
