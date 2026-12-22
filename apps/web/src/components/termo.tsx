import { blocosDoTermo } from '@/lib/termo';

/** Texto do termo com títulos, listas e parágrafos. */
export function TextoTermo({ texto }: { texto: string }) {
  return (
    <div className="flex flex-col gap-3 text-[15px] leading-relaxed">
      {blocosDoTermo(texto).map((b, i) =>
        b.tipo === 'titulo' ? (
          <h2 key={i} className="mt-2 font-bold">{b.texto}</h2>
        ) : b.tipo === 'lista' ? (
          <ul key={i} className="flex list-disc flex-col gap-1.5 pl-5">
            {b.itens.map((t, j) => <li key={j}>{t}</li>)}
          </ul>
        ) : (
          <p key={i}>{b.texto}</p>
        ),
      )}
    </div>
  );
}
