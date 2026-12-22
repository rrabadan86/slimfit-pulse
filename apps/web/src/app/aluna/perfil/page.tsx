import { redirect } from 'next/navigation';
import { Avatar } from '@/components/ui';
import { urlsDasFotos } from '@/lib/fotos';
import { usuarioAtual } from '@/lib/supabase/server';

export const dynamic = 'force-dynamic';

/** Perfil da aluna: quem está logada e sair (D44). */
export default async function Perfil() {
  const u = await usuarioAtual();
  if (!u) redirect('/login?volta=/aluna/perfil');
  const fotos = await urlsDasFotos([u.foto_url]);
  return (
    <>
      <h1 className="text-2xl font-bold">Perfil</h1>
      <section className="flex items-center gap-4 rounded-3xl bg-superficie p-5">
        <Avatar nome={u.nome} url={fotos.get(u.foto_url ?? '')} tamanho={64} />
        <div className="min-w-0">
          <p className="text-lg font-bold">{u.nome}</p>
          <p className="text-sm text-suave">Para mudar seus dados ou a foto, fale com a professora.</p>
        </div>
      </section>
      <form action="/sair" method="post">
        <button type="submit" className="h-12 w-full rounded-2xl border border-borda text-sm font-bold text-suave">
          Sair do app
        </button>
      </form>
    </>
  );
}
