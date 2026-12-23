/** Tipos de domínio compartilhados entre web, banco e (espelhados) na TV. */

export type Perfil = 'admin' | 'coach' | 'aluna';
export type Sexo = 'F' | 'M';
export type StatusAula = 'agendada' | 'em_andamento' | 'finalizada' | 'cancelada';
export type StatusPulseira = 'ativa' | 'manutencao';
export type ZonaId = 1 | 2 | 3 | 4 | 5;

/** Pontos por minuto em cada zona (tabela própria de cada tipo de aula). */
export type PontosPorZona = Record<ZonaId, number>;

export interface TipoAula {
  id: string;
  nome: string;
  zonaAlvo: ZonaId;
  pontosPorZona: PontosPorZona;
}

/** Leitura bruta de batimento vinda de um receptor. `ts` em milissegundos. */
export interface LeituraFc {
  ts: number;
  bpm: number;
}

/** Dados da aluna necessários para os cálculos fisiológicos. */
export interface PerfilFisiologico {
  idade: number;
  pesoKg: number;
  sexo: Sexo;
  fcMax: number;
}
