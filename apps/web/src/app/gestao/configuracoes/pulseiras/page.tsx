import Link from 'next/link';
import { FormAcao } from '@/components/formulario';
import { BotaoLink, Titulo, Vazio } from '@/components/ui';
import { exigirAdmin } from '@/lib/gestao';
import { supabaseServidor } from '@/lib/supabase/server';
import { restaurarPulseira } from './actions';
import { TabelaPulseiras, type Pulseira } from './tabela';

const DIA = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeZone: 'America/Sao_Paulo' });

export default async function Pulseiras({ searchParams }: { searchParams: Promise<{ ver?: string; aviso?: string }> }) {
  await exigirAdmin();
  const { ver, aviso } = await searchParams;
  const arquivadas = ver === 'arquivadas';
  const sb = await supabaseServidor();
  const { data } = await sb.from('pulseiras_resumo').select('*').order('numero');
  const todas = (data ?? []) as Pulseira[];
  const emUso = todas.filter((p) => !p.arquivada_em);
  const arquivo = todas.filter((p) => p.arquivada_em);

  const abas = [
    { href: '/gestao/configuracoes/pulseiras', rotulo: `Em uso (${emUso.length})`, ativa: !arquivadas },
    { href: '/gestao/configuracoes/pulseiras?ver=arquivadas', rotulo: `Arquivadas (${arquivo.length})`, ativa: arquivadas },
  ];

  return (
    <>
      <Titulo acao={<BotaoLink href="/gestao/configuracoes/pulseiras/nova" destaque>+ Nova pulseira</BotaoLink>}>Pulseiras</Titulo>
      <nav className="mb-4 flex w-fit gap-1 rounded-xl border border-borda p-1">
        {abas.map((a) => (
          <Link
            key={a.href}
            href={a.href}
            className={`flex min-h-10 items-center rounded-lg px-3 text-sm font-semibold ${a.ativa ? 'bg-rosa text-fundo' : 'text-suave'}`}
          >
            {a.rotulo}
          </Link>
        ))}
      </nav>
      {aviso && !arquivadas && <p className="mb-3 text-sm font-semibold text-green-400">{aviso}</p>}

      {!arquivadas &&
        (emUso.length === 0 ? <Vazio>Nenhuma pulseira cadastrada.</Vazio> : <TabelaPulseiras lista={emUso} />)}

      {arquivadas &&
        (arquivo.length === 0 ? (
          <Vazio>Nenhuma pulseira arquivada.</Vazio>
        ) : (
          <ul className="divide-y divide-borda rounded-2xl border border-borda bg-superficie">
            {arquivo.map((p) => (
              <li key={p.id} className="flex flex-wrap items-center gap-4 px-4 py-3">
                <span className="w-12 text-lg font-bold">{p.numero}</span>
                <div className="min-w-48 flex-1">
                  <p className="font-semibold">{p.modelo}</p>
                  <p className="text-xs text-suave">
                    Arquivada em {DIA.format(new Date(p.arquivada_em!))}
                    {p.ultima_aluna && ` · última aluna: ${p.ultima_aluna}`}
                    {p.ble_id && ` · BLE ${p.ble_id}`}
                  </p>
                </div>
                <FormAcao acao={restaurarPulseira.bind(null, p.id)} rotulo="Restaurar" rotuloEnviando="Restaurando…" className="flex items-center gap-3" />
              </li>
            ))}
          </ul>
        ))}

      <p className="mt-4 text-sm text-suave">
        {arquivadas
          ? 'Arquivadas são pulseiras excluídas que já tinham sido usadas em aulas: o histórico continua nos relatórios. Elas não aparecem na TV nem no app das alunas.'
          : 'Marque as caixinhas para excluir várias de uma vez. Pulseira nunca usada é apagada; se já foi usada em aulas, é arquivada e o histórico fica. Bateria e último sinal vêm da TV da sala. Os que dizem de quem é o sensor são próprios das alunas, com número a partir de 100. Clique no número para ver o histórico de uso (quem usou, em que turma e o último batimento).'}
      </p>
    </>
  );
}
