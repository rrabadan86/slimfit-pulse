import { createHash, randomBytes } from 'node:crypto';

/** Código do link de acesso (D61): vai no endereço; o banco guarda só o resumo. */
export const novoCodigo = () => randomBytes(32).toString('base64url');
export const resumoCodigo = (codigo: string) => createHash('sha256').update(codigo).digest('hex');

export type Conferencia =
  | { situacao: 'invalido' | 'bloqueado' | 'valido' }
  | { situacao: 'errado'; restam: number }
  | { situacao: 'ok'; usuario_id: string; email: string };
