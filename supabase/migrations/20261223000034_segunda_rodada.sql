-- Segunda rodada de testes (D78 a D81).

-- ---------------------------------------------------------------------------
-- 1. Leitura rápida com histórico grande (D78)
-- As regras chamavam uma função por linha: com 2 anos de aulas o Início levava 3 s. Com (select ...) ela roda uma vez.
-- ---------------------------------------------------------------------------
create or replace function app.academia_da_equipe() returns uuid
language sql stable security definer set search_path = '' as $$
  select u.academia_id from public.usuarios u where u.auth_user_id = auth.uid() and u.ativo and u.perfil in ('admin', 'coach')
$$;

create or replace function app.academia_do_membro() returns uuid
language sql stable security definer set search_path = '' as $$
  select u.academia_id from public.usuarios u where u.auth_user_id = auth.uid() and u.ativo and u.perfil in ('admin', 'coach', 'aluna')
$$;

alter policy aulas_ler on public.aulas using (academia_id = (select app.academia_do_membro()));
alter policy participacoes_equipe on public.participacoes using (academia_id = (select app.academia_da_equipe()));
alter policy participacoes_ler_proprias on public.participacoes using (usuario_id = (select app.usuario_atual_id()));
alter policy leituras_equipe_ler on public.leituras_fc using (academia_id = (select app.academia_da_equipe()));
alter policy leituras_ler_proprias on public.leituras_fc using (exists (
  select 1 from public.participacoes p where p.id = leituras_fc.participacao_id and p.usuario_id = (select app.usuario_atual_id())));
alter policy usuarios_equipe_ler on public.usuarios using (academia_id = (select app.academia_da_equipe()));
alter policy pulseiras_equipe_ler on public.pulseiras using (academia_id = (select app.academia_da_equipe()));

-- ---------------------------------------------------------------------------
-- 2. Aula esquecida aberta não trava a seguinte (D79)
-- ---------------------------------------------------------------------------
/** Ficou aberta mais de 1 h depois do fim previsto: ninguém finalizou. */
create or replace function app.esquecida(a public.aulas, p_agora timestamptz default now()) returns boolean
language sql stable set search_path = '' as $$
  select a.status = 'em_andamento' and a.inicio_previsto + make_interval(mins => a.duracao_min) < p_agora - interval '1 hour'
$$;

/** Fecha as esquecidas da sala no fim previsto. Se a TV mandar os totais depois, eles entram. */
create or replace function app.fechar_esquecidas(p_sala uuid) returns void
language sql security definer set search_path = '' as $$
  update public.aulas a
     set status = 'finalizada', finalizada_em = greatest(a.iniciada_em, a.inicio_previsto + make_interval(mins => a.duracao_min))
   where a.sala_id = p_sala and a.status = 'em_andamento' and app.esquecida(a)
     and a.academia_id = app.academia_do_membro()
$$;

create or replace function public.aula_da_vez(p_sala uuid, p_agora timestamptz default now())
returns table (aula_id uuid, estado text, abre_em timestamptz, proxima_id uuid)
language plpgsql stable set search_path = '' as $$
declare
  andamento public.aulas;
  prox public.aulas;
begin
  select * into andamento from public.aulas a
   where a.sala_id = p_sala and a.status = 'em_andamento' and not app.esquecida(a, p_agora)
   order by coalesce(a.iniciada_em, a.inicio_previsto) limit 1;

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

create or replace function public.pulseiras_da_aula(p_aula uuid)
 returns TABLE(pulseira_id uuid, numero smallint, estado text, propria boolean)
 language plpgsql
 stable security definer
 set search_path = ''
as $$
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
                       and (x.aula_id = p_aula or x.aula_status = 'em_andamento' and not (select app.esquecida(o) from public.aulas o where o.id = x.aula_id))) then 'em_uso'
        else 'livre'
      end,
      p.dona_id is not null
    from public.pulseiras p
    where p.academia_id = a.academia_id and p.status = 'ativa' and p.arquivada_em is null
      and (p.dona_id is null or (p.dona_id = eu.id and (p.ble_id is not null or p.ant_id is not null)))
    order by p.numero;
end $$;

create or replace function public.vincular_pulseira(p_aula uuid, p_pulseira uuid)
 returns participacoes
 language plpgsql
 security definer
 set search_path = ''
as $$
declare
  eu public.usuarios := app.usuario_atual();
  a public.aulas;
  p public.pulseiras;
  vez record;
  vagas smallint;
  ocupadas integer;
  resultado public.participacoes;
begin
  if eu.id is null or not eu.treina then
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

  perform app.fechar_esquecidas(a.sala_id); -- solta as pulseiras presas nela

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

create or replace function public.equipe_vincular(p_aula uuid, p_usuario uuid, p_pulseira uuid)
 returns participacoes
 language plpgsql
 set search_path = ''
as $$
declare
  a public.aulas;
  u public.usuarios;
  p public.pulseiras;
  outra text;
  vagas smallint;
  ocupadas integer;
  resultado public.participacoes;
begin
  select * into a from public.aulas where id = p_aula for update;
  if a.id is null or not app.e_equipe(a.academia_id) then
    raise exception 'aula não encontrada' using errcode = 'no_data_found';
  end if;
  if a.status = 'cancelada' then
    raise exception 'esta aula foi cancelada' using errcode = 'check_violation';
  end if;
  if a.status = 'finalizada'
     or (a.status = 'agendada' and a.inicio_previsto + make_interval(mins => a.duracao_min) < now()) then
    raise exception 'esta aula já terminou' using errcode = 'check_violation';
  end if;

  select * into u from public.usuarios where id = p_usuario;
  if u.id is null or u.academia_id <> a.academia_id or not u.treina then
    raise exception 'aluna não encontrada' using errcode = 'no_data_found';
  end if;
  if not u.ativo then
    raise exception '% está inativa', u.nome using errcode = 'check_violation';
  end if;

  select * into p from public.pulseiras where id = p_pulseira;
  if p.id is null or p.academia_id <> a.academia_id or p.arquivada_em is not null then
    raise exception 'pulseira não encontrada' using errcode = 'no_data_found';
  end if;
  if p.status <> 'ativa' then
    raise exception 'pulseira % está em manutenção', p.numero using errcode = 'check_violation';
  end if;

  select uu.nome into outra from public.participacoes x join public.usuarios uu on uu.id = x.usuario_id
   where x.pulseira_id = p.id and x.usuario_id <> u.id
     and (x.aula_id = a.id or (x.aula_status = 'em_andamento' and a.status = 'em_andamento'))
   limit 1;
  if outra is not null then
    raise exception 'pulseira % já está com %', p.numero, outra using errcode = 'unique_violation';
  end if;

  update public.participacoes set pulseira_id = p.id, vinculada_em = now()
   where aula_id = a.id and usuario_id = u.id
  returning * into resultado;
  if resultado.id is not null then
    return resultado;
  end if;

  select g.vagas into vagas from public.grades g where g.id = a.grade_id;
  select count(*) into ocupadas from public.participacoes where aula_id = a.id;
  if ocupadas >= vagas then
    raise exception 'turma cheia (% vagas)', vagas using errcode = 'check_violation';
  end if;

  insert into public.participacoes (academia_id, aula_id, usuario_id, pulseira_id, aula_status)
  values (a.academia_id, a.id, u.id, p.id, a.status)
  returning * into resultado;
  return resultado;
end $$;

create or replace function public.tv_criar_aula_avulsa(p_sala uuid, p_tipo uuid, p_duracao_min integer DEFAULT 50, p_id uuid DEFAULT NULL::uuid, p_inicio timestamp with time zone DEFAULT NULL::timestamp with time zone)
 returns aulas
 language plpgsql
 set search_path = ''
as $$
declare
  s public.salas;
  t public.tipos_aula;
  fuso text;
  inicio timestamptz := date_trunc('minute', app.horario_da_tv(p_inicio));
  conflito public.aulas;
  r public.aulas;
begin
  select * into s from public.salas where id = p_sala;
  if s.id is null or not app.e_equipe(s.academia_id) then
    raise exception 'sala não encontrada' using errcode = 'no_data_found';
  end if;
  if p_id is not null then
    select * into r from public.aulas where id = p_id and sala_id = s.id;
    if r.id is not null then
      return r;
    end if;
  end if;
  select * into t from public.tipos_aula where id = p_tipo and academia_id = s.academia_id;
  if t.id is null then
    raise exception 'tipo de aula não encontrado' using errcode = 'no_data_found';
  end if;
  if p_duracao_min is null or p_duracao_min not between 10 and 240 then
    raise exception 'duração inválida' using errcode = 'check_violation';
  end if;
  select ac.fuso into fuso from public.academias ac where ac.id = s.academia_id;

  if p_inicio is null then
    perform app.fechar_esquecidas(s.id);
    if exists (select 1 from public.aulas where sala_id = s.id and status = 'em_andamento') then
      raise exception 'já tem uma aula em andamento nesta sala' using errcode = 'check_violation';
    end if;
    select * into conflito from public.aulas
     where sala_id = s.id and status = 'agendada'
       and inicio_previsto < inicio + make_interval(mins => p_duracao_min)
       and inicio_previsto + make_interval(mins => duracao_min) > inicio
     order by inicio_previsto limit 1;
    if conflito.id is not null then
      raise exception 'já tem aula marcada às % nesta sala', to_char(conflito.inicio_previsto at time zone fuso, 'HH24:MI')
        using errcode = 'check_violation';
    end if;
  end if;

  insert into public.aulas (id, academia_id, grade_id, sala_id, tipo_aula_id, data, inicio_previsto, duracao_min)
  values (coalesce(p_id, gen_random_uuid()), s.academia_id, null, s.id, t.id, (inicio at time zone fuso)::date, inicio, p_duracao_min)
  returning * into r;
  return r;
end $$;

create or replace function public.tv_iniciar_aula(p_aula uuid, p_iniciada_em timestamp with time zone DEFAULT NULL::timestamp with time zone)
 returns aulas
 language plpgsql
 set search_path = ''
as $$
declare
  r public.aulas;
  inicio timestamptz;
begin
  select * into r from public.aulas where id = p_aula for update; -- o fim pode estar chegando junto
  if r.id is null or not app.e_equipe(r.academia_id) then
    raise exception 'aula não encontrada' using errcode = 'no_data_found';
  end if;
  -- Cancelada na gestão enquanto a TV estava sem internet, mas a aula aconteceu: vale a aula.
  if r.status not in ('agendada', 'cancelada') then
    return r; -- já iniciada (ou finalizada): repetição da fila
  end if;
  inicio := app.horario_da_tv(p_iniciada_em);
  -- Aula esquecida aberta não impede a seguinte: fecha no fim previsto dela. Os totais ainda podem chegar depois.
  update public.aulas a
     set status = 'finalizada', finalizada_em = greatest(a.iniciada_em, a.inicio_previsto + make_interval(mins => a.duracao_min))
   where a.sala_id = r.sala_id and a.id <> r.id and a.status = 'em_andamento'
     and a.inicio_previsto + make_interval(mins => a.duracao_min) < inicio;
  update public.aulas set status = 'em_andamento', iniciada_em = inicio
   where id = p_aula
  returning * into r;
  return r;
end $$;

-- ---------------------------------------------------------------------------
-- 3. Aluna vinculada sem internet entra mesmo que a gestão já tenha encerrado a aula (D79)
-- ---------------------------------------------------------------------------
create or replace function public.tv_vincular(p_id uuid, p_aula uuid, p_usuario uuid, p_pulseira uuid)
 returns uuid
 language plpgsql
 set search_path = ''
as $$
declare
  a public.aulas;
  p public.pulseiras;
  atual public.participacoes;
  outra uuid;
begin
  select * into a from public.aulas where id = p_aula for update;
  if a.id is null or not app.e_equipe(a.academia_id) then
    raise exception 'aula não encontrada' using errcode = 'no_data_found';
  end if;
  select * into atual from public.participacoes where aula_id = a.id and usuario_id = p_usuario;
  if atual.id = p_id and atual.pulseira_id = p_pulseira then
    return p_id;
  end if;
  -- Encerrada pela gestão antes de a fila da TV chegar: ela treinou, e os totais vêm logo atrás.
  -- Quem já tem resultado não muda.
  if a.status = 'finalizada' and (a.finalizada_em < now() - interval '7 days' or atual.pontos > 0 or atual.min_ativos > 0) then
    raise exception 'esta aula já terminou' using errcode = 'check_violation';
  end if;
  if not exists (select 1 from public.usuarios u where u.id = p_usuario and u.academia_id = a.academia_id and u.treina) then
    raise exception 'aluna não encontrada' using errcode = 'no_data_found';
  end if;
  select * into p from public.pulseiras where id = p_pulseira and academia_id = a.academia_id;
  if p.id is null then
    raise exception 'pulseira não encontrada' using errcode = 'no_data_found';
  end if;

  select x.id into outra from public.participacoes x where x.aula_id = a.id and x.pulseira_id = p.id and x.usuario_id <> p_usuario;
  if outra is not null then
    if exists (select 1 from public.leituras_fc l where l.participacao_id = outra) then
      raise exception 'pulseira % já está com outra aluna', p.numero using errcode = 'unique_violation';
    end if;
    delete from public.participacoes where id = outra;
  end if;

  if atual.id is not null then
    update public.participacoes set id = p_id, pulseira_id = p.id, vinculada_em = now() where id = atual.id;
  else
    insert into public.participacoes (id, academia_id, aula_id, usuario_id, pulseira_id, aula_status)
    values (p_id, a.academia_id, a.id, p_usuario, p.id, a.status);
  end if;
  return p_id;
end $$;

-- ---------------------------------------------------------------------------
-- 4. Salvar horário no instante em que a aluna reserva não apaga a reserva (D80)
-- ---------------------------------------------------------------------------
create or replace function public.gestao_aplicar_horario(p_grade uuid)
 returns integer
 language plpgsql
 set search_path = ''
as $$
declare
  g public.grades;
  v_fuso text;
  v_hoje date;
  v_ate date;
  n integer;
begin
  select * into g from public.grades where id = p_grade;
  if g.id is null or not app.e_admin(g.academia_id) then
    raise exception 'horário não encontrado' using errcode = 'no_data_found';
  end if;
  select fuso, (now() at time zone fuso)::date into v_fuso, v_hoje from public.academias where id = g.academia_id;
  select max(data) into v_ate from public.aulas where academia_id = g.academia_id;

  -- Espera quem está vinculando agora: sem isto, a conferência de "sem alunas" era feita antes de a reserva aparecer.
  perform 1 from public.aulas a where a.grade_id = g.id and a.status = 'agendada' and a.data >= v_hoje order by a.id for update;

  delete from public.aulas a
   where a.grade_id = g.id and a.status = 'agendada' and a.inicio_previsto > now()
     and not (g.ativa and extract(dow from a.data)::smallint = any (g.dias_semana))
     and not exists (select 1 from public.participacoes x where x.aula_id = a.id);

  update public.aulas a
     set sala_id = g.sala_id, tipo_aula_id = g.tipo_aula_id, duracao_min = g.duracao_min,
         inicio_previsto = (a.data + g.hora_inicio) at time zone v_fuso
   where a.grade_id = g.id and a.status = 'agendada' and a.data >= v_hoje and g.ativa
     and extract(dow from a.data)::smallint = any (g.dias_semana)
     and greatest(a.inicio_previsto, (a.data + g.hora_inicio) at time zone v_fuso) > now()
     and not exists (select 1 from public.participacoes x where x.aula_id = a.id);
  get diagnostics n = row_count;

  if v_ate >= v_hoje then
    n := n + public.gerar_aulas(g.academia_id, v_hoje, v_ate);
  end if;
  return n;
end $$;

-- ---------------------------------------------------------------------------
-- 5. Termo de menor (D80): sem o nome do responsável não vale, nem depois que ela faz 18 anos
-- ---------------------------------------------------------------------------
create or replace function app.termo_situacao(p_usuario uuid) returns text
language sql stable security definer set search_path = '' as $$
  select case
           when e.acao = 'revogado' then 'revogado'
           when v.id is null then 'sem_termo'
           -- Aceitou quando era menor: só vale o papel assinado pelo responsável.
           when e.acao = 'aceito' and (e.origem = 'app' or e.responsavel is null)
                and u.nascimento + interval '18 years' > (e.criado_em at time zone 'America/Sao_Paulo')::date then 'pendente'
           when e.acao = 'aceito' and e.termo_id = v.id then 'aceito'
           else 'pendente'
         end
    from public.usuarios u
    left join lateral (select t.id from public.termos t where t.academia_id = u.academia_id
                        order by t.versao desc limit 1) v on true
    left join lateral (select c.acao, c.termo_id, c.origem, c.responsavel, c.criado_em from public.consentimentos c
                        where c.usuario_id = u.id and c.acao in ('aceito', 'revogado')
                        order by c.id desc limit 1) e on true
   where u.id = p_usuario
$$;

-- ---------------------------------------------------------------------------
-- 6. Aula finalizada: só o admin reabre ou tira alguém dela, também fora das telas (D74, D80)
-- A TV reabre por tv_reabrir_aula, que tem as próprias regras.
-- ---------------------------------------------------------------------------
create or replace function app.aula_finalizada_fica() returns trigger
language plpgsql set search_path = '' as $$
begin
  if current_user = 'authenticated' and not app.e_admin(old.academia_id) then
    raise exception 'aula finalizada: só o admin muda a situação dela' using errcode = 'insufficient_privilege';
  end if;
  return new;
end $$;

create trigger aulas_finalizada_fica before update of status on public.aulas
  for each row when (old.status = 'finalizada' and new.status is distinct from old.status)
  execute function app.aula_finalizada_fica();

create or replace function app.participacao_finalizada_fica() returns trigger
language plpgsql set search_path = '' as $$
begin
  if current_user = 'authenticated' and not app.e_admin(old.academia_id) then
    raise exception 'aula finalizada: só o admin muda as participações' using errcode = 'insufficient_privilege';
  end if;
  return new;
end $$;

create trigger participacoes_finalizada_fica before update of aula_id, aula_status, usuario_id on public.participacoes
  for each row when (old.aula_status = 'finalizada' and (new.aula_id, new.aula_status, new.usuario_id) is distinct from (old.aula_id, old.aula_status, old.usuario_id))
  execute function app.participacao_finalizada_fica();

-- ---------------------------------------------------------------------------
-- 7. Cancelar aulas (D81)
-- ---------------------------------------------------------------------------
/** Cancela as aulas ainda não iniciadas da lista; "Gerar aulas" não as recria. Devolve quantas. */
create function public.gestao_cancelar_aulas(p_aulas uuid[]) returns integer
language plpgsql set search_path = '' as $$
declare
  ids uuid[];
begin
  select array_agg(x.id) into ids from (
    select a.id from public.aulas a
     where a.id = any (p_aulas) and a.status = 'agendada' and app.e_admin(a.academia_id)
     order by a.id for update) x;
  if ids is null then
    raise exception 'nenhuma aula para cancelar: elas já começaram, terminaram ou foram canceladas' using errcode = 'check_violation';
  end if;
  delete from public.participacoes where aula_id = any (ids);
  update public.aulas set status = 'cancelada' where id = any (ids);
  return cardinality(ids);
end $$;

/** Desfaz o cancelamento, com o horário que a grade tem hoje. */
create function public.gestao_restaurar_aula(p_aula uuid) returns void
language plpgsql set search_path = '' as $$
declare
  a public.aulas;
begin
  select * into a from public.aulas where id = p_aula for update;
  if a.id is null or not app.e_admin(a.academia_id) then
    raise exception 'aula não encontrada' using errcode = 'no_data_found';
  end if;
  if a.status <> 'cancelada' then
    return; -- toque duplo
  end if;
  if a.inicio_previsto + make_interval(mins => a.duracao_min) < now() then
    raise exception 'o horário desta aula já passou' using errcode = 'check_violation';
  end if;
  if a.grade_id is not null and not exists (select 1 from public.grades g
      where g.id = a.grade_id and g.ativa and extract(dow from a.data)::smallint = any (g.dias_semana)) then
    raise exception 'este horário não existe mais na grade neste dia' using errcode = 'check_violation';
  end if;
  update public.aulas set status = 'agendada' where id = a.id;
  if a.grade_id is not null then
    perform public.gestao_aplicar_horario(a.grade_id);
  end if;
end $$;

revoke execute on function public.gestao_cancelar_aulas(uuid[]), public.gestao_restaurar_aula(uuid) from public, anon;
grant execute on function public.gestao_cancelar_aulas(uuid[]), public.gestao_restaurar_aula(uuid) to authenticated;
revoke execute on function app.academia_da_equipe(), app.academia_do_membro(), app.esquecida(public.aulas, timestamptz), app.fechar_esquecidas(uuid),
  app.aula_finalizada_fica(), app.participacao_finalizada_fica() from public, anon;
grant execute on function app.academia_da_equipe(), app.academia_do_membro(), app.esquecida(public.aulas, timestamptz), app.fechar_esquecidas(uuid) to authenticated;

-- ---------------------------------------------------------------------------
-- 8. "Fez a aula" como coluna calculada, para o site contar do mesmo jeito que os rankings (D77)
-- ---------------------------------------------------------------------------
create function public.fez_aula(p public.participacoes) returns boolean
language sql stable set search_path = '' as $$ select app.fez_aula(p) $$;
revoke execute on function public.fez_aula(public.participacoes) from public, anon;
grant execute on function public.fez_aula(public.participacoes) to authenticated;

-- ---------------------------------------------------------------------------
-- 9. App da aluna: a mesma demora por linha, dentro das funções (D78). O Início chama aluna_aulas duas vezes a cada 5 s.
-- ---------------------------------------------------------------------------
create or replace function public.aluna_aulas(p_aula uuid DEFAULT NULL::uuid, p_limite integer DEFAULT 100)
 returns TABLE(aula_id uuid, inicio timestamp with time zone, duracao_min smallint, status status_aula, tipo text, zona_alvo smallint, pulseira smallint, pontos numeric, calorias numeric, min_zona jsonb, min_alvo numeric, min_ativos numeric, posicao smallint, turma integer, avulsa boolean)
 language sql
 stable security definer
 set search_path = ''
as $$
  select a.id, a.inicio_previsto, a.duracao_min, a.status,
         t.nome, t.zona_alvo, p.numero,
         x.pontos, x.calorias, x.min_zona, x.min_alvo, x.min_ativos,
         -- Calculada na hora: a gravada no fim fica errada quando alguém é apagada (D55).
         case when x.posicao is not null then
           (select 1 + count(*) from public.participacoes y where y.aula_id = a.id and y.pontos > x.pontos)::smallint end,
         (select count(*)::integer from public.participacoes y where y.aula_id = a.id and (y.id = x.id or app.fez_aula(y))),
         a.grade_id is null
    from public.participacoes x
    join public.aulas a on a.id = x.aula_id
    join public.tipos_aula t on t.id = a.tipo_aula_id
    join public.pulseiras p on p.id = x.pulseira_id
   where x.usuario_id = (select app.usuario_atual_id())
     and (p_aula is null or a.id = p_aula)
     and (a.status <> 'finalizada' or p_aula is not null or app.fez_aula(x))
   order by a.inicio_previsto desc
   limit greatest(1, least(coalesce(p_limite, 100), 500))
$$;

create or replace function public.aluna_semana()
 returns jsonb
 language sql
 stable security definer
 set search_path = ''
as $$
  select jsonb_build_object('aulas', count(*), 'pontos', coalesce(sum(x.pontos), 0))
    from public.participacoes x
    join public.aulas a on a.id = x.aula_id
    join public.academias ac on ac.id = a.academia_id
   where x.usuario_id = (select app.usuario_atual_id()) and a.status = 'finalizada' and app.fez_aula(x)
     and a.data >= date_trunc('week', now() at time zone ac.fuso)::date
$$;

-- ------------------------------------------------------------ fim atrasado (D82)
CREATE OR REPLACE FUNCTION public.tv_finalizar_aula(p_aula uuid, p_finalizada_em timestamp with time zone DEFAULT NULL::timestamp with time zone, p_resultados jsonb DEFAULT '[]'::jsonb)
 RETURNS aulas
 LANGUAGE plpgsql
 set search_path = ''
AS $$
declare
  r public.aulas;
  fim timestamptz;
begin
  select * into r from public.aulas where id = p_aula for update;
  if r.id is null or not app.e_equipe(r.academia_id) then
    raise exception 'aula não encontrada' using errcode = 'no_data_found';
  end if;
  update public.participacoes x
     set pontos = round(greatest(0, (e ->> 'pontos')::numeric), 2),
         calorias = round(greatest(0, (e ->> 'calorias')::numeric), 1),
         min_zona = case when app.mapa_zonas_valido(e -> 'min_zona') then e -> 'min_zona' else x.min_zona end,
         min_alvo = round(greatest(0, (e ->> 'min_alvo')::numeric), 1),
         min_ativos = round(greatest(0, (e ->> 'min_ativos')::numeric), 1),
         sinal = case when jsonb_typeof(e -> 'sinal') = 'object' then e -> 'sinal' else x.sinal end
    from jsonb_array_elements(coalesce(p_resultados, '[]'::jsonb)) e
   where x.aula_id = r.id and not app.termo_revogado(x.usuario_id)
     -- Fim atrasado de uma TV que parou no meio: não troca o resultado mais completo que outra já gravou.
     and (r.status <> 'finalizada' or x.min_ativos is null or round((e ->> 'min_ativos')::numeric, 1) >= x.min_ativos)
     -- Se ela saiu e entrou de novo pelo celular, o id mudou: vale a aluna.
     and x.id = coalesce(
           (select y.id from public.participacoes y where y.aula_id = r.id and y.id = (e ->> 'participacao_id')::uuid),
           (select y.id from public.participacoes y where y.aula_id = r.id and y.usuario_id = (e ->> 'usuario_id')::uuid));

  update public.participacoes x set posicao = o.pos
    from (select id, rank() over (order by pontos desc) as pos from public.participacoes where aula_id = r.id) o
   where x.id = o.id;

  if r.status <> 'finalizada' then
    fim := app.horario_da_tv(p_finalizada_em);
    -- O início pode ter sido recusado ou perdido: começou no primeiro batimento, ou no horário marcado.
    if r.iniciada_em is null then
      select min(l.ts) into r.iniciada_em
        from public.leituras_fc l join public.participacoes x on x.id = l.participacao_id
       where x.aula_id = r.id and l.ts <= fim;
      r.iniciada_em := coalesce(r.iniciada_em, least(r.inicio_previsto, fim));
    end if;
    update public.aulas set status = 'finalizada', iniciada_em = r.iniciada_em, finalizada_em = greatest(fim, r.iniciada_em)
     where id = r.id
    returning * into r;
  end if;
  return r;
end $$;
