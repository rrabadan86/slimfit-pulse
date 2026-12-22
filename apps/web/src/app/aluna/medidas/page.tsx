import { redirect } from 'next/navigation';
import { motivo, type Falta } from '@/lib/medidas';
import { supabaseServidor, usuarioAtual } from '@/lib/supabase/server';
import { FormularioMedidas } from './formulario';

export const dynamic = 'force-dynamic';

const br = (v: number | string | null) => (v == null ? '' : String(Number(v)).replace('.', ','));

/** Depois do login, pede o que falta para calcular calorias e zonas (D54). */
export default async function Medidas() {
  const u = await usuarioAtual();
  if (!u) redirect('/login?volta=/aluna');
  const sb = await supabaseServidor();
  const { data: d, error } = await sb.from('usuarios').select('nome, peso_kg, altura_cm, nascimento, sexo').eq('id', u.id).maybeSingle();
  if (error || !d) throw new Error('Não consegui carregar o perfil.');
  const faltam: Falta[] = [];
  if (d.peso_kg == null) faltam.push('peso');
  if (d.altura_cm == null) faltam.push('altura');
  if (!d.nascimento) faltam.push('nascimento');
  if (!d.sexo) faltam.push('sexo');
  if (faltam.length === 0) redirect('/aluna');
  return (
    <>
      <div>
        <h1 className="text-balance text-3xl font-bold leading-tight [overflow-wrap:anywhere]">Falta pouco, {d.nome.split(' ')[0]}!</h1>
        <p className="mt-2 text-suave">{motivo(faltam)}</p>
      </div>
      <FormularioMedidas peso={br(d.peso_kg)} altura={br(d.altura_cm)} nascimento={!d.nascimento} sexo={!d.sexo} />
    </>
  );
}
