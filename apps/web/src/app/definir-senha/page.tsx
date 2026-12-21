import Link from 'next/link';
import { FormAcao } from '@/components/formulario';
import { Campo, classeCampo } from '@/components/ui';
import { supabaseServidor, usuarioAtual } from '@/lib/supabase/server';
import { definirSenha } from './actions';

export default async function DefinirSenha() {
  const sb = await supabaseServidor();
  const { data } = await sb.auth.getUser();
  const u = data.user ? await usuarioAtual() : null;
  return (
    <main className="mx-auto flex min-h-dvh max-w-sm flex-col justify-center gap-8 px-6">
      <div>
        <p className="text-2xl font-bold text-rosa">slimfit</p>
        <h1 className="mt-2 text-3xl font-bold">Criar sua senha</h1>
        {u && <p className="mt-2 text-suave">Olá, {u.nome.split(' ')[0]}! Escolha a senha para entrar no app.</p>}
      </div>
      {data.user ? (
        <FormAcao acao={definirSenha} rotulo="Salvar senha" className="flex flex-col gap-4">
          <p className="text-sm text-suave">Login: {data.user.email}</p>
          <Campo rotulo="Nova senha" dica="Pelo menos 8 caracteres.">
            <input name="senha" type="password" autoComplete="new-password" minLength={8} required className={classeCampo} />
          </Campo>
          <Campo rotulo="Repita a senha">
            <input name="confirmacao" type="password" autoComplete="new-password" minLength={8} required className={classeCampo} />
          </Campo>
        </FormAcao>
      ) : (
        <p className="text-suave">
          Este link expirou ou já foi usado. Peça um novo na recepção da SlimFit, ou{' '}
          <Link href="/login" className="text-rosa underline">entre com sua senha</Link>.
        </p>
      )}
    </main>
  );
}
