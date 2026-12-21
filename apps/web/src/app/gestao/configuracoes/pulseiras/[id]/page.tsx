import Link from 'next/link';
import { notFound } from 'next/navigation';
import { FormAcao } from '@/components/formulario';
import { Campo, Cartao, Titulo, classeCampo } from '@/components/ui';
import { exigirAdmin } from '@/lib/gestao';
import { supabaseServidor } from '@/lib/supabase/server';
import { salvarPulseira } from '../actions';

export default async function Pulseira({ params }: { params: Promise<{ id: string }> }) {
  await exigirAdmin();
  const { id } = await params;
  const nova = id === 'nova';
  const sb = await supabaseServidor();
  const { data: p } = nova
    ? { data: null }
    : await sb.from('pulseiras').select('id, numero, modelo, ble_id, ant_id, status').eq('id', id).maybeSingle();
  if (!nova && !p) notFound();

  return (
    <>
      <p className="mb-2 text-sm">
        <Link href="/gestao/configuracoes/pulseiras" className="text-suave hover:text-texto">← Pulseiras</Link>
      </p>
      <Titulo>{nova ? 'Nova pulseira' : `Pulseira ${p!.numero}`}</Titulo>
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
    </>
  );
}
