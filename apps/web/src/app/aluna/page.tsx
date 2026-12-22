import { cookies } from 'next/headers';
import Link from 'next/link';
import { redirect } from 'next/navigation';
import { urlsDasFotos } from '@/lib/fotos';
import { supabaseServidor, usuarioAtual } from '@/lib/supabase/server';
import { carregarInicio, type Inicio } from '@/lib/alunaDados';
import { COOKIE_MEDIDAS, lembrete, pedeMedidas } from '@/lib/medidas';
import { COOKIE_DEPOIS, termoAbreSozinho, termoBloqueia } from '@/lib/termo';
import { Vinculacao } from './vinculacao';

export const dynamic = 'force-dynamic';

/** Início do app da aluna: aula da vez, vinculação da pulseira e o resumo de hoje (D34). */
export default async function Aluna() {
  const u = await usuarioAtual();
  if (!u) redirect('/login?volta=/aluna');
  const [{ sala, termo, faltam, vez }, fotos, biscoitos] = await Promise.all([supabaseServidor().then(carregarInicio), urlsDasFotos([u.foto_url]), cookies()]);
  if (termoAbreSozinho(termo, biscoitos.get(COOKIE_DEPOIS)?.value)) redirect('/aluna/termo');
  const pedir = pedeMedidas(faltam, termo);
  if (pedir && !biscoitos.get(COOKIE_MEDIDAS)) redirect('/aluna/medidas');
  if (!sala) {
    return <p className="rounded-3xl bg-superficie p-6 text-suave">A academia ainda não tem sala cadastrada.</p>;
  }
  const bloqueio = termo && termoBloqueia(termo) ? <SemPulseira termo={termo} /> : null;
  const aviso = pedir ? (
    <Link href="/aluna/medidas" className="flex min-h-12 items-center justify-between gap-3 rounded-2xl border border-rosa/40 bg-rosa/10 px-4 py-3 text-sm font-semibold">
      {lembrete(faltam)} <span className="shrink-0 font-bold text-rosa">Preencher →</span>
    </Link>
  ) : !bloqueio && termo?.situacao === 'pendente' && (
    <Link href="/aluna/termo" className="flex min-h-12 items-center justify-between gap-3 rounded-2xl border border-yellow-500/50 bg-yellow-400/10 px-4 py-2 text-sm font-semibold text-yellow-200">
      Falta responder ao termo de uso dos batimentos <span aria-hidden>→</span>
    </Link>
  );
  return <Vinculacao inicial={vez} bloqueio={bloqueio} aviso={aviso} nome={u.nome} foto={fotos.get(u.foto_url ?? '')} />;
}

/** No lugar da escolha da pulseira, para quem não autorizou (D45). */
function SemPulseira({ termo }: { termo: NonNullable<Inicio['termo']> }) {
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
