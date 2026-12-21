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
  { prefixo: '/aluna', perfis: ['aluna'] },
];

export type Acesso = { tipo: 'livre' } | { tipo: 'login' } | { tipo: 'negado'; destino: string } | { tipo: 'permitido' };

/** Decide o acesso a `caminho` para o perfil atual (null = sem login ou sem cadastro). */
export function decidirAcesso(caminho: string, perfil: Perfil | null): Acesso {
  const regra = REGRAS.find((r) => caminho === r.prefixo || caminho.startsWith(r.prefixo + '/'));
  if (!regra) return { tipo: 'livre' };
  if (!perfil) return { tipo: 'login' };
  if (regra.perfis.includes(perfil)) return { tipo: 'permitido' };
  return { tipo: 'negado', destino: AREA_INICIAL[perfil] };
}
