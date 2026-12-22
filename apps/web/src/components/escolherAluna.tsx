'use client';
import { useEffect, useId, useRef, useState } from 'react';
import { classeCampo } from '@/components/ui';
import { buscarNome } from '@/lib/busca';

type Opcao = { id: string; nome: string };

/** Campo de formulário para escolher uma aluna digitando o nome (D59). Manda o id em `name`. */
export function EscolherAluna({ name, rotulo, alunas, inicial = '', obrigatoria = false, dica, vazio = 'Digite o nome' }: {
  name: string; rotulo: string; alunas: Opcao[]; inicial?: string; obrigatoria?: boolean; dica?: string;
  /** Texto do campo vazio. */
  vazio?: string;
}) {
  const [id, setId] = useState(inicial);
  const [texto, setTexto] = useState('');
  const [aberta, setAberta] = useState(false);
  const [marcada, setMarcada] = useState(0);
  const campo = useRef<HTMLInputElement>(null);
  const lista = useRef<HTMLUListElement>(null);
  const base = useId();
  // Depois de entrar na aula ela sai das opções, e o campo volta a ficar livre.
  const escolhida = alunas.find((a) => a.id === id);
  const achadas = buscarNome(alunas, texto);

  // Nome digitado sem escolher ninguém não pode ser enviado como se fosse "nenhuma".
  useEffect(() => {
    campo.current?.setCustomValidity(texto.trim() ? 'Toque num nome da lista.' : obrigatoria ? 'Escolha a aluna.' : '');
  }, [texto, obrigatoria, escolhida]);

  const escolher = (a: Opcao | undefined) => {
    if (!a) return;
    setId(a.id);
    setTexto('');
    setAberta(false);
  };
  const mover = (i: number) => {
    const novo = Math.max(0, Math.min(achadas.length - 1, i));
    setAberta(true);
    setMarcada(novo);
    lista.current?.children[novo]?.scrollIntoView({ block: 'nearest' });
  };

  return (
    <div className="flex flex-col gap-1 text-sm font-semibold">
      <label htmlFor={base}>{rotulo}</label>
      <input type="hidden" name={name} value={escolhida?.id ?? ''} />
      {escolhida ? (
        <div className={`${classeCampo} flex items-center justify-between gap-3 !border-rosa`}>
          <span id={base} className="min-w-0 truncate font-semibold">{escolhida.nome}</span>
          <button
            type="button"
            className="min-h-10 shrink-0 text-sm font-bold text-rosa"
            onClick={() => { setId(''); setMarcada(0); setTimeout(() => campo.current?.focus()); }}
          >
            Trocar
          </button>
        </div>
      ) : (
        <div onBlur={(e) => { if (!e.currentTarget.contains(e.relatedTarget)) setAberta(false); }}>
          <input
            ref={campo} id={base} type="text" value={texto} placeholder={vazio} className={classeCampo}
            autoComplete="off" autoCorrect="off" spellCheck={false}
            role="combobox" aria-expanded={aberta} aria-controls={`${base}-l`} aria-autocomplete="list"
            aria-activedescendant={aberta && achadas[marcada] ? `${base}-${marcada}` : undefined}
            onFocus={() => setAberta(true)}
            onClick={() => setAberta(true)}
            onChange={(e) => { setTexto(e.target.value); setMarcada(0); setAberta(true); }}
            onKeyDown={(e) => {
              if (e.key === 'ArrowDown') { e.preventDefault(); mover(aberta ? marcada + 1 : 0); }
              else if (e.key === 'ArrowUp') { e.preventDefault(); mover(marcada - 1); }
              else if (e.key === 'Enter' && aberta) { e.preventDefault(); escolher(achadas[marcada]); }
              else if (e.key === 'Escape') setAberta(false);
            }}
          />
          {aberta && (
            <ul ref={lista} id={`${base}-l`} role="listbox" aria-label={rotulo} className="mt-1 max-h-64 overflow-y-auto rounded-xl border border-borda bg-fundo p-1">
              {achadas.map((a, i) => (
                <li
                  key={a.id} id={`${base}-${i}`} role="option" aria-selected={i === marcada} tabIndex={-1}
                  onClick={() => escolher(a)} onPointerMove={() => setMarcada(i)}
                  className={`flex min-h-11 cursor-pointer items-center rounded-lg px-3 py-2 font-semibold leading-tight ${i === marcada ? 'bg-rosa/20' : ''}`}
                >
                  {a.nome}
                </li>
              ))}
              {achadas.length === 0 && (
                <li className="px-3 py-3 font-normal text-suave">{alunas.length === 0 ? 'Nenhuma aluna para escolher.' : 'Ninguém com esse nome.'}</li>
              )}
            </ul>
          )}
        </div>
      )}
      {dica && <span className="text-xs font-normal text-suave">{dica}</span>}
    </div>
  );
}
