import Link from 'next/link';
import { notFound } from 'next/navigation';
import { FormAcao } from '@/components/formulario';
import { Campo, Cartao, Titulo, classeCampo } from '@/components/ui';
import { exigirAdmin } from '@/lib/gestao';
import { supabaseServidor } from '@/lib/supabase/server';
import { textoConfirmacao } from '@/lib/pulseiras';
import { excluirPulseira, restaurarPulseira, salvarPulseira } from '../actions';

export default async function Pulseira({ params }: { params: Promise<{ id: string }> }) {
  await exigirAdmin();
  const { id } = await params;
  const nova = id === 'nova';
  const sb = await supabaseServidor();
  const { data: p } = nova
    ? { data: null }
    : await sb
        .from('pulseiras_resumo')
        .select('id, numero, modelo, ble_id, ant_id, status, arquivada_em, tem_historico')
        .eq('id', id)
        .maybeSingle();
  if (!nova && !p) notFound();

  return (
    <>
      <p className="mb-2 text-sm">
        <Link href="/gestao/configuracoes/pulseiras" className="text-suave hover:text-texto">← Pulseiras</Link>
      </p>
      <Titulo>{nova ? 'Nova pulseira' : `Pulseira ${p!.numero}`}</Titulo>
      {p?.arquivada_em && (
        <Cartao className="mb-4 max-w-2xl border-yellow-500/40">
          <p className="mb-3 text-sm">
            <strong className="text-yellow-300">Arquivada.</strong> Ela foi excluída mas já tinha sido usada em aulas, então o
            histórico foi mantido. Não aparece na TV nem no app das alunas.
          </p>
          <FormAcao acao={restaurarPulseira.bind(null, id)} rotulo="Restaurar" rotuloEnviando="Restaurando…" />
        </Cartao>
      )}
      <Cartao className="max-w-2xl">
        <FormAcao acao={salvarPulseira.bind(null, nova ? null : id)} rotulo={nova ? 'Cadastrar' : 'Salvar'}>
          <div className="grid gap-4 sm:grid-cols-2">
            <Campo rotulo="Número" dica="O número da etiqueta (ex.: 40 a 52).">
              <input name="numero" type="number" min="1" max="999" required defaultValue={p?.numero ?? ''} className={classeCampo} />
            </Campo>
            <Campo rotulo="Modelo">
              <input name="modelo" required defaultValue={p?.modelo ?? 'Coospo HW807'} list="modelos" className={classeCampo} />
              <datalist id="modelos">
                <option value="Coospo HW807" />
                <option value="Coospo HW9" />
              </datalist>
            </Campo>
            <Campo rotulo="ID Bluetooth" dica="Aparece no Teste de sinal do app da TV, ex.: C4:8A:1F:00:00:50.">
              <input name="ble_id" defaultValue={p?.ble_id ?? ''} placeholder="AA:BB:CC:DD:EE:FF" className={`${classeCampo} font-mono`} />
            </Campo>
            <Campo rotulo="ID ANT+" dica="Opcional, para quando usarmos o pendrive ANT+.">
              <input name="ant_id" type="number" min="0" max="1048575" defaultValue={p?.ant_id ?? ''} className={classeCampo} />
            </Campo>
            <Campo rotulo="Status" dica="Em manutenção, a pulseira não aparece no app das alunas.">
              <select name="status" defaultValue={p?.status ?? 'ativa'} className={classeCampo}>
                <option value="ativa">Ativa</option>
                <option value="manutencao">Em manutenção</option>
              </select>
            </Campo>
          </div>
        </FormAcao>
      </Cartao>
      {p && !p.arquivada_em && (
        <Cartao className="mt-6 max-w-2xl border-red-500/30">
          <h2 className="mb-1 font-bold">Excluir pulseira</h2>
          <p className="mb-4 text-sm text-suave">
            {p.tem_historico
              ? 'Ela já foi usada em aulas: será arquivada (some da lista, da TV e do app, mas o histórico fica e dá para restaurar).'
              : 'Ela nunca foi usada em aulas: será apagada de vez.'}
          </p>
          <FormAcao
            acao={excluirPulseira.bind(null, id)}
            rotulo={p.tem_historico ? 'Arquivar pulseira' : 'Apagar pulseira'}
            rotuloEnviando="Excluindo…"
            perigo
            confirmar={p.tem_historico ? textoConfirmacao(0, 1) : textoConfirmacao(1, 0)}
          />
        </Cartao>
      )}
    </>
  );
}
