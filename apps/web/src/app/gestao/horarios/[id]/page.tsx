import Link from 'next/link';
import { notFound } from 'next/navigation';
import { FormAcao } from '@/components/formulario';
import { Campo, Cartao, Titulo, classeCampo } from '@/components/ui';
import { exigirAdmin } from '@/lib/gestao';
import { supabaseServidor } from '@/lib/supabase/server';
import { DIAS } from '@/lib/validacao';
import { salvarGrade } from '../actions';

export default async function Grade({ params }: { params: Promise<{ id: string }> }) {
  await exigirAdmin();
  const { id } = await params;
  const novo = id === 'novo';
  const sb = await supabaseServidor();
  const [{ data: g }, { data: tipos }, { data: salas }] = await Promise.all([
    novo
      ? Promise.resolve({ data: null })
      : sb.from('grades').select('id, tipo_aula_id, sala_id, dias_semana, hora_inicio, duracao_min, vagas, ativa').eq('id', id).maybeSingle(),
    sb.from('tipos_aula').select('id, nome').order('nome'),
    sb.from('salas').select('id, nome').order('nome'),
  ]);
  if (!novo && !g) notFound();
  const dias: number[] = g?.dias_semana ?? [1, 2, 3, 4, 5];

  return (
    <>
      <p className="mb-2 text-sm">
        <Link href="/gestao/horarios" className="text-suave hover:text-texto">← Horários</Link>
      </p>
      <Titulo>{novo ? 'Novo horário' : `Horário das ${g!.hora_inicio.slice(0, 5)}`}</Titulo>
      <Cartao className="max-w-2xl">
        <FormAcao acao={salvarGrade.bind(null, novo ? null : id)} rotulo={novo ? 'Cadastrar' : 'Salvar'}>
          <div className="grid gap-4 sm:grid-cols-2">
            <Campo rotulo="Tipo de aula">
              <select name="tipo_aula_id" required defaultValue={g?.tipo_aula_id ?? tipos?.[0]?.id} className={classeCampo}>
                {tipos?.map((t) => <option key={t.id} value={t.id}>{t.nome}</option>)}
              </select>
            </Campo>
            <Campo rotulo="Sala">
              <select name="sala_id" required defaultValue={g?.sala_id ?? salas?.[0]?.id} className={classeCampo}>
                {salas?.map((s) => <option key={s.id} value={s.id}>{s.nome}</option>)}
              </select>
            </Campo>
          </div>
          <fieldset>
            <legend className="mb-2 text-sm font-semibold">Dias da semana</legend>
            <div className="flex flex-wrap gap-2">
              {DIAS.map((d, i) => (
                <label key={d} className="cursor-pointer">
                  <input type="checkbox" name="dias_semana" value={i} defaultChecked={dias.includes(i)} className="peer sr-only" />
                  <span className="inline-flex h-11 w-14 items-center justify-center rounded-xl border border-borda text-sm font-bold text-suave peer-checked:border-rosa peer-checked:bg-rosa peer-checked:text-fundo peer-focus-visible:ring-2 peer-focus-visible:ring-white">
                    {d}
                  </span>
                </label>
              ))}
            </div>
          </fieldset>
          <div className="grid gap-4 sm:grid-cols-3">
            <Campo rotulo="Início">
              <input name="hora_inicio" type="time" required defaultValue={g?.hora_inicio?.slice(0, 5) ?? '07:00'} className={classeCampo} />
            </Campo>
            <Campo rotulo="Duração (min)">
              <input name="duracao_min" type="number" min="10" max="240" required defaultValue={g?.duracao_min ?? 50} className={classeCampo} />
            </Campo>
            <Campo rotulo="Vagas">
              <input name="vagas" type="number" min="1" max="50" required defaultValue={g?.vagas ?? 9} className={classeCampo} />
            </Campo>
          </div>
          <label className="flex items-center gap-2 text-sm font-semibold">
            <input name="ativa" type="checkbox" defaultChecked={g?.ativa ?? true} className="size-4 accent-rosa" />
            Horário ativo
          </label>
          {!novo && (
            <p className="text-xs text-suave">
              Ao salvar, as aulas futuras deste horário que ainda não têm alunas vinculadas são refeitas com os dados novos.
              Desativar remove essas aulas.
            </p>
          )}
        </FormAcao>
      </Cartao>
    </>
  );
}
