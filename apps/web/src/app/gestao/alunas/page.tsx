import Link from 'next/link';
import { idadeEm } from '@slimfit/shared';
import { Avatar, BotaoLink, Selo, Titulo, Vazio, classeCampo } from '@/components/ui';
import { exigirEquipe } from '@/lib/gestao';
import { supabaseServidor } from '@/lib/supabase/server';
import { urlsDasFotos } from '@/lib/fotos';

type Linha = {
  id: string;
  nome: string;
  email: string | null;
  perfil: 'admin' | 'coach' | 'aluna';
  nascimento: string | null;
  fc_max: number | null;
  ativo: boolean;
  auth_user_id: string | null;
  foto_url: string | null;
};

export default async function Alunas({ searchParams }: { searchParams: Promise<{ q?: string; ver?: string }> }) {
  const eu = await exigirEquipe();
  const { q = '', ver = 'alunas' } = await searchParams;
  const sb = await supabaseServidor();
  let consulta = sb
    .from('usuarios')
    .select('id, nome, email, perfil, nascimento, fc_max, ativo, auth_user_id, foto_url')
    .order('nome');
  consulta = ver === 'equipe' && eu.perfil === 'admin' ? consulta.neq('perfil', 'aluna') : consulta.eq('perfil', 'aluna');
  if (ver === 'inativas') consulta = consulta.eq('ativo', false);
  else consulta = consulta.eq('ativo', true);
  if (q.trim()) consulta = consulta.ilike('nome', `%${q.trim()}%`);
  const { data, error } = await consulta;
  const linhas = (data ?? []) as Linha[];
  const fotos = await urlsDasFotos(linhas.map((l) => l.foto_url));
  const hoje = new Date();

  const abas = [
    { id: 'alunas', rotulo: 'Ativas' },
    { id: 'inativas', rotulo: 'Inativas' },
    ...(eu.perfil === 'admin' ? [{ id: 'equipe', rotulo: 'Equipe' }] : []),
  ];

  return (
    <>
      <Titulo acao={<BotaoLink href="/gestao/alunas/nova" destaque>+ Nova aluna</BotaoLink>}>Alunas</Titulo>
      <div className="mb-4 flex flex-wrap items-center gap-3">
        <nav className="flex gap-1 rounded-xl border border-borda p-1">
          {abas.map((a) => (
            <Link
              key={a.id}
              href={`/gestao/alunas?ver=${a.id}`}
              className={`flex min-h-10 items-center rounded-lg px-3 text-sm font-semibold ${ver === a.id ? 'bg-rosa text-fundo' : 'text-suave'}`}
            >
              {a.rotulo}
            </Link>
          ))}
        </nav>
        <form className="min-w-56 flex-1">
          <input type="hidden" name="ver" value={ver} />
          <input name="q" defaultValue={q} placeholder="Buscar pelo nome" className={`${classeCampo} max-w-sm`} />
        </form>
      </div>
      {error && <p className="text-red-400">{error.message}</p>}
      {linhas.length === 0 ? (
        <Vazio>{q ? 'Ninguém encontrado com esse nome.' : 'Nenhum cadastro aqui ainda.'}</Vazio>
      ) : (
        <ul className="divide-y divide-borda rounded-2xl border border-borda bg-superficie">
          {linhas.map((l) => (
            <li key={l.id}>
              <Link href={`/gestao/alunas/${l.id}`} className="flex items-center gap-3 px-4 py-3 hover:bg-fundo">
                <Avatar nome={l.nome} url={fotos.get(l.foto_url ?? '')} />
                <div className="min-w-0 flex-1">
                  <p className="line-clamp-2 font-semibold leading-tight">{l.nome}</p>
                  <p className="truncate text-sm text-suave">
                    {[
                      l.nascimento ? `${idadeEm(l.nascimento, hoje)} anos` : 'sem nascimento',
                      l.fc_max ? `FC máx ${l.fc_max}` : null,
                      l.email,
                    ]
                      .filter(Boolean)
                      .join(' · ')}
                  </p>
                </div>
                {l.perfil !== 'aluna' && <Selo cor="rosa">{l.perfil === 'admin' ? 'admin' : 'professora'}</Selo>}
                {l.auth_user_id ? <Selo cor="ok">com acesso</Selo> : <Selo>sem acesso</Selo>}
              </Link>
            </li>
          ))}
        </ul>
      )}
    </>
  );
}
