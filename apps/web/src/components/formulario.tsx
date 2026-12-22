'use client';
import { useActionState } from 'react';
import type { EstadoForm } from '@/lib/gestao';

type Acao = (estado: EstadoForm, form: FormData) => Promise<EstadoForm>;

/**
 * Formulário ligado a uma server action: mostra erro, confirmação e (para o
 * acesso da aluna) o link gerado, com botões de copiar e mandar pelo WhatsApp.
 */
export function FormAcao({
  acao,
  children,
  rotulo = 'Salvar',
  rotuloEnviando = 'Salvando…',
  className = 'flex flex-col gap-5',
  perigo = false,
  discreto = false,
  confirmar,
}: {
  acao: Acao;
  children?: React.ReactNode;
  rotulo?: string;
  rotuloEnviando?: string;
  className?: string;
  perigo?: boolean;
  /** Botão só com borda, para ações secundárias. */
  discreto?: boolean;
  confirmar?: string;
}) {
  const [estado, executar, enviando] = useActionState(acao, undefined);
  return (
    <form
      action={executar}
      className={className}
      onSubmit={(e) => {
        if (confirmar && !window.confirm(confirmar)) e.preventDefault();
      }}
    >
      {children}
      <div className="flex flex-wrap items-center gap-4">
        <button
          type="submit"
          disabled={enviando}
          className={`h-11 rounded-xl px-6 text-sm font-bold disabled:opacity-60 ${
            perigo ? 'border border-red-500/60 text-red-400 hover:bg-red-500/10' : discreto ? 'border border-borda text-texto hover:bg-fundo' : 'bg-rosa text-fundo'
          }`}
        >
          {enviando ? rotuloEnviando : rotulo}
        </button>
        {estado?.erro && (
          <p role="alert" className="text-sm font-semibold text-red-400">
            {estado.erro}
          </p>
        )}
        {estado?.ok && !estado.link && <p className="text-sm font-semibold text-green-400">{estado.ok}</p>}
      </div>
      {estado?.link && <LinkGerado link={estado.link} aviso={estado.ok} />}
    </form>
  );
}

function LinkGerado({ link, aviso }: { link: string; aviso?: string }) {
  const texto = `Olá! Este é o seu acesso ao app da SlimFit. Toque no link para criar a sua senha: ${link}`;
  return (
    <div className="flex flex-col gap-3 rounded-xl border border-rosa/50 bg-rosa/5 p-4">
      {aviso && <p className="text-sm font-semibold text-green-400">{aviso}</p>}
      <input readOnly value={link} className="h-10 rounded-lg border border-borda bg-fundo px-3 text-xs" onFocus={(e) => e.target.select()} />
      <div className="flex flex-wrap gap-3">
        <button
          type="button"
          onClick={() => navigator.clipboard.writeText(link)}
          className="h-10 rounded-lg border border-borda px-4 text-sm font-bold hover:bg-fundo"
        >
          Copiar link
        </button>
        <a
          href={`https://wa.me/?text=${encodeURIComponent(texto)}`}
          target="_blank"
          rel="noreferrer"
          className="inline-flex h-10 items-center rounded-lg bg-green-600 px-4 text-sm font-bold text-white"
        >
          Enviar pelo WhatsApp
        </a>
      </div>
      <p className="text-xs text-suave">O link vale por pouco tempo (padrão do Supabase: 1 hora) e só pode ser usado uma vez.</p>
    </div>
  );
}
