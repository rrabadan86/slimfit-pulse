import 'server-only';
import { headers } from 'next/headers';
import { redirect } from 'next/navigation';
import { usuarioAtual, type UsuarioAtual } from './supabase/server';

/** Estado devolvido pelas server actions dos formulários. */
export type EstadoForm = { erro?: string; ok?: string; link?: string; celular?: string } | undefined;

/** Garante admin ou coach (a RLS no banco continua sendo a proteção real). */
export async function exigirEquipe(): Promise<UsuarioAtual> {
  const u = await usuarioAtual();
  if (!u || (u.perfil !== 'admin' && u.perfil !== 'coach')) redirect('/login');
  return u;
}

export async function exigirAdmin(): Promise<UsuarioAtual> {
  const u = await exigirEquipe();
  if (u.perfil !== 'admin') redirect('/gestao');
  return u;
}

/** Endereço público do site, para montar links de acesso. */
export async function origemDoSite(): Promise<string> {
  const fixo = process.env.NEXT_PUBLIC_SITE_URL;
  if (fixo) return fixo.replace(/\/$/, '');
  const h = await headers();
  const host = h.get('x-forwarded-host') ?? h.get('host') ?? 'localhost:3000';
  const proto = h.get('x-forwarded-proto') ?? (host.startsWith('localhost') ? 'http' : 'https');
  return `${proto}://${host}`;
}

/** Data de hoje (AAAA-MM-DD) no fuso da academia. */
export function hojeNoFuso(fuso = 'America/Sao_Paulo', ref = new Date()): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: fuso, year: 'numeric', month: '2-digit', day: '2-digit' }).format(ref);
}

/** Traduz erros comuns do Postgres/PostgREST para a gestão. */
export function mensagemErroBanco(e: { code?: string; message?: string } | null): string {
  if (!e) return 'Erro desconhecido';
  if (e.code === '23505') {
    // Mensagens próprias das funções do banco (ex.: "pulseira 43 já está com Ana") já vêm prontas.
    if (e.message && !e.message.startsWith('duplicate key')) return maiuscula(e.message);
    if (e.message?.includes('email')) return 'Já existe uma pessoa com este e-mail.';
    if (e.message?.includes('numero')) return 'Já existe uma pulseira com este número.';
    if (e.message?.includes('ble_id')) return 'Este ID Bluetooth já está em outra pulseira.';
    if (e.message?.includes('ant_id')) return 'Este ID ANT+ já está em outra pulseira.';
    if (e.message?.includes('uma_por_dona')) return 'Esta aluna já tem outro sensor próprio em uso.';
    if (e.message?.includes('nome')) return 'Já existe um cadastro com este nome.';
    return 'Registro duplicado.';
  }
  if (e.code === '42501' || e.message?.includes('row-level security')) return 'Você não tem permissão para esta alteração.';
  if (e.code === '23503') return 'Este registro está em uso e não pode ser removido.';
  return e.message ? maiuscula(e.message) : 'Erro ao gravar';
}

function maiuscula(t: string): string {
  return t.charAt(0).toUpperCase() + t.slice(1);
}
