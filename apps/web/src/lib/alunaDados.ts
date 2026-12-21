import type { SupabaseClient } from '@supabase/supabase-js';
import { nomeAula, type AulaAluna, type EstadoVez, type PulseiraGrade } from './aluna';

/** Dados da tela inicial da aluna; serve ao servidor (1ª carga) e ao navegador (a cada 5 s). */
export type InfoAula = { id: string; inicio_previsto: string; duracao_min: number; tipo: string; zona_alvo: number };
export type DadosVez = {
  estado: EstadoVez | null;
  abreEm: string | null;
  aula: InfoAula | null;
  proxima: InfoAula | null;
  pulseiras: PulseiraGrade[];
  ultima: AulaAluna | null;
};

async function infoAula(sb: SupabaseClient, id: string | null): Promise<InfoAula | null> {
  if (!id) return null;
  const { data } = await sb.from('aulas').select('id, grade_id, inicio_previsto, duracao_min, tipos_aula(nome, zona_alvo)').eq('id', id).maybeSingle();
  if (!data) return null;
  const t = (Array.isArray(data.tipos_aula) ? data.tipos_aula[0] : data.tipos_aula) as { nome: string; zona_alvo: number } | null;
  return { id: data.id, inicio_previsto: data.inicio_previsto, duracao_min: data.duracao_min, tipo: nomeAula(t?.nome ?? 'Aula', data.grade_id === null), zona_alvo: t?.zona_alvo ?? 0 };
}

/** Lê tudo o que a tela inicial precisa. Roda a cada 5 s. */
export async function carregarVez(sb: SupabaseClient, salaId: string): Promise<DadosVez> {
  const [{ data: vezes }, { data: ultimas }] = await Promise.all([
    sb.rpc('aula_da_vez', { p_sala: salaId }),
    sb.rpc('aluna_aulas', { p_aula: null, p_limite: 1 }),
  ]);
  const vez = (vezes as { aula_id: string; estado: EstadoVez; abre_em: string | null; proxima_id: string | null }[] | null)?.[0];
  const ultima = ((ultimas as AulaAluna[] | null)?.[0] ?? null);
  if (!vez) return { estado: null, abreEm: null, aula: null, proxima: null, pulseiras: [], ultima };
  const [aula, proxima, pulseiras] = await Promise.all([
    infoAula(sb, vez.aula_id),
    infoAula(sb, vez.proxima_id),
    vez.estado === 'fechada'
      ? Promise.resolve([] as PulseiraGrade[])
      : sb.rpc('pulseiras_da_aula', { p_aula: vez.aula_id }).then((r) => (r.data as PulseiraGrade[] | null) ?? []),
  ]);
  return { estado: vez.estado, abreEm: vez.abre_em, aula, proxima, pulseiras, ultima };
}

