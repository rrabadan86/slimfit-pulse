import { blocosDoTermo } from '@/lib/termo';

/** Destaca o que ainda falta preencher. */
const comLacunas = (t: string) =>
  t.split(/(\[a preencher: [^\]]+\])/).map((p, i) => (i % 2 ? <mark key={i} className="rounded bg-yellow-300 px-1 text-stone-900">{p.slice(1, -1)}</mark> : p));

/** Texto do termo com títulos, listas e parágrafos. */
export function TextoTermo({ texto }: { texto: string }) {
  return (
    <div className="flex flex-col gap-3 text-[15px] leading-relaxed">
      {blocosDoTermo(texto).map((b, i) =>
        b.tipo === 'titulo' ? (
          <h2 key={i} className="mt-2 font-bold">{b.texto}</h2>
        ) : b.tipo === 'lista' ? (
          <ul key={i} className="flex list-disc flex-col gap-1.5 pl-5">
            {b.itens.map((t, j) => <li key={j}>{comLacunas(t)}</li>)}
          </ul>
        ) : (
          <p key={i}>{comLacunas(b.texto)}</p>
        ),
      )}
    </div>
  );
}
