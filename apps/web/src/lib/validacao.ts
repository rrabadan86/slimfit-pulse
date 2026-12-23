import { z } from 'zod';
import { normalizarCelular } from './celular';

/**
 * Validações dos formulários da gestão. Espelham as restrições do banco
 * (supabase/migrations) para dar mensagens claras antes de gravar.
 */

/** Campo ausente ou vazio vira null. */
const opcional = <T extends z.ZodType>(s: T) =>
  z.preprocess((v) => (v === undefined || (typeof v === 'string' && v.trim() === '') ? null : v), s.nullable());

const numero = (min: number, max: number, rotulo: string) =>
  z.coerce
    .number({ message: `${rotulo} inválido` })
    .min(min, `${rotulo} deve ser no mínimo ${min}`)
    .max(max, `${rotulo} deve ser no máximo ${max}`);

const data = z.string().regex(/^\d{4}-\d{2}-\d{2}$/, 'Data inválida');

/** Mínimo de 5 anos: pega o ano digitado errado. O banco usa a mesma regra (`app.nascimento_valido`). */
const nascimento = data.refine((d) => {
  const limite = new Date();
  limite.setUTCFullYear(limite.getUTCFullYear() - 5);
  return Number(d.slice(0, 4)) > 1920 && new Date(d) <= limite;
}, 'Confira o ano da data de nascimento');

/** Dia escolhido para cancelar as aulas (D81). */
export const esquemaDia = z.string({ message: 'Escolha o dia' }).pipe(z.iso.date('Escolha o dia'));

export const PERFIS = ['aluna', 'coach', 'admin'] as const;

const marcado = z.preprocess((v) => v === 'on' || v === 'true' || v === true, z.boolean());

export const esquemaPessoa = z.object({
  nome: z.string().trim().min(2, 'Informe o nome completo').max(120),
  email: opcional(z.string().trim().toLowerCase().email('E-mail inválido')),
  celular: opcional(
    z.string().transform((v, ctx) => normalizarCelular(v) ?? (ctx.addIssue({ code: 'custom', message: 'Celular inválido: use DDD e número, como (62) 98888-7777' }), z.NEVER)),
  ),
  perfil: z.enum(PERFIS).default('aluna'),
  nascimento: opcional(nascimento),
  sexo: opcional(z.enum(['F', 'M'], { message: 'Escolha o sexo' })),
  peso_kg: opcional(numero(20, 300, 'Peso')),
  altura_cm: opcional(numero(100, 250, 'Altura')),
  fc_max_manual: opcional(numero(100, 240, 'FC máxima')),
  /** Vai para limites_bpm, que só a equipe lê (D83). */
  fc_limite: opcional(numero(80, 220, 'Limite de bpm')),
  evo_id: opcional(z.string().trim().max(40)),
  ativo: marcado,
  treina: marcado,
});
export type Pessoa = z.infer<typeof esquemaPessoa>;

export const esquemaTv = z.object({
  nome: z.string().trim().min(2, 'Informe o nome da TV').max(60, 'Nome muito longo'),
  sala_id: z.guid('Escolha a sala'),
  modo: z.enum(['principal', 'espelho'], { message: 'Escolha se ela é principal ou espelho' }),
});

/** "61,5" → "61.5": no celular o teclado brasileiro escreve vírgula. */
const comVirgula = (v: unknown) => (typeof v === 'string' ? v.trim().replace(',', '.') : v);

/** Peso e altura digitados pela aluna. Altura aceita 165 ou 1,65. */
const medidas = {
  altura_cm: z.preprocess((v) => {
    const t = comVirgula(v);
    const n = Number(t);
    return t !== '' && n > 0 && n < 3 ? Math.round(n * 1000) / 10 : t;
  }, opcional(numero(100, 250, 'Altura'))),
  peso_kg: z.preprocess(comVirgula, opcional(numero(20, 300, 'Peso'))),
};
const sexo = opcional(z.enum(['F', 'M'], { message: 'Escolha o sexo' }));
const nomeProprio = z.string().trim().min(2, 'Informe o seu nome').max(120, 'Nome muito longo');

/** O que a aluna muda no próprio perfil (D51). */
export const esquemaMeuPerfil = z.object({ nome: nomeProprio, ...medidas, nascimento: opcional(nascimento), sexo });

/** Pedido de acesso de quem entrou com Google sem ter cadastro (D52). */
export const esquemaPedido = z.object({
  nome: nomeProprio,
  ...medidas,
  nascimento: z.preprocess((v) => v || undefined, z.string({ message: 'Informe a data de nascimento' }).pipe(nascimento)),
  sexo,
});

export const esquemaTipoAula = z.object({
  nome: z.string().trim().min(2, 'Informe o nome').max(60),
  zona_alvo: z.coerce.number().int().min(1).max(5),
  p1: numero(0, 100, 'Pontos Z1'),
  p2: numero(0, 100, 'Pontos Z2'),
  p3: numero(0, 100, 'Pontos Z3'),
  p4: numero(0, 100, 'Pontos Z4'),
  p5: numero(0, 100, 'Pontos Z5'),
});

/** Formato gravado no banco: {"1": n, ..., "5": n}. */
export function pontosParaBanco(t: z.infer<typeof esquemaTipoAula>): Record<'1' | '2' | '3' | '4' | '5', number> {
  return { '1': t.p1, '2': t.p2, '3': t.p3, '4': t.p4, '5': t.p5 };
}

export const DIAS = ['Dom', 'Seg', 'Ter', 'Qua', 'Qui', 'Sex', 'Sáb'] as const;

export const esquemaGrade = z.object({
  tipo_aula_id: z.guid('Escolha o tipo de aula'),
  sala_id: z.guid('Escolha a sala'),
  dias_semana: z
    .array(z.coerce.number().int().min(0).max(6))
    .min(1, 'Escolha pelo menos um dia')
    .transform((d) => [...new Set(d)].sort()),
  hora_inicio: z.string().regex(/^([01]\d|2[0-3]):[0-5]\d$/, 'Horário inválido (use HH:MM)'),
  duracao_min: z.coerce.number().int().min(10, 'Duração mínima de 10 min').max(240),
  vagas: z.coerce.number().int().min(1).max(50, 'No máximo 50 vagas'),
  ativa: z.preprocess((v) => v === 'on' || v === 'true' || v === true, z.boolean()),
});

/** "Seg, Qua, Sex" a partir de [1, 3, 5]. */
export function textoDias(dias: readonly number[]): string {
  const d = [...dias].sort();
  if (d.length === 7) return 'Todos os dias';
  if (d.join() === '1,2,3,4,5') return 'Seg a Sex';
  return d.map((i) => DIAS[i]).join(', ');
}

/**
 * Normaliza o ID Bluetooth como o Android mostra: AA:BB:CC:DD:EE:FF.
 * Aceita minúsculas, hífens ou sem separador. Retorna null se não for um MAC.
 */
export function normalizarBleId(v: string): string | null {
  const hex = v.trim().toUpperCase().replace(/[^0-9A-F]/g, '');
  if (hex.length !== 12 || /[^0-9A-F:\-\s]/i.test(v.trim())) return null;
  return hex.match(/.{2}/g)!.join(':');
}

export const esquemaPulseira = z.object({
  numero: z.coerce.number().int().min(1, 'Número inválido').max(999),
  modelo: z.string().trim().min(2, 'Informe o modelo').max(60),
  ble_id: opcional(
    z.string().transform((v, ctx) => {
      const n = normalizarBleId(v);
      if (!n) {
        ctx.addIssue({ code: 'custom', message: 'ID Bluetooth deve ter o formato AA:BB:CC:DD:EE:FF' });
        return z.NEVER;
      }
      return n;
    }),
  ),
  ant_id: opcional(numero(0, 1048575, 'ID ANT+')),
  status: z.enum(['ativa', 'manutencao']),
});

/** Primeira mensagem de erro, para mostrar no formulário. */
export function primeiroErro(e: z.ZodError): string {
  return e.issues[0]?.message ?? 'Dados inválidos';
}
