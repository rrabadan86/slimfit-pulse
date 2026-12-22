import { FormAcao } from '@/components/formulario';
import { TextoTermo } from '@/components/termo';
import { Campo, Cartao, Selo, Titulo, classeCampo } from '@/components/ui';
import { exigirAdmin } from '@/lib/gestao';
import { supabaseServidor } from '@/lib/supabase/server';
import { RASCUNHO_RESUMO, RASCUNHO_TEXTO, type TermoAluna } from '@/lib/termo';
import { exigirTermo, publicarTermo } from './actions';

const QUANDO = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeStyle: 'short', timeZone: 'America/Sao_Paulo' });
const classeTexto = `${classeCampo} !h-auto py-3 leading-relaxed`;

/** Termo de consentimento: publicar versões e ligar o bloqueio (D45). */
export default async function PaginaTermo() {
  const eu = await exigirAdmin();
  const sb = await supabaseServidor();
  const [{ data: termos }, { data: academia }, { data: situacoes }] = await Promise.all([
    sb.from('termos').select('versao, resumo, texto, publicado_em').order('versao', { ascending: false }),
    sb.from('academias').select('configuracoes').eq('id', eu.academia_id).single(),
    sb.rpc('gestao_termos'),
  ]);
  const vigente = termos?.[0];
  const exigido = (academia?.configuracoes as { exigir_termo?: boolean } | null)?.exigir_termo === true;
  const lista = (situacoes ?? []) as TermoAluna[];
  const conta = (s: TermoAluna['situacao']) => lista.filter((x) => x.situacao === s).length;

  return (
    <>
      <Titulo>Termo de consentimento</Titulo>
      <div className="flex max-w-3xl flex-col gap-6">
        {vigente ? (
          <>
            <Cartao>
              <h2 className="mb-1 flex flex-wrap items-center gap-2 text-lg font-bold">
                Pulseira só com o termo aceito {exigido ? <Selo cor="ok">ligado</Selo> : <Selo>desligado</Selo>}
              </h2>
              <p className="mb-4 text-sm text-suave">
                {conta('aceito')} aceitaram · {conta('pendente')} pendentes · {conta('revogado')} não autorizam.{' '}
                {exigido
                  ? 'Quem está pendente não recebe pulseira pelo app, pela gestão nem pela TV.'
                  : 'Ao ligar, quem está pendente deixa de receber pulseira pelo app, pela gestão e pela TV. Quem retirou a autorização já fica sem pulseira.'}
              </p>
              <FormAcao
                acao={exigirTermo.bind(null, !exigido)}
                rotulo={exigido ? 'Desligar bloqueio' : 'Ligar bloqueio'}
                rotuloEnviando="Salvando…"
                discreto={exigido}
                confirmar={exigido ? undefined : `Ligar o bloqueio? ${conta('pendente')} aluna(s) pendente(s) ficarão sem pulseira até aceitar.`}
              />
            </Cartao>
            <Cartao>
              <details>
                <summary className="min-h-8 cursor-pointer text-lg font-bold">
                  Versão {vigente.versao} <span className="text-sm font-normal text-suave">· publicada em {QUANDO.format(new Date(vigente.publicado_em))}</span>
                </summary>
                <div className="mt-4 flex flex-col gap-4 text-zinc-300">
                  <TextoTermo texto={vigente.resumo} />
                  <hr className="border-borda" />
                  <TextoTermo texto={vigente.texto} />
                </div>
              </details>
            </Cartao>
          </>
        ) : (
          <p className="rounded-2xl bg-yellow-400/15 p-4 text-sm text-yellow-200">
            Nenhum termo publicado: as alunas ainda não veem nada e o bloqueio está desligado. O texto abaixo é um <strong>rascunho</strong>.
            Mande para um advogado revisar, troque os trechos [PREENCHER] e só então publique.
          </p>
        )}

        <Cartao>
          <h2 className="mb-1 text-lg font-bold">{vigente ? 'Publicar nova versão' : 'Publicar o termo'}</h2>
          <p className="mb-5 text-sm text-suave">
            {vigente ? 'Todas as alunas precisam aceitar de novo, inclusive as que assinaram em papel. ' : ''}
            Depois de publicado, o texto não muda; para corrigir, publique outra versão. Use “## ” para título e “- ” para lista.
          </p>
          <FormAcao
            key={vigente?.versao ?? 0}
            acao={publicarTermo}
            rotulo={`Publicar versão ${(vigente?.versao ?? 0) + 1}`}
            rotuloEnviando="Publicando…"
            manter
            confirmar="Publicar esta versão? As alunas verão este texto no próximo acesso."
          >
            <Campo rotulo="Resumo (o que ela lê primeiro)">
              <textarea name="resumo" rows={6} required defaultValue={vigente?.resumo ?? RASCUNHO_RESUMO} className={classeTexto} />
            </Campo>
            <Campo rotulo="Texto completo">
              <textarea name="texto" rows={20} required defaultValue={vigente?.texto ?? RASCUNHO_TEXTO} className={classeTexto} />
            </Campo>
            <label className="flex min-h-11 items-center gap-3 text-sm font-semibold">
              <input name="revisado" type="checkbox" required className="size-5 shrink-0 accent-rosa" />
              Este texto foi revisado por um advogado
            </label>
          </FormAcao>
        </Cartao>
      </div>
    </>
  );
}
