'use client';
import { useActionState, useState } from 'react';
import { entrar } from './actions';

export function FormularioLogin({ volta }: { volta: string }) {
  const [estado, acao, enviando] = useActionState(entrar, undefined);
  const [ver, setVer] = useState(false);
  return (
    <form action={acao} className="flex flex-col gap-4">
      <input type="hidden" name="volta" value={volta} />
      <label className="flex flex-col gap-1 text-sm font-semibold">
        E-mail
        <input name="email" type="email" autoComplete="email" required
          className="h-12 rounded-xl border border-borda bg-superficie px-4 text-base font-normal" />
      </label>
      <div className="flex flex-col gap-1">
        <label htmlFor="senha" className="text-sm font-semibold">Senha</label>
        <div className="relative">
          <input id="senha" name="senha" type={ver ? 'text' : 'password'} autoComplete="current-password" autoCapitalize="none" required
            className="h-12 w-full rounded-xl border border-borda bg-superficie pl-4 pr-24 text-base" />
          <button type="button" onClick={() => setVer(!ver)} aria-controls="senha"
            className="absolute inset-y-0 right-0 px-4 text-sm font-semibold text-suave">
            {ver ? 'Ocultar' : 'Mostrar'}
          </button>
        </div>
      </div>
      {estado?.erro && <p role="alert" className="text-sm text-red-400">{estado.erro}</p>}
      <button type="submit" disabled={enviando}
        className="h-12 rounded-xl bg-rosa font-bold text-fundo disabled:opacity-60">
        {enviando ? 'Entrando…' : 'Entrar'}
      </button>
      <p className="text-center text-sm text-suave">Esqueceu a senha? Peça um novo link de acesso na recepção.</p>
    </form>
  );
}
