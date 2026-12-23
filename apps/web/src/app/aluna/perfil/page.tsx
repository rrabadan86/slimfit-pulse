import Link from 'next/link';
import { redirect } from 'next/navigation';
import { idadeEm } from '@slimfit/shared';
import { FormAcao } from '@/components/formulario';
import { Avatar, Selo } from '@/components/ui';
import { urlsDasFotos } from '@/lib/fotos';
import { meuTermo } from '@/lib/meuTermo';
import { supabaseServidor, usuarioAtual } from '@/lib/supabase/server';
import type { MeuTermo } from '@/lib/termo';
import { pedirExclusao, revogarTermo } from '../termo/actions';

export const dynamic = 'force-dynamic';

const DIA = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeZone: 'America/Sao_Paulo' });
const dia = (iso: string) => DIA.format(new Date(iso));

/** Perfil da aluna: dados, privacidade (termo) e sair (D44/D45). */
export default async function Perfil() {
  const u = await usuarioAtual();
  if (!u) redirect('/login?volta=/aluna/perfil');
  const sb = await supabaseServidor();
  const [fotos, termo, { data: d }, { data: sensor }] = await Promise.all([
    urlsDasFotos([u.foto_url]),
    meuTermo(),
    sb.from('usuarios').select('nascimento, peso_kg, altura_cm, fc_max').eq('id', u.id).maybeSingle(),
    sb.from('pulseiras').select('numero, modelo').eq('dona_id', u.id).is('arquivada_em', null).not('ble_id', 'is', null).maybeSingle(),
  ]);
  return (
    <>
      <h1 className="text-2xl font-bold">Perfil</h1>
      <section className="flex items-center gap-4 rounded-3xl bg-superficie p-5">
        <Avatar nome={u.nome} url={fotos.get(u.foto_url ?? '')} tamanho={64} />
        <p className="min-w-0 flex-1 text-lg font-bold [overflow-wrap:anywhere]">{u.nome}</p>
        <Link href="/aluna/perfil/editar" className="flex h-11 shrink-0 items-center rounded-xl border border-borda px-4 text-sm font-bold">
          Editar
        </Link>
      </section>
      <section className="rounded-3xl bg-superficie p-5">
        <h2 className="font-bold">Meus dados</h2>
        <dl className="mt-3 grid grid-cols-2 gap-3">
          <Dado rotulo="Idade" valor={d?.nascimento ? `${idadeEm(d.nascimento, new Date())} anos` : null} />
          <Dado rotulo="FC máxima" valor={d?.fc_max ? `${d.fc_max} bpm` : null} />
          <Dado rotulo="Altura" valor={d?.altura_cm ? `${(Number(d.altura_cm) / 100).toLocaleString('pt-BR', { minimumFractionDigits: 2 })} m` : null} />
          <Dado rotulo="Peso" valor={d?.peso_kg ? `${Number(d.peso_kg).toLocaleString('pt-BR')} kg` : null} />
        </dl>
        <p className="mt-4 text-sm text-suave">Usamos esses dados para calcular sua zona e suas calorias.</p>
      </section>
      <Link href="/aluna/perfil/sensor" className="flex items-center justify-between gap-3 rounded-3xl bg-superficie p-5">
        <span className="min-w-0">
          <span className="block font-bold">Meu sensor{sensor && ` · ${sensor.numero}`}</span>
          <span className="block text-sm text-suave [overflow-wrap:anywhere]">{sensor ? sensor.modelo : 'Tem uma cinta ou braçadeira sua? Cadastre aqui.'}</span>
        </span>
        <span aria-hidden className="shrink-0 text-rosa">→</span>
      </Link>
      {termo && (termo.versao || termo.ultima_acao) && <Privacidade t={termo} />}
      <Link href="/privacidade" className="mx-auto flex min-h-11 items-center text-sm text-suave underline">
        Política de privacidade
      </Link>
      <form action="/sair" method="post">
        <button type="submit" className="h-12 w-full rounded-2xl border border-borda text-sm font-bold text-suave">
          Sair do app
        </button>
      </form>
    </>
  );
}

function Dado({ rotulo, valor }: { rotulo: string; valor: string | null }) {
  return (
    <div className="rounded-2xl bg-fundo px-4 py-3">
      <dt className="text-xs text-suave">{rotulo}</dt>
      <dd className={valor ? 'text-lg font-bold' : 'text-sm text-suave'}>{valor ?? 'não informado'}</dd>
    </div>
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
