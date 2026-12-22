import type { SupabaseClient } from '@supabase/supabase-js';
import { nomeAula, type AulaAluna, type EstadoVez, type PulseiraGrade } from './aluna';
import type { Falta } from './medidas';
import type { MeuTermo } from './termo';

/** Dados da tela inicial da aluna; serve ao servidor (1ª carga) e ao navegador (a cada 5 s). */
export type InfoAula = { id: string; inicio_previsto: string; duracao_min: number; tipo: string; zona_alvo: number };
export type DadosVez = {
  /** Hora do banco na leitura: diz qual de duas leituras é a mais nova. */
  em: string;
  estado: EstadoVez | null;
  abreEm: string | null;
  aula: InfoAula | null;
  proxima: InfoAula | null;
  pulseiras: PulseiraGrade[];
  ultima: AulaAluna | null;
  /** As três últimas aulas terminadas (D57). */
  ultimas: AulaAluna[];
  /** Aulas finalizadas dela desde segunda-feira. */
  semana: { aulas: number; pontos: number | string };
};
export type Inicio = { sala: string | null; termo: Omit<MeuTermo, 'texto' | 'resumo'> | null; faltam: Falta[]; vez: DadosVez };

type AulaBanco = Omit<InfoAula, 'zona_alvo'> & { zona_alvo: number | null; avulsa: boolean };
export type InicioBanco = Omit<DadosVez, 'abreEm' | 'aula' | 'proxima'> & {
  sala: string | null;
  termo: Inicio['termo'];
  faltam: Falta[] | null;
  abre_em: string | null;
  aula: AulaBanco | null;
  proxima: AulaBanco | null;
};

const infoAula = (a: AulaBanco | null): InfoAula | null =>
  a && { id: a.id, inicio_previsto: a.inicio_previsto, duracao_min: a.duracao_min, tipo: nomeAula(a.tipo, a.avulsa), zona_alvo: a.zona_alvo ?? 0 };

export function lerInicio(b: InicioBanco): Inicio {
  const aula = infoAula(b.aula);
  return {
    sala: b.sala,
    termo: b.termo,
    faltam: b.faltam ?? [],
    vez: { em: b.em, estado: aula && b.estado, abreEm: b.abre_em, aula, proxima: infoAula(b.proxima), pulseiras: b.pulseiras, ultima: b.ultima, ultimas: b.ultimas, semana: b.semana },
  };
}

/** Lê tudo o que a tela inicial precisa numa consulta só (D49). */
export async function carregarInicio(sb: SupabaseClient): Promise<Inicio> {
  const { data, error } = await sb.rpc('aluna_inicio');
  if (error || !data) throw new Error(`Não consegui carregar a tela inicial: ${error?.message ?? 'sem dados'}`);
  return lerInicio(data as InicioBanco);
}

/** Das duas leituras, a mais nova: a tela guardada pelo menu pode ser mais velha que a última vista. */
export const maisNova = (a: DadosVez, b: DadosVez | null): DadosVez => (b && Date.parse(b.em) > Date.parse(a.em) ? b : a);
