import { notFound } from 'next/navigation';
import { TextoTermo } from '@/components/termo';
import { Voltar } from '@/components/ui';
import { exigirEquipe } from '@/lib/gestao';
import { supabaseServidor } from '@/lib/supabase/server';
import { Imprimir } from './imprimir';

/** Termo em papel para a aluna (ou o responsável) assinar (D45). */
export default async function TermoPapel({ params }: { params: Promise<{ id: string }> }) {
  await exigirEquipe();
  const { id } = await params;
  const sb = await supabaseServidor();
  const [{ data: p }, { data: t }] = await Promise.all([
    sb.from('usuarios').select('nome').eq('id', id).eq('perfil', 'aluna').maybeSingle(),
    sb.from('termos').select('versao, resumo, texto').order('versao', { ascending: false }).limit(1).maybeSingle(),
  ]);
  if (!p || !t) notFound();
  return (
    <>
      <div className="mb-4 flex items-center justify-between gap-3 print:hidden">
        <Voltar href={`/gestao/alunas/${id}/editar#termo`}>{p.nome}</Voltar>
        <Imprimir />
      </div>
      <article className="mx-auto flex max-w-2xl flex-col gap-5 rounded-2xl bg-white p-6 text-black print:max-w-none print:p-0">
        <h1 className="text-xl font-bold">SlimFit · Termo de consentimento para uso de dados de saúde</h1>
        <TextoTermo texto={t.resumo} />
        <TextoTermo texto={t.texto} />
        <p className="break-inside-avoid border-t border-black pt-4">
          Li este termo e autorizo o uso dos dados de saúde (frequência cardíaca) de <strong>{p.nome}</strong> como está descrito nele.
        </p>
        <div className="grid break-inside-avoid gap-x-8 gap-y-12 pt-12 text-sm sm:grid-cols-2 print:grid-cols-2">
          {['Assinatura da aluna', 'Data', 'Nome do responsável (menor de 18 anos)', 'Assinatura do responsável'].map((r) => (
            <p key={r} className="border-t border-black pt-1">{r}</p>
          ))}
        </div>
        <p className="text-xs">Versão {t.versao}</p>
      </article>
    </>
  );
}
