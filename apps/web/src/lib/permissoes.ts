import type { Perfil } from '@slimfit/shared';

/** Área inicial de cada perfil. */
export const AREA_INICIAL: Record<Perfil, string> = {
  admin: '/gestao',
  coach: '/gestao',
  aluna: '/aluna',
};

/** Prefixos protegidos e quem pode acessá-los. Rotas não listadas são públicas. */
const REGRAS: ReadonlyArray<{ prefixo: string; perfis: readonly Perfil[] }> = [
  // Cadastros que só o admin altera (tipos de aula, horários, pulseiras, equipe).
  { prefixo: '/gestao/configuracoes', perfis: ['admin'] },
  { prefixo: '/gestao', perfis: ['admin', 'coach'] },
  // Quem é da equipe e faz aula também usa o app da aluna (D60); ver `treina` abaixo.
  { prefixo: '/aluna', perfis: ['aluna', 'coach', 'admin'] },
];

export type Acesso = { tipo: 'livre' } | { tipo: 'login' } | { tipo: 'negado'; destino: string } | { tipo: 'permitido' };

/** Decide o acesso a `caminho` para o perfil atual (null = sem login ou sem cadastro). `treina`: faz aula com pulseira. */
export function decidirAcesso(caminho: string, perfil: Perfil | null, treina = true): Acesso {
  const regra = REGRAS.find((r) => caminho === r.prefixo || caminho.startsWith(r.prefixo + '/'));
  if (!regra) return { tipo: 'livre' };
  if (!perfil) return { tipo: 'login' };
  if (regra.perfis.includes(perfil) && (treina || regra.prefixo !== '/aluna')) return { tipo: 'permitido' };
  return { tipo: 'negado', destino: AREA_INICIAL[perfil] };
}

/** Para onde ir depois do login: só páginas daqui. O navegador lê "/\site" e "/<tab>/site" como outro endereço. */
export function caminhoInterno(volta: string): string {
  const base = 'http://aqui.invalid';
  try {
    const u = new URL(volta, base);
    return volta.startsWith('/') && u.origin === base && !u.pathname.startsWith('//') ? u.pathname + u.search + u.hash : '/';
  } catch {
    return '/';
  }
}
