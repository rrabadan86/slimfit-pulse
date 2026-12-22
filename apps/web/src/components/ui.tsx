import Link from 'next/link';

/** Peças visuais da gestão (Tailwind, paleta do mockup). */

export const classeCampo =
  'h-11 w-full rounded-xl border border-borda bg-fundo px-3 text-base font-normal text-texto outline-none focus:border-rosa disabled:opacity-60';

export function Titulo({ children, acao }: { children: React.ReactNode; acao?: React.ReactNode }) {
  return (
    <div className="mb-6 flex flex-wrap items-center justify-between gap-4">
      <h1 className="min-w-0 text-2xl font-bold sm:text-3xl">{children}</h1>
      {acao}
    </div>
  );
}

/** Link "← Alunas" no topo das páginas internas, com altura boa para o dedo. */
export function Voltar({ href, children }: { href: string; children: React.ReactNode }) {
  return (
    <Link href={href} className="-mt-3 mb-1 flex min-h-11 w-fit items-center pr-4 text-sm text-suave hover:text-texto">
      ← {children}
    </Link>
  );
}

/** Campo de arquivo com a cara dos outros botões. */
export const classeArquivo =
  'w-full text-sm text-suave file:mr-3 file:h-11 file:cursor-pointer file:rounded-xl file:border file:border-solid file:border-borda file:bg-fundo file:px-4 file:text-sm file:font-bold file:text-texto';

/** "terça-feira, 22/12" → "Terça-feira, 22/12". */
export const maiuscula = (t: string) => t.charAt(0).toUpperCase() + t.slice(1);

export function Cartao({ children, className = '' }: { children: React.ReactNode; className?: string }) {
  return <section className={`rounded-2xl border border-borda bg-superficie p-4 sm:p-6 ${className}`}>{children}</section>;
}

export function BotaoLink({ href, children, destaque = false }: { href: string; children: React.ReactNode; destaque?: boolean }) {
  return (
    <Link
      href={href}
      className={`inline-flex h-11 items-center rounded-xl px-5 text-sm font-bold ${
        destaque ? 'bg-rosa text-fundo' : 'border border-borda hover:bg-fundo'
      }`}
    >
      {children}
    </Link>
  );
}

export function Campo({ rotulo, dica, children }: { rotulo: string; dica?: string; children: React.ReactNode }) {
  return (
    <label className="flex flex-col gap-1 text-sm font-semibold">
      {rotulo}
      {children}
      {dica && <span className="text-xs font-normal text-suave">{dica}</span>}
    </label>
  );
}

export function Selo({ children, cor = 'neutro' }: { children: React.ReactNode; cor?: 'neutro' | 'ok' | 'alerta' | 'rosa' }) {
  const cores = {
    neutro: 'bg-fundo text-suave border border-borda',
    ok: 'bg-green-500/15 text-green-400',
    alerta: 'bg-yellow-400/15 text-yellow-300',
    rosa: 'bg-rosa/15 text-rosa',
  };
  return <span className={`inline-block whitespace-nowrap rounded-full px-2.5 py-0.5 text-xs font-bold ${cores[cor]}`}>{children}</span>;
}

/** Foto da aluna ou iniciais. */
export function Avatar({ nome, url, tamanho = 40 }: { nome: string; url?: string | null; tamanho?: number }) {
  const iniciais = nome
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((p) => p[0]!.toUpperCase())
    .join('');
  return url ? (
    // eslint-disable-next-line @next/next/no-img-element
    <img src={url} alt="" width={tamanho} height={tamanho} className="shrink-0 rounded-full object-cover" style={{ width: tamanho, height: tamanho }} />
  ) : (
    <span
      aria-hidden
      className="inline-flex shrink-0 items-center justify-center rounded-full bg-rosa/20 font-bold text-rosa"
      style={{ width: tamanho, height: tamanho, fontSize: tamanho * 0.38 }}
    >
      {iniciais}
    </span>
  );
}

export function Vazio({ children }: { children: React.ReactNode }) {
  return <p className="rounded-2xl border border-dashed border-borda p-8 text-center text-suave">{children}</p>;
}
