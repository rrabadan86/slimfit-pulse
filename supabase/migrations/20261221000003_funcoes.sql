-- Funções de negócio expostas pela API (RPC).
-- A regra da "aula da vez" espelha packages/shared/src/aulaDaVez.ts (D1).

-- Gera as aulas da grade para um intervalo de datas (idempotente).
create or replace function public.gerar_aulas(p_academia uuid, p_de date, p_ate date)
returns integer language plpgsql security invoker set search_path = '' as $$
declare n integer;
begin
  insert into public.aulas (academia_id, grade_id, sala_id, tipo_aula_id, data, inicio_previsto, duracao_min)
  select g.academia_id, g.id, g.sala_id, g.tipo_aula_id, d::date,
         (d::date + g.hora_inicio) at time zone a.fuso, g.duracao_min
  from public.grades g
  join public.academias a on a.id = g.academia_id
  cross join generate_series(p_de, p_ate, interval '1 day') d
  where g.academia_id = p_academia and g.ativa
    and extract(dow from d)::smallint = any (g.dias_semana)
  on conflict (grade_id, data) do nothing;
  get diagnostics n = row_count;
  return n;
end $$;

-- Aula da vez de uma sala. estado: em_andamento | aberta | fechada (sem linha = nenhuma).
-- `proxima_id` só vem preenchido em em_andamento: é a próxima, trancada pela regra 3.
create or replace function public.aula_da_vez(p_sala uuid, p_agora timestamptz default now())
returns table (aula_id uuid, estado text, abre_em timestamptz, proxima_id uuid)
language plpgsql stable security invoker set search_path = '' as $$
declare
  andamento public.aulas;
  prox public.aulas;
begin
  select * into andamento from public.aulas
   where sala_id = p_sala and status = 'em_andamento'
   order by coalesce(iniciada_em, inicio_previsto) limit 1;

  select * into prox from public.aulas
   where sala_id = p_sala and status = 'agendada'
     and inicio_previsto + make_interval(mins => duracao_min) > p_agora
     and (andamento.id is null or id <> andamento.id)
   order by inicio_previsto limit 1;

  if andamento.id is not null then
    return query select andamento.id, 'em_andamento'::text, null::timestamptz, prox.id;
  elsif prox.id is not null then
    return query select prox.id,
      case when p_agora >= prox.inicio_previsto - interval '15 minutes' then 'aberta' else 'fechada' end,
      prox.inicio_previsto - interval '15 minutes', null::uuid;
  end if;
end $$;

-- Pulseiras para a grade do app da aluna: só ativas; estado livre | em_uso | minha.
-- Não revela qual aluna está com cada pulseira.
create or replace function public.pulseiras_da_aula(p_aula uuid)
returns table (pulseira_id uuid, numero smallint, estado text)
language plpgsql stable security definer set search_path = '' as $$
declare
  eu public.usuarios := app.usuario_atual();
  a public.aulas;
begin
  select * into a from public.aulas where id = p_aula;
  if a.id is null or eu.id is null or a.academia_id <> eu.academia_id then
    raise exception 'aula não encontrada' using errcode = 'no_data_found';
  end if;
  return query
    select p.id, p.numero,
      case
        when exists (select 1 from public.participacoes x where x.aula_id = p_aula and x.pulseira_id = p.id and x.usuario_id = eu.id) then 'minha'
        when exists (select 1 from public.participacoes x where x.pulseira_id = p.id
                       and (x.aula_id = p_aula or x.aula_status = 'em_andamento')) then 'em_uso'
        else 'livre'
      end
    from public.pulseiras p
    where p.academia_id = a.academia_id and p.status = 'ativa'
    order by p.numero;
end $$;

-- A aluna vincula a própria pulseira à aula da vez (SPEC → Vinculação 1–5).
-- Se já estiver vinculada a essa aula, troca de pulseira.
create or replace function public.vincular_pulseira(p_aula uuid, p_pulseira uuid)
returns public.participacoes
language plpgsql volatile security definer set search_path = '' as $$
declare
  eu public.usuarios := app.usuario_atual();
  a public.aulas;
  p public.pulseiras;
  vez record;
  vagas smallint;
  ocupadas integer;
  resultado public.participacoes;
begin
  if eu.id is null or eu.perfil <> 'aluna' then
    raise exception 'só alunas vinculam pulseira pelo app' using errcode = 'insufficient_privilege';
  end if;

  select * into a from public.aulas where id = p_aula for update;
  if a.id is null or a.academia_id <> eu.academia_id then
    raise exception 'aula não encontrada' using errcode = 'no_data_found';
  end if;

  select * into vez from public.aula_da_vez(a.sala_id);
  if vez.aula_id is distinct from a.id or vez.estado not in ('aberta', 'em_andamento') then
    raise exception 'vinculação fechada para esta aula' using errcode = 'check_violation';
  end if;

  select * into p from public.pulseiras where id = p_pulseira;
  if p.id is null or p.academia_id <> eu.academia_id or p.status <> 'ativa' then
    raise exception 'pulseira indisponível' using errcode = 'check_violation';
  end if;
  if exists (select 1 from public.participacoes x
              where x.pulseira_id = p.id and x.usuario_id <> eu.id
                and (x.aula_id = a.id or x.aula_status = 'em_andamento')) then
    raise exception 'pulseira % já está em uso', p.numero using errcode = 'unique_violation';
  end if;

  update public.participacoes set pulseira_id = p.id, vinculada_em = now()
   where aula_id = a.id and usuario_id = eu.id
  returning * into resultado;
  if resultado.id is not null then
    return resultado;
  end if;

  select g.vagas into vagas from public.grades g where g.id = a.grade_id;
  select count(*) into ocupadas from public.participacoes where aula_id = a.id;
  if ocupadas >= vagas then
    raise exception 'turma cheia (% vagas)', vagas using errcode = 'check_violation';
  end if;

  insert into public.participacoes (academia_id, aula_id, usuario_id, pulseira_id)
  values (a.academia_id, a.id, eu.id, p.id)
  returning * into resultado;
  return resultado;
end $$;

-- A aluna desfaz o vínculo enquanto a aula ainda não começou.
create or replace function public.desvincular_pulseira(p_aula uuid)
returns boolean language plpgsql volatile security definer set search_path = '' as $$
declare
  eu uuid := app.usuario_atual_id();
  n integer;
begin
  delete from public.participacoes
   where aula_id = p_aula and usuario_id = eu and aula_status = 'agendada';
  get diagnostics n = row_count;
  return n > 0;
end $$;

-- Início e fim manuais, pela professora (ou pela TV, com conta de coach — D11).
create or replace function public.iniciar_aula(p_aula uuid)
returns public.aulas language plpgsql volatile security invoker set search_path = '' as $$
declare r public.aulas;
begin
  update public.aulas set status = 'em_andamento', iniciada_em = now()
   where id = p_aula and status = 'agendada'
  returning * into r;
  if r.id is null then
    raise exception 'aula não está agendada ou não existe' using errcode = 'check_violation';
  end if;
  return r;
end $$;

create or replace function public.finalizar_aula(p_aula uuid)
returns public.aulas language plpgsql volatile security invoker set search_path = '' as $$
declare r public.aulas;
begin
  update public.aulas set status = 'finalizada', finalizada_em = now()
   where id = p_aula and status = 'em_andamento'
  returning * into r;
  if r.id is null then
    raise exception 'aula não está em andamento ou não existe' using errcode = 'check_violation';
  end if;
  return r;
end $$;

revoke execute on function public.gerar_aulas, public.aula_da_vez, public.pulseiras_da_aula,
  public.vincular_pulseira, public.desvincular_pulseira, public.iniciar_aula, public.finalizar_aula
  from anon, public;
grant execute on function public.gerar_aulas, public.aula_da_vez, public.pulseiras_da_aula,
  public.vincular_pulseira, public.desvincular_pulseira, public.iniciar_aula, public.finalizar_aula
  to authenticated;
