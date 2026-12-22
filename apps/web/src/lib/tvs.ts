/** A TV avisa que está ligada a cada 30 s; acima de três avisos perdidos conta como desligada (mesmo prazo do banco, D64). */
export const TV_LIGADA_MS = 90_000;

export function tvLigada(ultimaSync: string | null, agora = Date.now()): boolean {
  return ultimaSync !== null && agora - new Date(ultimaSync).getTime() < TV_LIGADA_MS;
}
