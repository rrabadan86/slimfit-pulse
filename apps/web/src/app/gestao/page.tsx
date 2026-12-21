import Link from 'next/link';
import { Cartao, Titulo } from '@/components/ui';
import { exigirEquipe, hojeNoFuso } from '@/lib/gestao';
import { temChaveServico } from '@/lib/supabase/admin';
import { supabaseServidor } from '@/lib/supabase/server';

export default async function Gestao() {
  const u = await exigirEquipe();
  const sb = await supabaseServidor();
  const hoje = hojeNoFuso();
  const [alunas, aulasHoje, manutencao, ultimaAula] = await Promise.all([
    sb.from('usuarios').select('id', { count: 'exact', head: true }).eq('perfil', 'aluna').eq('ativo', true),
    sb.from('aulas').select('id', { count: 'exact', head: true }).eq('data', hoje),
    sb.from('pulseiras').select('id', { count: 'exact', head: true }).eq('status', 'manutencao').is('arquivada_em', null),
    sb.from('aulas').select('data').order('data', { ascending: false }).limit(1).maybeSingle(),
  ]);

  const numeros = [
    { rotulo: 'Alunas ativas', valor: alunas.count ?? 0, href: '/gestao/alunas' },
    { rotulo: 'Aulas hoje', valor: aulasHoje.count ?? 0, href: '/gestao/horarios' },
    { rotulo: 'Pulseiras em manutenção', valor: manutencao.count ?? 0, href: u.perfil === 'admin' ? '/gestao/configuracoes/pulseiras' : undefined },
  ];

  return (
    <>
      <Titulo>Olá, {u.nome.split(' ')[0]}</Titulo>
      {!temChaveServico() && (
        <p className="mb-6 rounded-xl bg-yellow-400/15 p-4 text-sm text-yellow-200">
          A chave de serviço do Supabase (<code>SUPABASE_SERVICE_ROLE_KEY</code>) não está configurada: dá para cadastrar,
          mas não para gerar o acesso das alunas ao app. Veja o README.
        </p>
      )}
      <div className="grid gap-4 sm:grid-cols-3">
        {numeros.map((n) => {
          const conteudo = (
            <Cartao className="h-full">
              <p className="text-4xl font-bold">{n.valor}</p>
              <p className="text-sm text-suave">{n.rotulo}</p>
            </Cartao>
          );
          return n.href ? (
            <Link key={n.rotulo} href={n.href} className="hover:opacity-90">
              {conteudo}
            </Link>
          ) : (
            <div key={n.rotulo}>{conteudo}</div>
          );
        })}
      </div>
      <p className="mt-6 text-sm text-suave">
        {ultimaAula.data
          ? `Aulas geradas até ${new Date(ultimaAula.data.data + 'T12:00').toLocaleDateString('pt-BR')}.`
          : 'Nenhuma aula gerada ainda: cadastre os horários e use "Gerar aulas".'}
      </p>
    </>
  );
}
