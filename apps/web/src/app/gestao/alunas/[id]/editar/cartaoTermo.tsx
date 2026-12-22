import Link from 'next/link';
import { FormAcao } from '@/components/formulario';
import { Campo, Cartao, Selo, classeCampo } from '@/components/ui';
import type { TermoAluna } from '@/lib/termo';
import { apagarDados, registrarTermo } from '../../actions';

const DIA = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeZone: 'America/Sao_Paulo' });
const dia = (iso: string) => DIA.format(new Date(iso));

/** Situação do termo na ficha: aceite em papel, revogação e pedido de exclusão (D45). */
export function CartaoTermo({ id, nome, t, menor, admin }: { id: string; nome: string; t: TermoAluna; menor: boolean; admin: boolean }) {
  if (t.situacao === 'sem_termo' && !t.exclusao_pedida_em) return null;
  return (
    <Cartao>
      <h2 className="mb-2 flex flex-wrap items-center gap-2 font-bold">
        Termo de consentimento <SeloTermo situacao={t.situacao} />
      </h2>
      <p className="mb-4 text-sm text-suave">
        {t.situacao === 'aceito' && t.em
          ? `Versão ${t.versao}, ${t.origem === 'papel' ? 'em papel' : 'pelo app'}, em ${dia(t.em)}.${t.responsavel ? ` Responsável: ${t.responsavel}.` : ''}${t.registrado_por ? ` Registrado por ${t.registrado_por}.` : ''}`
          : t.situacao === 'revogado' && t.em
            ? `Retirou a autorização em ${dia(t.em)}. Treina sem pulseira.`
            : `Ainda não aceitou a versão atual${t.versao ? ` (aceitou a ${t.versao})` : ''}.${menor ? ' É menor de idade: só em papel, assinado pelo responsável.' : ' Ela aceita pelo app ou assina em papel.'}`}
      </p>

      {t.exclusao_pedida_em && (
        <div className="mb-4 rounded-xl border border-yellow-500/50 bg-yellow-400/10 p-4 text-sm">
          <p className="mb-3 font-semibold text-yellow-300">Pediu a exclusão dos dados em {dia(t.exclusao_pedida_em)}.</p>
          {admin ? (
            <FormAcao
              acao={apagarDados.bind(null, id)}
              rotulo="Apagar aulas e batimentos"
              rotuloEnviando="Apagando…"
              perigo
              confirmar={`Apagar para sempre as aulas, batimentos, pontos, peso e altura de ${nome}? Não dá para desfazer.`}
            />
          ) : (
            <p className="text-suave">O admin precisa atender o pedido.</p>
          )}
        </div>
      )}

      {(t.situacao === 'pendente' || t.situacao === 'revogado') && (
        <details className="group">
          <summary className="flex min-h-11 cursor-pointer items-center text-sm font-semibold text-rosa">Registrar termo em papel</summary>
          <div className="flex flex-col gap-4 pt-2">
            <Link href={`/gestao/alunas/${id}/termo`} className="text-sm underline">1. Abrir o termo para imprimir</Link>
            <FormAcao acao={registrarTermo.bind(null, id, true)} rotulo="2. Registrar assinado" rotuloEnviando="Registrando…" className="flex flex-col gap-4">
              <Campo rotulo={menor ? 'Nome do responsável' : 'Nome do responsável (se menor de 18)'}>
                <input name="responsavel" required={menor} maxLength={120} className={classeCampo} />
              </Campo>
              <label className="flex items-start gap-3 text-sm">
                <input type="checkbox" required className="mt-0.5 size-5 shrink-0 accent-rosa" />
                Tenho o papel assinado e guardado
              </label>
            </FormAcao>
          </div>
        </details>
      )}
      {t.situacao === 'aceito' && (
        <FormAcao
          acao={registrarTermo.bind(null, id, false)}
          rotulo="Registrar que ela retirou"
          rotuloEnviando="Registrando…"
          discreto
          confirmar={`Registrar que ${nome} retirou a autorização? Ela sai das próximas aulas e fica sem pulseira.`}
        />
      )}
    </Cartao>
  );
}

export function SeloTermo({ situacao }: { situacao: TermoAluna['situacao'] }) {
  if (situacao === 'aceito') return <Selo cor="ok">aceito</Selo>;
  if (situacao === 'pendente') return <Selo cor="alerta">pendente</Selo>;
  if (situacao === 'revogado') return <Selo>revogado</Selo>;
  return null;
}
