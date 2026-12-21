import { redirect } from 'next/navigation';
import { AREA_INICIAL } from '@/lib/permissoes';
import { usuarioAtual } from '@/lib/supabase/server';

export default async function Inicio() {
  const u = await usuarioAtual();
  redirect(u ? AREA_INICIAL[u.perfil] : '/login');
}
