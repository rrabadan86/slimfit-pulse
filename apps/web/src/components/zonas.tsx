import { barrasZonas, minutos } from '@/lib/aluna';

const COR_ZONA = ['', 'bg-z1', 'bg-z2', 'bg-z3', 'bg-z4', 'bg-z5'];

/** Minutos em cada zona Z1–Z5, em barras; a zona-alvo fica em rosa. */
export function BarrasZonas({ minZona, zonaAlvo }: { minZona: Record<string, number | string> | null; zonaAlvo: number }) {
  return (
    <ul className="flex flex-col gap-3">
      {barrasZonas(minZona).map((z) => (
        <li key={z.zona} className="flex items-center gap-3">
          <span className={`w-8 text-sm font-bold ${z.zona === zonaAlvo ? 'text-rosa' : 'text-suave'}`}>Z{z.zona}</span>
          <span className="h-3 flex-1 overflow-hidden rounded-full bg-fundo">
            <span className={`block h-full rounded-full ${COR_ZONA[z.zona]}`} style={{ width: `${Math.max(z.min > 0 ? 3 : 0, z.fracao * 100)}%` }} />
          </span>
          <span className="w-14 text-right text-sm tabular-nums">{minutos(z.min)}</span>
        </li>
      ))}
    </ul>
  );
}
