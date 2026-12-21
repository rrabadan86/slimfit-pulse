'use client';
import { useActionState } from 'react';
import { entrar } from './actions';

export function FormularioLogin({ volta }: { volta: string }) {
  const [estado, acao, enviando] = useActionState(entrar, undefined);
  return (
    <form action={acao} className="flex flex-col gap-4">
      <input type="hidden" name="volta" value={volta} />
      <label className="flex flex-col gap-1 text-sm font-semibold">
        E-mail
        <input name="email" type="email" autoComplete="email" required
          className="h-12 rounded-xl border border-borda bg-superficie px-4 text-base font-normal" />
      </label>
      <label className="flex flex-col gap-1 text-sm font-semibold">
        Senha
        <input name="senha" type="password" autoComplete="current-password" required
          className="h-12 rounded-xl border border-borda bg-superficie px-4 text-base font-normal" />
      </label>
      {estado?.erro && <p role="alert" className="text-sm text-red-400">{estado.erro}</p>}
      <button type="submit" disabled={enviando}
        className="h-12 rounded-xl bg-rosa font-bold text-fundo disabled:opacity-60">
        {enviando ? 'Entrando…' : 'Entrar'}
      </button>
    </form>
  );
}
