import Link from 'next/link';
import { notFound } from 'next/navigation';
import { FormAcao } from '@/components/formulario';
import { Avatar, Campo, Cartao, Selo, Titulo, Vazio, classeCampo, Voltar } from '@/components/ui';
import { exigirAdmin } from '@/lib/gestao';
import { supabaseServidor } from '@/lib/supabase/server';
import { situacaoPulseira, textoConfirmacao, type UsoPulseira } from '@/lib/pulseiras';
import { lerSinal } from '@/lib/sinal';
import { urlsDasFotos } from '@/lib/fotos';
import { desvincularSensor, excluirPulseira, restaurarPulseira, salvarPulseira } from '../actions';

type SinalPulseira = { pulseira_id: string; aulas: number; com_s: number; sem_s: number; quedas: number; rssi: number | null };

export default async function Pulseira({ params }: { params: Promise<{ id: string }> }) {
  await exigirAdmin();
  const { id } = await params;
  const nova = id === 'nova';
  const sb = await supabaseServidor();
  const { data: p } = nova
    ? { data: null }
    : await sb
        .from('pulseiras_resumo')
        .select('id, numero, modelo, ble_id, ant_id, status, arquivada_em, tem_historico, ultimo_sinal, dona_id, dona_nome')
        .eq('id', id)
        .maybeSingle();
  if (!nova && !p) notFound();
  const usos = nova ? [] : (((await sb.rpc('pulseira_historico', { p_pulseira: id, p_limite: 20 })).data ?? []) as UsoPulseira[]);
  const sinais = nova || !usos.length ? [] : (((await sb.rpc('gestao_sinal_pulseiras', { p_dias: 30 })).data ?? []) as SinalPulseira[]);
  const s30 = sinais.find((x) => x.pulseira_id === id);
  const sinal = s30 && lerSinal({ com: Number(s30.com_s), sem: Number(s30.sem_s), quedas: Number(s30.quedas), rssi: s30.rssi });
  const fotos = await urlsDasFotos(usos.map((u) => u.foto_url));
  const ultimo = usos[0];
  // Sensor próprio vai embora com a dona: não há devolução para conferir (D66).
  const s = situacaoPulseira(ultimo, p?.ultimo_sinal ?? null);
  const situacao = p?.dona_id && s?.tipo === 'conferir' ? null : s;

  return (
    <>
      <Voltar href="/gestao/configuracoes/pulseiras">Pulseiras</Voltar>
      <Titulo>{nova ? 'Nova pulseira' : p!.dona_id ? `Sensor próprio ${p!.numero}` : `Pulseira ${p!.numero}`}</Titulo>
      {p?.dona_id && (
        <p className="-mt-2 mb-4 max-w-2xl text-sm text-suave">
          É de <Link href={`/gestao/alunas/${p.dona_id}`} className="font-semibold text-texto hover:text-rosa">{p.dona_nome}</Link>. Só ela usa este número, e as
          outras alunas não veem.
        </p>
      )}
      {p?.arquivada_em && (
        <Cartao className="mb-4 max-w-2xl border-yellow-500/40">
          <p className="mb-3 text-sm">
            <strong className="text-yellow-300">Arquivada.</strong> Ela foi excluída mas já tinha sido usada em aulas, então o
            histórico foi mantido. Não aparece na TV nem no app das alunas.
          </p>
          <FormAcao acao={restaurarPulseira.bind(null, id)} rotulo="Restaurar" rotuloEnviando="Restaurando…" />
        </Cartao>
      )}
      {ultimo && (
        <Cartao
          className={`mb-4 max-w-2xl ${situacao?.tipo === 'conferir' ? 'border-yellow-500/50' : situacao?.tipo === 'em_uso' ? 'border-rosa/50' : ''}`}
        >
          <div className="flex items-center gap-4">
            <Avatar nome={ultimo.nome} url={fotos.get(ultimo.foto_url ?? '')} tamanho={56} />
            <div className="min-w-0 flex-1">
              <p className="text-xs font-bold uppercase tracking-wide text-suave">
                {situacao?.tipo === 'em_uso' ? 'Em uso agora com' : 'Última com'}
              </p>
              <p className="text-lg font-bold">
                <Link href={`/gestao/alunas/${ultimo.usuario_id}`} className="hover:text-rosa">{ultimo.nome}</Link>
              </p>
              <p className="text-sm text-suave">
                {turma(ultimo)} · {ultimo.ultimo_batimento ? `último batimento ${quando(ultimo.ultimo_batimento)}` : 'sem batimentos'}
              </p>
            </div>
          </div>
          {situacao?.tipo === 'conferir' && (
            <p role="alert" className="mt-4 rounded-xl bg-yellow-400/10 px-4 py-3 text-sm font-semibold text-yellow-300">
              ⚠ A TV não recebeu sinal desta pulseira depois da aula
              {situacao.ultimoSinal ? ` (último sinal ${quando(situacao.ultimoSinal)})` : ''}. Confira se {situacao.nome.split(' ')[0]} devolveu.
            </p>
          )}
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
            <Campo rotulo="ID Bluetooth" dica="Aparece em Pulseiras, no app da TV, ex.: C4:8A:1F:00:00:50.">
              <input key={p?.ble_id ?? ''} name="ble_id" defaultValue={p?.ble_id ?? ''} placeholder="AA:BB:CC:DD:EE:FF" className={`${classeCampo} font-mono`} />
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
      {p && (
        <section className="mt-6 max-w-4xl">
          {sinal && (
            <Cartao className="mb-6 max-w-2xl">
              <h2 className="mb-1 font-bold">Sinal nos últimos 30 dias</h2>
              <p className="text-sm text-suave">
                <strong className={sinal.nivel === 'bom' ? 'text-green-400' : sinal.nivel === 'medio' ? 'text-yellow-300' : 'text-red-400'}>
                  {sinal.pct}% do tempo com sinal
                </strong>{' '}
                em {s30.aulas} {s30.aulas === 1 ? 'aula' : 'aulas'} · {sinal.detalhe}
              </p>
            </Cartao>
          )}
          <h2 className="mb-1 text-xl font-bold">Histórico de uso</h2>
          <p className="mb-3 text-sm text-suave">Quem usou esta pulseira, da vez mais recente para a mais antiga (últimas 20).</p>
          {usos.length === 0 ? (
            <Vazio>Esta pulseira ainda não foi usada em nenhuma aula.</Vazio>
          ) : (
            <>
            <ul className="divide-y divide-borda rounded-2xl border border-borda bg-superficie md:hidden">
              {usos.map((u) => (
                <li key={u.participacao_id} className="flex gap-3 px-4 py-3">
                  <Avatar nome={u.nome} url={fotos.get(u.foto_url ?? '')} tamanho={36} />
                  <div className="min-w-0 flex-1 text-sm">
                    <Link href={`/gestao/alunas/${u.usuario_id}`} className="block font-semibold">{u.nome}</Link>
                    <Link href={`/gestao/horarios/aula/${u.aula_id}`} className="block text-suave">{turma(u)}</Link>
                    <p className="text-xs text-suave">
                      {u.ultimo_batimento ? `Último batimento ${quando(u.ultimo_batimento)}` : 'Sem batimentos'}
                      {u.status === 'em_andamento' && <> <Selo cor="rosa">ao vivo</Selo></>}
                    </p>
                  </div>
                </li>
              ))}
            </ul>
            <div className="hidden overflow-x-auto rounded-2xl border border-borda bg-superficie md:block">
              <table className="w-full text-sm">
                <thead className="text-left text-suave">
                  <tr>
                    <th className="p-4">Aluna</th>
                    <th className="p-4">Turma</th>
                    <th className="p-4">Vinculada</th>
                    <th className="p-4">Último batimento</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-borda">
                  {usos.map((u) => (
                    <tr key={u.participacao_id}>
                      <td className="p-4">
                        <Link href={`/gestao/alunas/${u.usuario_id}`} className="flex items-center gap-3 font-semibold hover:text-rosa">
                          <Avatar nome={u.nome} url={fotos.get(u.foto_url ?? '')} tamanho={32} />
                          {u.nome}
                        </Link>
                      </td>
                      <td className="p-4">
                        <Link href={`/gestao/horarios/aula/${u.aula_id}`} className="hover:text-rosa">
                          {turma(u)}
                        </Link>
                        <span className="block text-xs text-suave">{u.sala}</span>
                      </td>
                      <td className="p-4 text-suave">{hora(u.vinculada_em)}</td>
                      <td className="p-4">
                        {u.ultimo_batimento ? quando(u.ultimo_batimento) : <span className="text-suave">nenhum</span>}
                        {u.status === 'em_andamento' && <> <Selo cor="rosa">ao vivo</Selo></>}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            </>
          )}
        </section>
      )}
      {p?.ble_id && !p.arquivada_em && (
        <Cartao className="mt-6 max-w-2xl">
          <h2 className="mb-1 font-bold">Sensor vinculado</h2>
          <p className="mb-4 text-sm text-suave">
            O sensor <span className="font-mono">{p.ble_id}</span> é a pulseira {p.numero}. Desvincule para usar outro sensor neste número,
            ou este sensor em outro número. O histórico das aulas não muda.
          </p>
          <FormAcao
            acao={desvincularSensor.bind(null, id)}
            rotulo={`Desvincular do número ${p.numero}`}
            rotuloEnviando="Desvinculando…"
            discreto
            confirmar={`Desvincular o sensor da pulseira ${p.numero}? Ela fica sem batimentos até você vincular outro na TV, em Pulseiras.`}
          />
        </Cartao>
      )}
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

const FUSO = 'America/Sao_Paulo';
const DIA_HORA = new Intl.DateTimeFormat('pt-BR', { weekday: 'short', day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit', timeZone: FUSO });
const SO_HORA = new Intl.DateTimeFormat('pt-BR', { hour: '2-digit', minute: '2-digit', timeZone: FUSO });
const SO_DIA = new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: '2-digit', timeZone: FUSO });

const hora = (iso: string) => SO_HORA.format(new Date(iso));
/** "hoje às 17:48" ou "20/12 às 17:48". */
function quando(iso: string) {
  const d = new Date(iso);
  const hoje = SO_DIA.format(new Date()) === SO_DIA.format(d);
  return `${hoje ? 'hoje' : SO_DIA.format(d)} às ${SO_HORA.format(d)}`;
}
/** "SlimFit · seg., 21/12, 17:00" (+ avulsa). */
const turma = (u: UsoPulseira) => `${u.tipo}${u.avulsa ? ' avulsa' : ''} · ${DIA_HORA.format(new Date(u.inicio))}`;
