import Link from 'next/link';
import { maiuscula } from '@/components/ui';
import { dataCurta, hora, lugarDe, nomeAula, num, semBatimentos, type AulaAluna } from '@/lib/aluna';

/** Uma aula feita, no Início e no Histórico: tocar abre o resumo. */
export function LinhaAula({ a, agora }: { a: AulaAluna; agora?: Date }) {
  return (
    <Link href={`/aluna/resumo/${a.aula_id}`} className="flex items-center gap-3 rounded-2xl bg-superficie px-4 py-3">
      <span className="min-w-0 flex-1">
        <span className="block font-semibold">{nomeAula(a.tipo, a.avulsa)} · {hora(a.inicio)}</span>
        <span suppressHydrationWarning className="block text-sm text-suave">{maiuscula(dataCurta(a.inicio, agora))}</span>
      </span>
      {semBatimentos(a) ? (
        <span className="text-right text-sm text-suave">Sem batimentos</span>
      ) : (
        <span className="text-right text-sm">
          <span className="block font-bold text-rosa">{lugarDe(a.posicao, a.turma)}</span>
          <span className="block text-suave">{Math.round(num(a.calorias))} kcal · {Math.round(num(a.pontos))} pts</span>
        </span>
      )}
      <span aria-hidden className="text-xl leading-none text-suave">›</span>
    </Link>
  );
}
