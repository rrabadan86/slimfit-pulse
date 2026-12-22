import { notFound } from 'next/navigation';
import { FormAcao } from '@/components/formulario';
import { Campo, Cartao, Titulo, Voltar, classeCampo } from '@/components/ui';
import { exigirAdmin } from '@/lib/gestao';
import { supabaseServidor } from '@/lib/supabase/server';
import { excluirTv, salvarTv } from '../../actions';

const MODOS = [
  { id: 'principal', nome: 'Principal', texto: 'Lê as pulseiras por Bluetooth, comanda a aula e grava os resultados. Uma por sala.' },
  { id: 'espelho', nome: 'Espelho', texto: 'Mostra a mesma aula da principal da sala, com 2 a 4 segundos de atraso. Não comanda nem grava nada.' },
];

export default async function Tv({ params }: { params: Promise<{ id: string }> }) {
  await exigirAdmin();
  const { id } = await params;
  const nova = id === 'nova';
  const sb = await supabaseServidor();
  const [{ data: tv }, { data: salas }] = await Promise.all([
    nova ? { data: null } : sb.from('receptores').select('nome, sala_id, modo').eq('id', id).maybeSingle(),
    sb.from('salas').select('id, nome').order('nome'),
  ]);
  if (!nova && !tv) notFound();
  return (
    <>
      <Voltar href="/gestao/configuracoes/app-tv">App da TV</Voltar>
      <Titulo>{nova ? 'Cadastrar TV' : tv!.nome}</Titulo>
      <Cartao className="max-w-2xl">
        <FormAcao acao={salvarTv.bind(null, nova ? null : id)} rotulo={nova ? 'Cadastrar' : 'Salvar'} manter>
          <Campo rotulo="Nome">
            <input name="nome" required maxLength={60} defaultValue={tv?.nome ?? ''} placeholder="Ex.: TV da recepção" className={classeCampo} />
          </Campo>
          <Campo rotulo="Sala da aula" dica="Na espelho, escolha a sala da aula que ela vai mostrar, não onde ela está pendurada.">
            <select name="sala_id" required defaultValue={tv?.sala_id ?? salas?.[0]?.id} className={classeCampo}>
              {(salas ?? []).map((s) => <option key={s.id} value={s.id}>{s.nome}</option>)}
            </select>
          </Campo>
          <fieldset className="flex flex-col gap-2">
            <legend className="mb-2 text-sm font-semibold">Como ela funciona</legend>
            {MODOS.map((m) => (
              <label key={m.id} className="flex cursor-pointer gap-3 rounded-xl border border-borda p-4 has-checked:border-rosa">
                <input type="radio" name="modo" value={m.id} required defaultChecked={(tv?.modo ?? 'espelho') === m.id} className="mt-1 accent-rosa" />
                <span>
                  <span className="block font-bold">{m.nome}</span>
                  <span className="text-sm text-suave">{m.texto}</span>
                </span>
              </label>
            ))}
          </fieldset>
        </FormAcao>
      </Cartao>
      <Cartao className="mt-6 max-w-2xl">
        <h2 className="mb-2 font-bold">Na TV</h2>
        <ol className="list-decimal space-y-1 pl-5 text-sm text-suave">
          <li>Instale o app da TV e entre com o login da TV (pode ser o mesmo da principal).</li>
          <li>Em Configurações → Qual TV é esta, escolha <strong>{tv?.nome ?? 'o nome cadastrado aqui'}</strong>.</li>
        </ol>
      </Cartao>
      {tv?.modo === 'espelho' && (
        <Cartao className="mt-6 max-w-2xl border-red-500/30">
          <h2 className="mb-1 font-bold">Excluir TV</h2>
          <p className="mb-4 text-sm text-suave">Ela para de mostrar a aula. Nada das aulas é apagado.</p>
          <FormAcao acao={excluirTv.bind(null, id)} rotulo="Excluir TV" rotuloEnviando="Excluindo…" discreto confirmar={`Excluir a ${tv.nome}?`} />
        </Cartao>
      )}
    </>
  );
}
