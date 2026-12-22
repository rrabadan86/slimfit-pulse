import Link from 'next/link';
import { idadeEm } from '@slimfit/shared';
import { AtualizarSozinha } from '@/components/atualizarSozinha';
import { FormAcao } from '@/components/formulario';
import { Campo, Cartao, Selo, Titulo, Vazio, Voltar, classeCampo } from '@/components/ui';
import { exigirEquipe } from '@/lib/gestao';
import { cadastroParecido } from '@/lib/pedidos';
import { supabaseServidor } from '@/lib/supabase/server';
import { aprovarPedido, recusarPedido } from './actions';

type Pedido = { id: string; nome: string; email: string; nascimento: string | null; altura_cm: number | null; peso_kg: number | null; criado_em: string };

const QUANDO = new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit', timeZone: 'America/Sao_Paulo' });

/** Quem entrou com Google sem ter cadastro (D52). */
export default async function Pedidos({ searchParams }: { searchParams: Promise<{ liberada?: string }> }) {
  await exigirEquipe();
  const { liberada } = await searchParams;
  const sb = await supabaseServidor();
  const [pedidos, semAcesso, nova] = await Promise.all([
    sb.from('pedidos_acesso').select('id, nome, email, nascimento, altura_cm, peso_kg, criado_em').is('recusado_em', null).order('criado_em'),
    sb.from('usuarios').select('id, nome, email').eq('perfil', 'aluna').eq('ativo', true).is('auth_user_id', null).order('nome'),
    liberada ? sb.from('usuarios').select('id, nome').eq('id', liberada).maybeSingle() : null,
  ]);
  const lista = (pedidos.data ?? []) as Pedido[];
  const alunas = semAcesso.data ?? [];
  const hoje = new Date();

  return (
    <div className="mx-auto max-w-3xl">
      <AtualizarSozinha segundos={30} />
      <Voltar href="/gestao/alunas">Alunas</Voltar>
      <Titulo>Pedidos de acesso</Titulo>
      <p className="-mt-4 mb-6 text-sm text-suave">Pessoas que entraram com o Google e ainda não têm cadastro com o mesmo e-mail.</p>
      {nova?.data && (
        <p role="status" className="mb-4 rounded-xl bg-green-500/15 p-3 text-sm text-green-300">
          {nova.data.nome} já pode usar o app.{' '}
          <Link href={`/gestao/alunas/${nova.data.id}/editar`} className="font-bold underline">Conferir cadastro</Link>
        </p>
      )}
      {pedidos.error && <p className="text-red-400">{pedidos.error.message}</p>}
      {lista.length === 0 && !pedidos.error ? (
        <Vazio>Nenhum pedido esperando.</Vazio>
      ) : (
        <ul className="flex flex-col gap-4">
          {lista.map((p) => {
            const idade = p.nascimento ? idadeEm(p.nascimento, hoje) : null;
            const parecida = cadastroParecido(p, alunas);
            return (
              <li key={p.id}>
                <Cartao className="flex flex-col gap-4">
                  <div>
                    <p className="flex flex-wrap items-center gap-2 text-lg font-bold [overflow-wrap:anywhere]">
                      {p.nome} {idade !== null && idade < 18 && <Selo cor="alerta">menor de idade</Selo>}
                    </p>
                    <p className="text-sm text-suave [overflow-wrap:anywhere]">{p.email}</p>
                    <p className="text-sm text-suave">
                      {[
                        idade !== null && `${idade} anos`,
                        p.altura_cm && `${Number(p.altura_cm).toLocaleString('pt-BR')} cm`,
                        p.peso_kg && `${Number(p.peso_kg).toLocaleString('pt-BR')} kg`,
                        `pediu em ${QUANDO.format(new Date(p.criado_em))}`,
                      ].filter(Boolean).join(' · ')}
                    </p>
                  </div>
                  <FormAcao key={parecida?.id ?? ''} acao={aprovarPedido.bind(null, p.id)} rotulo="Liberar acesso" rotuloEnviando="Liberando…" className="flex flex-col gap-4" manter>
                    <Campo
                      rotulo="Ela já tem cadastro?"
                      dica={parecida ? `Parece ser ${parecida.nome}. Confira antes de liberar.` : 'Se já tiver, escolha o nome para não criar outro cadastro.'}
                    >
                      <select name="usuario" defaultValue={parecida?.id ?? ''} className={classeCampo}>
                        <option value="">Não, criar aluna nova</option>
                        {alunas.map((a) => (
                          <option key={a.id} value={a.id}>{a.nome}</option>
                        ))}
                      </select>
                    </Campo>
                  </FormAcao>
                  <FormAcao
                    acao={recusarPedido.bind(null, p.id)}
                    rotulo="Recusar"
                    rotuloEnviando="Recusando…"
                    perigo
                    className="border-t border-borda pt-4"
                    confirmar={`Recusar o pedido de ${p.nome}? Os dados do pedido são apagados.`}
                  />
                </Cartao>
              </li>
            );
          })}
        </ul>
      )}
      <p className="mt-6 text-sm text-suave">
        A lista mostra só alunas ativas que ainda não têm acesso ao app. Recusou por engano? Cadastre a aluna com o mesmo e-mail e ela entra direto.
      </p>
    </div>
  );
}
