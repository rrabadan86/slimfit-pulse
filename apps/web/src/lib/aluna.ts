/** Lógica do app da aluna (D34), sem React, para testar. */

export const FUSO = 'America/Sao_Paulo';

export type EstadoVez = 'em_andamento' | 'aberta' | 'fechada';
export type EstadoPulseira = 'livre' | 'em_uso' | 'minha';
export type PulseiraGrade = { pulseira_id: string; numero: number; estado: EstadoPulseira; /** O sensor dela mesma (D66). */ propria?: boolean };

/** Uma linha de `aluna_aulas`. Numéricos chegam como número ou texto, conforme o PostgREST. */
export type AulaAluna = {
  aula_id: string;
  inicio: string;
  duracao_min: number;
  status: 'agendada' | 'em_andamento' | 'finalizada' | 'cancelada';
  tipo: string;
  zona_alvo: number;
  pulseira: number;
  pontos: number | string;
  calorias: number | string;
  min_zona: Record<string, number | string>;
  min_alvo: number | string;
  min_ativos: number | string;
  posicao: number | null;
  turma: number;
  /** Criada na hora pela TV, fora da grade (D39). */
  avulsa?: boolean;
};

/** "SlimFit" ou "SlimFit avulsa" (D39). */
export const nomeAula = (tipo: string, avulsa?: boolean | null) => (avulsa ? `${tipo} avulsa` : tipo);

export const num = (v: number | string | null | undefined) => {
  const n = typeof v === 'number' ? v : Number(v ?? 0);
  return Number.isFinite(n) ? n : 0;
};

export function hora(iso: string) {
  return new Date(iso).toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit', timeZone: FUSO });
}

/** "2026-12-21" no fuso da academia. */
export function diaLocal(d: Date) {
  return d.toLocaleDateString('en-CA', { timeZone: FUSO });
}

export function dataCurta(iso: string, agora = new Date()) {
  const d = new Date(iso);
  const hoje = diaLocal(agora);
  const ontem = diaLocal(new Date(agora.getTime() - 86_400_000));
  if (diaLocal(d) === hoje) return 'Hoje';
  if (diaLocal(d) === ontem) return 'Ontem';
  return d.toLocaleDateString('pt-BR', { weekday: 'short', day: '2-digit', month: '2-digit', timeZone: FUSO }).replace('.', '');
}

/** "12:04" para a contagem regressiva (mm:ss; com horas, h:mm:ss). Nunca negativa. */
export function contagem(ms: number) {
  const s = Math.max(0, Math.ceil(ms / 1000));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  const ss = String(s % 60).padStart(2, '0');
  return h > 0 ? `${h}:${String(m).padStart(2, '0')}:${ss}` : `${String(m).padStart(2, '0')}:${ss}`;
}

/** "começa em 6 min", "começa agora", "começou há 3 min". */
export function textoComeco(inicioIso: string, agora = new Date()) {
  const min = Math.round((new Date(inicioIso).getTime() - agora.getTime()) / 60_000);
  if (min > 0) return `começa em ${min} min`;
  if (min === 0) return 'começa agora';
  return `começou há ${-min} min`;
}

/** Posição em texto: "1º lugar". */
export const lugar = (p: number | null | undefined) => (p ? `${p}º lugar` : '—');

/** "3º de 9". Sozinha na aula, ou se alguém foi apagado e a conta não fecha, só o lugar. */
export const lugarDe = (p: number | null | undefined, turma: number) => (p && turma > 1 && p <= turma ? `${p}º de ${turma}` : lugar(p));

/** Minutos de cada zona Z1–Z5, com a fração da maior para desenhar as barras. */
export function barrasZonas(minZona: Record<string, number | string> | null | undefined) {
  const v = [1, 2, 3, 4, 5].map((z) => ({ zona: z, min: num(minZona?.[String(z)]) }));
  const maior = Math.max(1, ...v.map((x) => x.min));
  return v.map((x) => ({ ...x, fracao: x.min / maior }));
}

/** Minutos arredondados para mostrar ("12 min"; abaixo de 1, "<1 min"). */
export function minutos(v: number | string) {
  const n = num(v);
  if (n > 0 && n < 1) return '<1 min';
  return `${Math.round(n)} min`;
}

/** Segunda-feira (dia local, "AAAA-MM-DD") da semana de `iso`. */
export function segundaDaSemana(iso: string) {
  const [a, m, d] = diaLocal(new Date(iso)).split('-').map(Number) as [number, number, number];
  const dt = new Date(Date.UTC(a, m - 1, d));
  const dow = (dt.getUTCDay() + 6) % 7; // 0 = segunda
  dt.setUTCDate(dt.getUTCDate() - dow);
  return dt.toISOString().slice(0, 10);
}

export type Semana = { inicio: string; aulas: number; calorias: number; pontos: number };

/** As últimas `n` semanas (mais antiga primeiro), com zero nas semanas sem aula. Só aulas finalizadas. */
export function porSemana(aulas: AulaAluna[], n = 8, agora = new Date()): Semana[] {
  const atual = segundaDaSemana(agora.toISOString());
  const semanas: Semana[] = [];
  for (let i = n - 1; i >= 0; i--) {
    const d = new Date(`${atual}T12:00:00Z`);
    d.setUTCDate(d.getUTCDate() - 7 * i);
    semanas.push({ inicio: d.toISOString().slice(0, 10), aulas: 0, calorias: 0, pontos: 0 });
  }
  const mapa = new Map(semanas.map((s) => [s.inicio, s]));
  for (const a of aulas) {
    if (a.status !== 'finalizada') continue;
    const s = mapa.get(segundaDaSemana(a.inicio));
    if (!s) continue;
    s.aulas += 1;
    s.calorias += num(a.calorias);
    s.pontos += num(a.pontos);
  }
  return semanas;
}

/** "21/12" a partir de "2026-12-21". */
export const rotuloSemana = (inicio: string) => `${inicio.slice(8, 10)}/${inicio.slice(5, 7)}`;

/** Mensagens de erro do banco em texto para a aluna. */
export function erroVinculo(msg: string | undefined) {
  if (!msg) return 'Não deu para vincular. Tente de novo.';
  if (/já está em uso/.test(msg)) return 'Essa pulseira acabou de ser escolhida por outra aluna. Escolha outra.';
  if (/termo/.test(msg)) return 'Para usar a pulseira, leia e aceite o termo no Perfil.';
  if (/turma cheia/.test(msg)) return 'A turma está cheia.';
  if (/vinculação fechada/.test(msg)) return 'A vinculação desta aula está fechada.';
  if (/está sem sensor/.test(msg)) return 'Seu sensor não está cadastrado. Escolha de novo em Perfil → Meu sensor.';
  if (/indisponível/.test(msg)) return 'Essa pulseira não está disponível. Escolha outra.';
  return 'Não deu para vincular. Tente de novo.';
}

/** "Escolha sua pulseira a partir das 06:45" ou, em outro dia, "… amanhã, a partir das 06:45". */
export function textoAbre(abreIso: string, agora = new Date()) {
  const quando = `a partir das ${hora(abreIso)}`;
  const dia = diaDaAula(abreIso, agora);
  return dia === 'Hoje' ? `Escolha sua pulseira ${quando}` : `Escolha sua pulseira ${dia.toLowerCase()}, ${quando}`;
}

/** "Hoje", "Amanhã" ou "qua, 23/12", para aulas que ainda vão acontecer. */
export function diaDaAula(iso: string, agora = new Date()) {
  return diaLocal(new Date(iso)) === diaLocal(new Date(agora.getTime() + 86_400_000)) ? 'Amanhã' : dataCurta(iso, agora);
}

/** A contagem regressiva só ajuda perto da hora; antes disso basta o dia e o horário (D48). */
export const mostraContagem = (faltaMs: number | null): faltaMs is number => faltaMs !== null && faltaMs <= 3_600_000;

/** Aula terminada em que a pulseira não mandou nada: sem calorias, pontos nem minutos. */
export const semBatimentos = (a: Pick<AulaAluna, 'calorias' | 'pontos' | 'min_ativos'>) =>
  num(a.calorias) === 0 && num(a.pontos) === 0 && num(a.min_ativos) === 0;
