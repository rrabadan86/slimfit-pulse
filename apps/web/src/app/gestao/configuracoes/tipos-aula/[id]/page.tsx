import { notFound } from 'next/navigation';
import { ZONAS } from '@slimfit/shared';
import { FormAcao } from '@/components/formulario';
import { Campo, Cartao, Titulo, classeCampo, Voltar } from '@/components/ui';
import { exigirAdmin } from '@/lib/gestao';
import { supabaseServidor } from '@/lib/supabase/server';
import { salvarTipoAula } from '../actions';

export default async function TipoAula({ params }: { params: Promise<{ id: string }> }) {
  await exigirAdmin();
  const { id } = await params;
  const novo = id === 'novo';
  const sb = await supabaseServidor();
  const { data: t } = novo
    ? { data: null }
    : await sb.from('tipos_aula').select('id, nome, zona_alvo, pontos_por_zona').eq('id', id).maybeSingle();
  if (!novo && !t) notFound();
  const pontos = (t?.pontos_por_zona ?? { '1': 0, '2': 1, '3': 2, '4': 3, '5': 4 }) as Record<string, number>;

  return (
    <>
      <Voltar href="/gestao/configuracoes/tipos-aula">Tipos de aula</Voltar>
      <Titulo>{novo ? 'Novo tipo de aula' : t!.nome}</Titulo>
      <Cartao className="max-w-2xl">
        <FormAcao acao={salvarTipoAula.bind(null, novo ? null : id)} rotulo={novo ? 'Cadastrar' : 'Salvar'}>
          <Campo rotulo="Nome">
            <input name="nome" required defaultValue={t?.nome ?? ''} className={classeCampo} />
          </Campo>
          <fieldset className="flex flex-col gap-2">
            <legend className="mb-2 text-sm font-semibold">Zona-alvo</legend>
            <div className="grid gap-2 sm:grid-cols-5">
              {ZONAS.map((z) => (
                <label key={z.id} className="cursor-pointer">
                  <input type="radio" name="zona_alvo" value={z.id} defaultChecked={(t?.zona_alvo ?? 4) === z.id} className="peer sr-only" />
                  <span
                    className="flex h-11 items-center gap-3 rounded-xl px-4 text-sm sm:h-16 sm:flex-col sm:justify-center sm:gap-0 sm:px-1 sm:text-xs font-bold text-fundo opacity-40 ring-white peer-checked:opacity-100 peer-checked:ring-4 peer-focus-visible:ring-2"
                    style={{ background: z.cor }}
                  >
                    <span className="text-lg">Z{z.id}</span>
                    {z.rotulo}
                  </span>
                </label>
              ))}
            </div>
          </fieldset>
          <fieldset>
            <legend className="mb-2 text-sm font-semibold">Pontos por minuto em cada zona</legend>
            <div className="grid grid-cols-5 gap-2">
              {ZONAS.map((z) => (
                <Campo key={z.id} rotulo={`Z${z.id}`}>
                  <input name={`p${z.id}`} type="number" min="0" max="100" step="0.5" required defaultValue={pontos[String(z.id)] ?? 0} className={`${classeCampo} !px-2 text-center`} />
                </Campo>
              ))}
            </div>
            <p className="mt-2 text-xs text-suave">Sem sinal, não conta ponto. Mudanças valem para as próximas aulas.</p>
          </fieldset>
        </FormAcao>
      </Cartao>
    </>
  );
}
