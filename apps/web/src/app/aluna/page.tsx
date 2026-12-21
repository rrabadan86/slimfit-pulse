import { supabaseServidor, usuarioAtual } from '@/lib/supabase/server';

type Vez = { aula_id: string; estado: 'em_andamento' | 'aberta' | 'fechada'; abre_em: string | null };

/** Esqueleto do app da aluna: mostra o estado da aula da vez. A grade de pulseiras vem na fase 4. */
export default async function Aluna() {
  const u = await usuarioAtual();
  const sb = await supabaseServidor();
  const { data: salas } = await sb.from('salas').select('id').limit(1);
  const sala = salas?.[0]?.id as string | undefined;
  const { data } = sala ? await sb.rpc('aula_da_vez', { p_sala: sala }) : { data: null };
  const vez = (data as Vez[] | null)?.[0];

  let texto = 'Nenhuma aula prevista.';
  if (vez?.estado === 'em_andamento') texto = 'Aula em andamento: vincule sua pulseira.';
  if (vez?.estado === 'aberta') texto = 'Vinculação aberta para a próxima aula.';
  if (vez?.estado === 'fechada' && vez.abre_em) {
    const hora = new Date(vez.abre_em).toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit', timeZone: 'America/Sao_Paulo' });
    texto = `A vinculação abre às ${hora}.`;
  }

  return (
    <main className="mx-auto flex min-h-dvh max-w-md flex-col gap-6 px-6 py-10">
      <p className="text-xl font-bold text-rosa">slimfit</p>
      <h1 className="text-3xl font-bold">Oi{u ? `, ${u.nome.split(' ')[0]}` : ''}!</h1>
      <div className="rounded-2xl bg-superficie p-6">
        <p className="text-sm font-semibold text-suave">AULA DA VEZ</p>
        <p className="mt-2 text-lg font-semibold">{texto}</p>
      </div>
    </main>
  );
}
