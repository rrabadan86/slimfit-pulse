import Link from 'next/link';
import { redirect } from 'next/navigation';
import type { DadosSensor } from '@/lib/sensor';
import { supabaseServidor, usuarioAtual } from '@/lib/supabase/server';
import { EscolherSensor } from './escolher';

export const dynamic = 'force-dynamic';

/** Cadastro do sensor próprio (D66): feito uma vez, no studio, com a TV ligada. */
export default async function PaginaSensor() {
  const u = await usuarioAtual();
  if (!u) redirect('/login?volta=/aluna/perfil/sensor');
  const { data, error } = await (await supabaseServidor()).rpc('aluna_sensor');
  if (error) throw new Error('Não consegui carregar o sensor.');
  return (
    <>
      <div>
        <Link href="/aluna/perfil" className="flex min-h-11 w-fit items-center text-sm font-semibold text-suave">← Perfil</Link>
        <h1 className="text-2xl font-bold">Meu sensor</h1>
      </div>
      <EscolherSensor inicial={data as DadosSensor} />
    </>
  );
}
