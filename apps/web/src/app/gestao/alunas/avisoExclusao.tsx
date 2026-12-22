import Link from 'next/link';
import { FormAcao } from '@/components/formulario';
import { dataExclusao, quandoApaga } from '@/lib/exclusao';
import { apagarAluna } from './actions';

const DIA = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeZone: 'America/Sao_Paulo' });

/** No topo do perfil e do cadastro de uma aluna inativa (D55). */
export function AvisoExclusao({ id, nome, inativaDesde, admin, editando = false }: {
  id: string; nome: string; inativaDesde: string | null; admin: boolean; editando?: boolean;
}) {
  if (!inativaDesde) return null;
  return (
    <div className="mb-4 flex flex-col gap-3 rounded-xl border border-yellow-500/50 bg-yellow-400/10 p-4 text-sm">
      <p>
        <strong className="text-yellow-300">Cadastro inativo desde {DIA.format(new Date(inativaDesde))}.</strong> O cadastro e todos os dados de {nome.split(' ')[0]} serão
        apagados {quandoApaga(inativaDesde)} ({dataExclusao(inativaDesde)}), sem volta.{' '}
        {editando ? 'Para cancelar, marque “Cadastro ativo” e salve.' : <Link href={`/gestao/alunas/${id}/editar`} className="font-semibold underline">Reativar no cadastro</Link>}
      </p>
      {admin && editando && (
        <FormAcao
          acao={apagarAluna.bind(null, id)}
          rotulo="Apagar agora"
          rotuloEnviando="Apagando…"
          perigo
          confirmar={`Apagar agora, para sempre, cadastro, aulas, batimentos, foto, termo e login de ${nome}? Não dá para desfazer.`}
        />
      )}
    </div>
  );
}
