import Link from 'next/link';
import { redirect } from 'next/navigation';
import { AtualizarSozinha } from '@/components/atualizarSozinha';
import { CamposPessoa } from '@/components/camposPessoa';
import { FormAcao } from '@/components/formulario';
import { situacaoGoogle } from '@/lib/google';
import { supabaseServidor } from '@/lib/supabase/server';
import { pedirAcesso } from './actions';

export const dynamic = 'force-dynamic';

/** Quem entrou com Google e ainda não tem cadastro: pede acesso e acompanha a resposta (D52). */
export default async function PedirAcesso() {
  const sb = await supabaseServidor();
  const { data } = await sb.auth.getUser();
  if (!data.user) redirect('/login');
  const situacao = await situacaoGoogle(sb);
  if (situacao === 'ok') redirect('/');
  if (situacao === 'recepcao') redirect('/login');
  const { email, user_metadata: g } = data.user;
  const nome = String(g?.full_name ?? g?.name ?? '').slice(0, 120);

  return (
    <main className="mx-auto flex min-h-dvh max-w-sm flex-col justify-center gap-6 px-6 py-8">
      <p className="text-2xl font-bold text-rosa">slimfit</p>
      {situacao === 'sem_cadastro' ? (
        <>
          <div>
            <h1 className="text-3xl font-bold">Pedir acesso</h1>
            <p className="mt-2 text-suave">Preencha seus dados. A equipe da SlimFit confere e libera o seu acesso.</p>
          </div>
          <FormAcao acao={pedirAcesso} rotulo="Enviar pedido" rotuloEnviando="Enviando…" largo manter>
            <CamposPessoa valores={{ nome }} nascimento="obrigatorio" sexo />
            <p className="text-sm text-suave">
              Altura e peso são opcionais. Veja como cuidamos dos seus dados na{' '}
              <Link href="/privacidade" className="text-texto underline">política de privacidade</Link>.
            </p>
          </FormAcao>
        </>
      ) : situacao === 'pendente' ? (
        <div role="status">
          <AtualizarSozinha segundos={20} />
          <h1 className="text-3xl font-bold">Pedido enviado!</h1>
          <p className="mt-2 text-suave">Agora é só esperar a equipe da SlimFit liberar. Esta tela abre o app sozinha quando isso acontecer.</p>
          <p className="mt-4 rounded-2xl bg-superficie px-4 py-3 text-sm">Com pressa? Avise a professora ou a recepção.</p>
        </div>
      ) : (
        <div role="status">
          <h1 className="text-3xl font-bold">Acesso não liberado</h1>
          <p className="mt-2 text-suave">A equipe não liberou este pedido. Se você treina na SlimFit, fale com a recepção.</p>
        </div>
      )}
      <form action="/sair" method="post" className="flex flex-col items-center gap-1 text-center text-sm text-suave">
        <span className="[overflow-wrap:anywhere]">Você entrou como {email}</span>
        <button type="submit" className="min-h-11 px-4 font-semibold underline">Usar outra conta</button>
      </form>
    </main>
  );
}
