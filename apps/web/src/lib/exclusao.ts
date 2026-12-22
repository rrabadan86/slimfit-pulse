/** Prazo da exclusão automática (D55); o banco usa os mesmos 30 dias em `servico_exclusoes`. Sem React, para testar. */
export const PRAZO_DIAS = 30;
/** Nos últimos dias, o Início da gestão avisa. */
export const AVISO_DIAS = 7;

const DIA_MS = 86_400_000;
const DATA = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeZone: 'America/Sao_Paulo' });

export const dataExclusao = (inativaDesde: string) => DATA.format(new Date(Date.parse(inativaDesde) + PRAZO_DIAS * DIA_MS));

export const diasParaApagar = (inativaDesde: string, agora = new Date()) =>
  Math.max(0, Math.ceil((Date.parse(inativaDesde) + PRAZO_DIAS * DIA_MS - agora.getTime()) / DIA_MS));

/** "em 12 dias", "em 1 dia" ou "nas próximas horas" (a rotina roda uma vez por dia). */
export function quandoApaga(inativaDesde: string, agora = new Date()) {
  const d = diasParaApagar(inativaDesde, agora);
  return d === 0 ? 'nas próximas horas' : `em ${d} ${d === 1 ? 'dia' : 'dias'}`;
}

/** Inativas desde antes desta data estão nos últimos dias do prazo. */
export const limiteAviso = (agora = new Date()) => new Date(agora.getTime() - (PRAZO_DIAS - AVISO_DIAS) * DIA_MS).toISOString();

/** Fotos de uma pessoa entre os arquivos da academia: `<usuária>-<carimbo>.ext`, só as de antes da exclusão. */
export const fotosParaApagar = (nomes: string[], usuario: string, ate: string) =>
  nomes.filter((n) => {
    const m = n.startsWith(`${usuario}-`) ? /^(\d+)\.\w+$/.exec(n.slice(usuario.length + 1)) : null;
    return m !== null && Number(m[1]) <= Date.parse(ate);
  });
