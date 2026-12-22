import { cookies } from 'next/headers';
import Link from 'next/link';
import { redirect } from 'next/navigation';
import { supabaseServidor } from '@/lib/supabase/server';
import { carregarVez, type DadosVez } from '@/lib/alunaDados';
import { meuTermo } from '@/lib/meuTermo';
import { COOKIE_DEPOIS, termoAbreSozinho, termoBloqueia, type MeuTermo } from '@/lib/termo';
import { Vinculacao } from './vinculacao';

export const dynamic = 'force-dynamic';

/** Início do app da aluna: aula da vez, vinculação da pulseira e o resumo de hoje (D34). */
export default async function Aluna() {
  const [sb, termo, biscoitos] = await Promise.all([supabaseServidor(), meuTermo(), cookies()]);
  if (termoAbreSozinho(termo, biscoitos.get(COOKIE_DEPOIS)?.value)) redirect('/aluna/termo');
  const { data: salas } = await sb.from('salas').select('id').order('criado_em').limit(1);
  const sala = salas?.[0]?.id as string | undefined;
  if (!sala) {
    return <p className="rounded-3xl bg-superficie p-6 text-suave">A academia ainda não tem sala cadastrada.</p>;
  }
  const inicial: DadosVez = await carregarVez(sb, sala);
  const bloqueio = termo && termoBloqueia(termo) ? <SemPulseira termo={termo} /> : null;
  return (
    <>
      {!bloqueio && termo?.situacao === 'pendente' && (
        <Link href="/aluna/termo" className="flex min-h-12 items-center justify-between gap-3 rounded-2xl border border-yellow-500/50 bg-yellow-400/10 px-4 py-2 text-sm font-semibold text-yellow-200">
          Falta responder ao termo de uso dos batimentos <span aria-hidden>→</span>
        </Link>
      )}
      <Vinculacao salaId={sala} inicial={inicial} bloqueio={bloqueio} />
    </>
  );
}

/** No lugar da escolha da pulseira, para quem não autorizou (D45). */
function SemPulseira({ termo }: { termo: MeuTermo }) {
  return (
    <section className="rounded-3xl bg-superficie p-5">
      <h2 className="text-lg font-bold">Aula sem pulseira</h2>
      <p className="mt-1 text-sm text-suave">
        {termo.situacao === 'revogado'
          ? 'Você não autorizou o uso dos seus batimentos. Pode treinar normalmente; é só não usar a pulseira.'
          : 'Para escolher uma pulseira, leia e aceite o termo de uso dos batimentos.'}
      </p>
      {termo.versao && (
        <Link
          href="/aluna/termo"
          className={`mt-4 flex h-14 items-center justify-center rounded-2xl font-bold ${termo.situacao === 'revogado' ? 'border border-borda' : 'bg-rosa text-white'}`}
        >
          {termo.situacao === 'revogado' ? 'Mudei de ideia: ler o termo' : 'Ler o termo'}
        </Link>
      )}
    </section>
  );
}
