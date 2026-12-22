import Link from 'next/link';
import { redirect } from 'next/navigation';
import { FormAcao } from '@/components/formulario';
import { Avatar, Selo } from '@/components/ui';
import { urlsDasFotos } from '@/lib/fotos';
import { meuTermo } from '@/lib/meuTermo';
import { usuarioAtual } from '@/lib/supabase/server';
import type { MeuTermo } from '@/lib/termo';
import { pedirExclusao, revogarTermo } from '../termo/actions';

export const dynamic = 'force-dynamic';

const DIA = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeZone: 'America/Sao_Paulo' });
const dia = (iso: string) => DIA.format(new Date(iso));

/** Perfil da aluna: dados, privacidade (termo) e sair (D44/D45). */
export default async function Perfil() {
  const u = await usuarioAtual();
  if (!u) redirect('/login?volta=/aluna/perfil');
  const [fotos, termo] = await Promise.all([urlsDasFotos([u.foto_url]), meuTermo()]);
  return (
    <>
      <h1 className="text-2xl font-bold">Perfil</h1>
      <section className="flex items-center gap-4 rounded-3xl bg-superficie p-5">
        <Avatar nome={u.nome} url={fotos.get(u.foto_url ?? '')} tamanho={64} />
        <div className="min-w-0">
          <p className="text-lg font-bold">{u.nome}</p>
          <p className="text-sm text-suave">Para mudar seus dados ou a foto, fale com a professora.</p>
        </div>
      </section>
      {termo && (termo.versao || termo.ultima_acao) && <Privacidade t={termo} />}
      <form action="/sair" method="post">
        <button type="submit" className="h-12 w-full rounded-2xl border border-borda text-sm font-bold text-suave">
          Sair do app
        </button>
      </form>
    </>
  );
}

function Privacidade({ t }: { t: MeuTermo }) {
  return (
    <section className="flex flex-col gap-4 rounded-3xl bg-superficie p-5">
      <div>
        <h2 className="flex items-center justify-between gap-2 font-bold">
          Uso dos meus batimentos
          {t.situacao === 'aceito' ? <Selo cor="ok">autorizado</Selo> : t.situacao === 'revogado' ? <Selo>não autorizado</Selo> : <Selo cor="alerta">pendente</Selo>}
        </h2>
        <p className="mt-1 text-sm text-suave">
          {t.situacao === 'aceito' && t.ultima_em
            ? `Você autorizou em ${dia(t.ultima_em)}${t.ultima_origem === 'papel' ? ', em papel' : ''} (versão ${t.ultima_versao}).`
            : t.situacao === 'revogado' && t.ultima_em
              ? `Você retirou a autorização em ${dia(t.ultima_em)}. Você treina normalmente, sem a pulseira.`
              : 'Leia o termo e diga se autoriza.'}
        </p>
      </div>
      {t.versao && (
        <Link
          href="/aluna/termo"
          className={`flex h-12 items-center justify-center rounded-2xl text-sm font-bold ${t.situacao === 'pendente' ? 'bg-rosa text-white' : 'border border-borda'}`}
        >
          {t.situacao === 'aceito' ? 'Reler o termo' : 'Ler o termo'}
        </Link>
      )}
      {t.exclusao_pedida_em ? (
        <p className="rounded-2xl bg-fundo px-4 py-3 text-sm">
          Você pediu a exclusão dos seus dados em {dia(t.exclusao_pedida_em)}. A academia vai atender o pedido.
        </p>
      ) : (
        <details className="group">
          <summary className="flex min-h-11 cursor-pointer list-none items-center justify-between text-sm font-semibold text-suave [&::-webkit-details-marker]:hidden">
            {t.situacao === 'revogado' ? 'Apagar meus dados' : 'Retirar autorização ou apagar dados'}
            <span aria-hidden className="group-open:rotate-180">▾</span>
          </summary>
          <div className="flex flex-col gap-4 pt-2 text-sm text-suave">
            {t.situacao !== 'revogado' && (
              <div className="flex flex-col gap-3">
                <p>Ao retirar, você sai das próximas aulas em que já tem pulseira e seus batimentos param de ser guardados. O histórico continua no app.</p>
                <FormAcao
                  acao={revogarTermo}
                  rotulo="Retirar autorização"
                  rotuloEnviando="Enviando…"
                  discreto
                  largo
                  confirmar="Retirar a autorização? Se estiver em aula agora, tire a pulseira e avise a professora."
                />
              </div>
            )}
            <div className="flex flex-col gap-3">
              <p>Apagar remove suas aulas, batimentos, pontos, peso e altura. Não dá para desfazer.</p>
              <FormAcao
                acao={pedirExclusao}
                rotulo="Pedir exclusão dos dados"
                rotuloEnviando="Enviando…"
                perigo
                largo
                confirmar="Pedir a exclusão das suas aulas e batimentos? A autorização também é retirada."
              />
            </div>
          </div>
        </details>
      )}
    </section>
  );
}
