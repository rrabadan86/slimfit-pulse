import Link from 'next/link';
import { idadeEm } from '@slimfit/shared';
import { Avatar, BotaoLink, Selo, Titulo, Vazio, classeCampo } from '@/components/ui';
import { exigirEquipe } from '@/lib/gestao';
import { AvisoPedidos } from './avisoPedidos';
import { quandoApaga } from '@/lib/exclusao';
import type { TermoAluna } from '@/lib/termo';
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
  inativa_desde: string | null;
  apagada_em: string | null;
};

export default async function Alunas({ searchParams }: { searchParams: Promise<{ q?: string; ver?: string }> }) {
  const eu = await exigirEquipe();
  const { q = '', ver = 'alunas' } = await searchParams;
  const sb = await supabaseServidor();
  let consulta = sb
    .from('usuarios')
    .select('id, nome, email, perfil, nascimento, fc_max, ativo, auth_user_id, foto_url, inativa_desde, apagada_em')
    .order('nome');
  consulta = ver === 'equipe' && eu.perfil === 'admin' ? consulta.neq('perfil', 'aluna') : consulta.eq('perfil', 'aluna');
  if (ver === 'inativas') consulta = consulta.eq('ativo', false);
  else consulta = consulta.eq('ativo', true);
  if (q.trim()) consulta = consulta.ilike('nome', `%${q.trim()}%`);
  const [{ data, error }, resTermos, pedidos] = await Promise.all([
    consulta,
    sb.rpc('gestao_termos'),
    sb.from('pedidos_acesso').select('id', { count: 'exact', head: true }).is('recusado_em', null),
  ]);
  const linhas = (data ?? []) as Linha[];
  const termos = new Map((resTermos.data as TermoAluna[] | null ?? []).map((t) => [t.usuario_id, t]));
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
      <AvisoPedidos n={pedidos.count ?? 0} />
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
                <span className="flex shrink-0 flex-col items-end gap-1 sm:flex-row">
                  {l.ativo && (l.auth_user_id ? <Selo cor="ok">com acesso</Selo> : <Selo>sem acesso</Selo>)}
                  {l.apagada_em ? <Selo>dados apagados</Selo> : l.inativa_desde ? <Selo cor="alerta">apaga {quandoApaga(l.inativa_desde, hoje)}</Selo> : <SelosTermo t={termos.get(l.id)} />}
                </span>
              </Link>
            </li>
          ))}
        </ul>
      )}
    </>
  );
}

/** Só o que pede atenção: aceito não aparece na lista. */
function SelosTermo({ t }: { t?: TermoAluna }) {
  if (t?.exclusao_pedida_em) return <Selo cor="alerta">pediu exclusão</Selo>;
  if (t?.situacao === 'pendente') return <Selo cor="alerta">termo pendente</Selo>;
  if (t?.situacao === 'revogado') return <Selo>sem pulseira</Selo>;
  return null;
}
