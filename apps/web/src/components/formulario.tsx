'use client';
import { startTransition, useActionState, useEffect, useRef } from 'react';
import { formatarCelular } from '@/lib/celular';
import type { EstadoForm } from '@/lib/gestao';
import { comRede } from '@/lib/semRede';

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
  largo = false,
  limpar = false,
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
  /** Botão na largura toda (app da aluna). */
  largo?: boolean;
  /** Limpa os campos quando dá certo, para o próximo (ex.: adicionar outra aluna). */
  limpar?: boolean;
  confirmar?: string;
}) {
  const [estado, executar, enviando] = useActionState(comRede(acao), undefined);
  const ref = useRef<HTMLFormElement>(null);
  useEffect(() => {
    if (limpar && estado?.ok) ref.current?.reset();
  }, [limpar, estado]);
  return (
    <form
      ref={ref}
      action={executar}
      className={className}
      onSubmit={(e) => {
        // Enviado pela `action`, o React limparia o formulário no fim: o erro apagava o que foi digitado, e as listas
        // voltavam ao valor antigo depois de salvar.
        e.preventDefault();
        if (confirmar && !window.confirm(confirmar)) return;
        const dados = new FormData(e.currentTarget);
        startTransition(() => executar(dados));
      }}
    >
      {children}
      <div className="flex flex-wrap items-center gap-4">
        <button
          type="submit"
          disabled={enviando}
          className={`${largo ? 'h-14 w-full rounded-2xl text-base' : 'h-11 rounded-xl text-sm'} px-6 font-bold disabled:opacity-60 ${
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
      {estado?.link && <LinkGerado link={estado.link} aviso={estado.ok} celular={estado.celular} />}
    </form>
  );
}

function LinkGerado({ link, aviso, celular }: { link: string; aviso?: string; celular?: string }) {
  const texto = `Olá! Este é o seu acesso ao app da SlimFit. Toque no link, confirme sua data de nascimento e os 4 últimos números deste celular e crie a sua senha: ${link}`;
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
          href={`https://wa.me/${celular ? `55${celular}` : ''}?text=${encodeURIComponent(texto)}`}
          target="_blank"
          rel="noreferrer"
          className="inline-flex h-10 items-center whitespace-nowrap rounded-lg bg-green-600 px-4 text-sm font-bold text-white"
        >
          Enviar pelo WhatsApp
        </a>
      </div>
      <p className="text-xs text-suave">{celular && `Abre a conversa com ${formatarCelular(celular)}. `}Vale por 24 horas e só pode ser usado uma vez. Gerar outro cancela este.</p>
    </div>
  );
}
