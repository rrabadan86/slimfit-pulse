import Link from 'next/link';
import { redirect } from 'next/navigation';
import { CamposPessoa } from '@/components/camposPessoa';
import { FormAcao } from '@/components/formulario';
import { Voltar } from '@/components/ui';
import { urlsDasFotos } from '@/lib/fotos';
import { supabaseServidor, usuarioAtual } from '@/lib/supabase/server';
import { salvarMeuPerfil } from '../actions';
import { MinhaFoto } from './foto';

export const dynamic = 'force-dynamic';

/** A aluna muda foto, nome, altura e peso (D51). */
export default async function EditarPerfil() {
  const u = await usuarioAtual();
  if (!u) redirect('/login?volta=/aluna/perfil/editar');
  const sb = await supabaseServidor();
  const [fotos, { data: d, error }] = await Promise.all([
    urlsDasFotos([u.foto_url]),
    sb.from('usuarios').select('nome, nascimento, sexo, peso_kg, altura_cm').eq('id', u.id).maybeSingle(),
  ]);
  // Sem os dados atuais, salvar apagaria peso e altura.
  if (error || !d) throw new Error('Não consegui carregar o perfil.');
  return (
    <>
      <div>
        <Voltar href="/aluna/perfil">Perfil</Voltar>
        <h1 className="text-2xl font-bold">Editar perfil</h1>
      </div>
      <MinhaFoto nome={u.nome} url={fotos.get(u.foto_url ?? '')} />
      <section className="rounded-3xl bg-superficie p-5">
        <FormAcao acao={salvarMeuPerfil} largo manter>
          <CamposPessoa valores={d} nascimento={d.nascimento ? undefined : 'opcional'} sexo={!d.sexo} />
        </FormAcao>
        <Link href="/aluna/perfil" className="mt-2 flex min-h-11 items-center justify-center text-sm font-semibold text-suave">
          Cancelar
        </Link>
      </section>
      <p className="px-1 text-center text-sm text-suave">E-mail, data de nascimento ou FC máxima errados? Fale com a professora.</p>
    </>
  );
}
