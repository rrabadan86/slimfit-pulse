import { confirmarAcesso } from './actions';

export const dynamic = 'force-dynamic';

/**
 * Destino do link de acesso gerado na gestão (convite ou nova senha).
 * O token só é usado quando a pessoa toca no botão: a prévia de link do WhatsApp
 * (que abre o endereço sozinha) não gasta o link antes da aluna.
 */
export default async function Confirmar({ searchParams }: { searchParams: Promise<{ token_hash?: string; type?: string }> }) {
  const { token_hash = '', type = '' } = await searchParams;
  const valido = Boolean(token_hash) && (type === 'invite' || type === 'recovery');
  return (
    <main className="mx-auto flex min-h-dvh max-w-sm flex-col justify-center gap-8 px-6">
      <div>
        <p className="text-2xl font-bold text-rosa">slimfit</p>
        <h1 className="mt-2 text-3xl font-bold">{type === 'recovery' ? 'Nova senha' : 'Bem-vinda!'}</h1>
        <p className="mt-2 text-suave">
          {valido ? 'Toque no botão para criar sua senha e entrar no app.' : 'Este link está incompleto. Peça um novo na recepção da SlimFit.'}
        </p>
      </div>
      {valido && (
        <form action={confirmarAcesso}>
          <input type="hidden" name="token_hash" value={token_hash} />
          <input type="hidden" name="type" value={type} />
          <button type="submit" className="h-14 w-full rounded-2xl bg-rosa text-lg font-bold text-white">
            Criar minha senha
          </button>
        </form>
      )}
    </main>
  );
}
