import Link from 'next/link';
import { redirect } from 'next/navigation';
import { FormAcao } from '@/components/formulario';
import { TextoTermo } from '@/components/termo';
import { meuTermo } from '@/lib/meuTermo';
import { aceitarTermo, adiarTermo } from './actions';

export const dynamic = 'force-dynamic';

/** Termo de consentimento: resumo, texto completo e a caixa de autorização, sempre desmarcada (D45). */
export default async function Termo() {
  const t = await meuTermo();
  if (!t?.versao || !t.texto || !t.resumo) redirect('/aluna/perfil');
  const responder = t.situacao !== 'aceito';

  return (
    <>
      {!responder && (
        <Link href="/aluna/perfil" className="-mb-3 -mt-3 flex min-h-11 w-fit items-center pr-4 text-sm font-semibold text-suave">
          ← Perfil
        </Link>
      )}
      <header>
        <h1 className="text-2xl font-bold">Seus batimentos, sua escolha</h1>
        <p className="mt-1 text-sm text-suave">
          {responder ? 'Antes de usar a pulseira, veja como usamos os seus dados.' : 'Este é o termo que você autorizou.'}
        </p>
      </header>

      <section aria-label="Resumo" className="rounded-3xl border border-rosa/40 bg-rosa/10 p-5">
        <TextoTermo texto={t.resumo} />
      </section>

      <details className="group rounded-3xl bg-superficie" open={!responder}>
        <summary className="flex min-h-14 cursor-pointer list-none items-center justify-between px-5 font-bold [&::-webkit-details-marker]:hidden">
          Termo completo
          <span aria-hidden className="text-suave group-open:rotate-180">▾</span>
        </summary>
        <div className="px-5 pb-5 text-zinc-300">
          <TextoTermo texto={t.texto} />
          <p className="mt-4 text-xs text-suave">Versão {t.versao}</p>
        </div>
      </details>

      {responder && t.menor && (
        <section className="rounded-3xl bg-superficie p-5">
          <h2 className="font-bold">Você tem menos de 18 anos</h2>
          <p className="mt-1 text-sm text-suave">
            Quem autoriza é o seu responsável, assinando o termo em papel. Peça o papel para a professora.
          </p>
        </section>
      )}
      {responder && !t.menor && (
        <FormAcao acao={aceitarTermo.bind(null, t.versao)} rotulo="Autorizar" rotuloEnviando="Enviando…" largo className="flex flex-col gap-4">
          <label className="flex cursor-pointer items-start gap-3 rounded-3xl bg-superficie p-5 text-[15px] leading-snug">
            <input type="checkbox" name="aceito" required className="mt-0.5 h-6 w-6 shrink-0 accent-rosa" />
            <span>
              {t.sem_nascimento && 'Tenho 18 anos ou mais. '}Li o termo e autorizo o uso dos meus <strong>dados de saúde</strong> (frequência
              cardíaca) como está descrito nele.
            </span>
          </label>
        </FormAcao>
      )}
      {responder && (
        <form action={adiarTermo.bind(null, t.versao)}>
          <button type="submit" className="min-h-11 w-full text-sm font-semibold text-suave underline">
            {t.menor ? 'Voltar para o app' : 'Agora não'}
          </button>
          <p className="mt-1 text-center text-xs text-suave">Você treina normalmente mesmo sem autorizar{t.exigido ? ', só que sem a pulseira' : ''}.</p>
        </form>
      )}
    </>
  );
}
