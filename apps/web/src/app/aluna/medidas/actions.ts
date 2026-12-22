'use server';
import { revalidatePath } from 'next/cache';
import { cookies } from 'next/headers';
import { redirect } from 'next/navigation';
import { mensagemErroBanco, type EstadoForm } from '@/lib/gestao';
import { COOKIE_MEDIDAS } from '@/lib/medidas';
import { supabaseServidor, usuarioAtual } from '@/lib/supabase/server';
import { esquemaMeuPerfil, primeiroErro } from '@/lib/validacao';

export async function salvarMedidas(_: EstadoForm, form: FormData): Promise<EstadoForm> {
  const u = await usuarioAtual();
  if (!u) redirect('/login?volta=/aluna');
  const sb = await supabaseServidor();
  // O nome não está nesta tela: vai o que está no banco agora, para não desfazer uma correção da equipe.
  const { data: d, error: e1 } = await sb.from('usuarios').select('nome').eq('id', u.id).maybeSingle();
  if (e1 || !d) return { erro: 'Não consegui salvar. Tente de novo.' };
  const r = esquemaMeuPerfil.safeParse({ ...Object.fromEntries(form), nome: d.nome });
  if (!r.success) return { erro: primeiroErro(r.error) };
  if (r.data.peso_kg === null || r.data.altura_cm === null) return { erro: 'Preencha peso e altura, ou toque em "Agora não".' };
  const { error } = await sb.rpc('aluna_salvar_perfil', {
    p_nome: r.data.nome, p_altura: r.data.altura_cm, p_peso: r.data.peso_kg, p_nascimento: r.data.nascimento, p_sexo: r.data.sexo,
  });
  if (error) return { erro: mensagemErroBanco(error) };
  revalidatePath('/aluna', 'layout');
  redirect('/aluna');
}

export async function adiarMedidas() {
  (await cookies()).set(COOKIE_MEDIDAS, '1', { path: '/aluna', maxAge: 60 * 60 * 24 * 7, sameSite: 'lax', httpOnly: true });
  redirect('/aluna');
}
