'use server';
import { redirect } from 'next/navigation';
import type { Perfil } from '@slimfit/shared';
import type { EstadoForm } from '@/lib/gestao';
import { AREA_INICIAL } from '@/lib/permissoes';
import { supabaseServidor, usuarioAtual } from '@/lib/supabase/server';

export async function definirSenha(_: EstadoForm, form: FormData): Promise<EstadoForm> {
  const senha = String(form.get('senha') ?? '');
  const confirmacao = String(form.get('confirmacao') ?? '');
  if (senha.length < 8) return { erro: 'A senha precisa ter pelo menos 8 caracteres.' };
  if (senha !== confirmacao) return { erro: 'As senhas não são iguais.' };

  const sb = await supabaseServidor();
  const { error } = await sb.auth.updateUser({ password: senha });
  if (error) {
    if (error.code === 'same_password') return { erro: 'Escolha uma senha diferente da anterior.' };
    if (error.code === 'weak_password') return { erro: 'Senha fraca: misture letras e números.' };
    return { erro: 'Seu link expirou. Peça um novo na academia.' };
  }
  const u = await usuarioAtual();
  redirect(u ? AREA_INICIAL[u.perfil as Perfil] : '/login');
}
