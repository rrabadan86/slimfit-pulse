-- D72: a TV trabalha sem internet (abre, vincula, cria avulsa) e manda tudo depois. D73: qualidade do sinal por aluna.

-- ------------------------------------------------------------ horários atrasados
-- Eram 6 h: uma aula feita num dia sem internet seria recusada ao sincronizar.
create or replace function app.horario_da_tv(t timestamptz) returns timestamptz
language plpgsql stable set search_path = '' as $$
begin
  if t is null then return now(); end if;
  if t > now() + interval '2 minutes' or t < now() - interval '7 days' then
    raise exception 'horário inválido (confira o relógio da TV)' using errcode = 'check_violation';
  end if;
  return least(t, now());
end $$;

-- ------------------------------------------------------------ vincular com o id criado na TV
-- A TV já guardou batimentos com o id dela; se a aluna se vinculou pelo celular nesse meio tempo, a participação assume esse id.
alter table public.leituras_fc drop constraint leituras_fc_participacao_id_fkey;
alter table public.leituras_fc add constraint leituras_fc_participacao_id_fkey
  foreign key (participacao_id) references public.participacoes (id) on update cascade on delete cascade;

-- Pode repetir. Vale o que aconteceu na sala: se outra aluna reservou a mesma pulseira pelo celular e não treinou com ela, sai.
create or replace function public.tv_vincular(p_id uuid, p_aula uuid, p_usuario uuid, p_pulseira uuid)
returns uuid language plpgsql volatile set search_path = '' as $$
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
  if a.status = 'finalizada' then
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

-- ------------------------------------------------------------ aula avulsa com o id criado na TV
-- p_id: repetir não duplica. p_inicio: a aula já aconteceu sem internet, então não confere choque de horário.
drop function public.tv_criar_aula_avulsa(uuid, uuid, integer);
create function public.tv_criar_aula_avulsa(p_sala uuid, p_tipo uuid, p_duracao_min integer default 50,
                                            p_id uuid default null, p_inicio timestamptz default null)
returns public.aulas
language plpgsql volatile set search_path = '' as $$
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

-- ------------------------------------------------------------ cópia para a TV guardar
-- Tudo o que ela precisa para dar as aulas dos próximos 3 dias sem internet. Roda com a RLS da TV.
create function app.liberadas(p_academia uuid) returns table (usuario_id uuid, liberada boolean)
language sql stable security definer set search_path = '' as $$
  select u.id, not (s.situacao = 'revogado' or s.situacao = 'pendente' and app.termo_exigido(p_academia))
    from public.usuarios u cross join lateral (select app.termo_situacao(u.id) as situacao) s
   where u.academia_id = p_academia and u.treina and u.ativo and app.e_equipe(p_academia)
$$;
revoke execute on function app.liberadas from public, anon;
grant execute on function app.liberadas to authenticated;

create function public.tv_copia(p_sala uuid) returns jsonb
language plpgsql stable set search_path = '' as $$
declare
  acad uuid;
begin
  select academia_id into acad from public.salas where id = p_sala;
  if acad is null or not app.e_equipe(acad) then
    raise exception 'sala não encontrada' using errcode = 'no_data_found';
  end if;
  return jsonb_build_object(
    'aulas', coalesce((select jsonb_agg(public.tv_aula(a.id) order by a.inicio_previsto) from public.aulas a
        where a.sala_id = p_sala and (a.status = 'em_andamento'
          or a.status = 'agendada' and a.inicio_previsto + make_interval(mins => a.duracao_min) > now()
             and a.inicio_previsto < now() + interval '3 days')), '[]'::jsonb),
    'alunas', coalesce((select jsonb_agg(jsonb_build_object('id', u.id, 'nome', u.nome, 'foto_url', u.foto_url, 'nascimento', u.nascimento,
          'sexo', u.sexo, 'peso_kg', u.peso_kg, 'fc_max', u.fc_max,
          'liberada', l.liberada) order by u.nome)
        from app.liberadas(acad) l join public.usuarios u on u.id = l.usuario_id), '[]'::jsonb),
    'pulseiras', coalesce((select jsonb_agg(jsonb_build_object('id', p.id, 'numero', p.numero, 'modelo', p.modelo, 'ble_id', p.ble_id,
          'status', p.status, 'bateria', p.bateria, 'ultimo_sinal', p.ultimo_sinal, 'dona_id', p.dona_id,
          'dona', case when d.id is not null then jsonb_build_object('nome', d.nome) end) order by p.numero)
        from public.pulseiras p left join public.usuarios d on d.id = p.dona_id
       where p.academia_id = acad and p.arquivada_em is null and (p.dona_id is null or p.ble_id is not null)), '[]'::jsonb),
    'tipos', coalesce((select jsonb_agg(jsonb_build_object('id', t.id, 'nome', t.nome, 'zona_alvo', t.zona_alvo,
          'pontos_por_zona', t.pontos_por_zona) order by t.nome) from public.tipos_aula t where t.academia_id = acad), '[]'::jsonb));
end $$;

-- ------------------------------------------------------------ qualidade do sinal (D73)
alter table public.participacoes add column sinal jsonb
  check (sinal is null or jsonb_typeof(sinal) = 'object' and octet_length(sinal::text) < 500);
comment on column public.participacoes.sinal is
  'Segundos com sinal (com), sem (sem), completados por estimativa (est, parte de sem), quedas e dBm médio (rssi). Nula = aula de TV antiga.';

create or replace function public.tv_finalizar_aula(p_aula uuid, p_finalizada_em timestamptz default null,
                                                    p_resultados jsonb default '[]'::jsonb)
returns public.aulas language plpgsql volatile set search_path = '' as $$
declare r public.aulas;
begin
  select * into r from public.aulas where id = p_aula for update;
  if r.id is null or not app.e_equipe(r.academia_id) then
    raise exception 'aula não encontrada' using errcode = 'no_data_found';
  end if;
  if r.status = 'agendada' then
    raise exception 'aula ainda não foi iniciada' using errcode = 'check_violation';
  end if;

  update public.participacoes x
     set pontos = round(greatest(0, (e ->> 'pontos')::numeric), 2),
         calorias = round(greatest(0, (e ->> 'calorias')::numeric), 1),
         min_zona = coalesce(e -> 'min_zona', x.min_zona),
         min_alvo = round(greatest(0, (e ->> 'min_alvo')::numeric), 1),
         min_ativos = round(greatest(0, (e ->> 'min_ativos')::numeric), 1),
         sinal = case when jsonb_typeof(e -> 'sinal') = 'object' then e -> 'sinal' else x.sinal end
    from jsonb_array_elements(coalesce(p_resultados, '[]'::jsonb)) e
   where x.aula_id = r.id and x.id = (e ->> 'participacao_id')::uuid;

  update public.participacoes x set posicao = o.pos
    from (select id, rank() over (order by pontos desc) as pos from public.participacoes where aula_id = r.id) o
   where x.id = o.id;

  if r.status = 'em_andamento' then
    update public.aulas set status = 'finalizada',
           finalizada_em = greatest(app.horario_da_tv(p_finalizada_em), coalesce(iniciada_em, now()))
     where id = r.id
    returning * into r;
  end if;
  return r;
end $$;

-- Resumo por pulseira, para achar a que falha.
create function public.gestao_sinal_pulseiras(p_dias integer default 30)
returns table (pulseira_id uuid, aulas integer, com_s bigint, sem_s bigint, quedas bigint, rssi integer)
language sql stable set search_path = '' as $$
  select x.pulseira_id, count(*)::integer, sum(coalesce((x.sinal ->> 'com')::numeric, 0))::bigint, sum(coalesce((x.sinal ->> 'sem')::numeric, 0))::bigint,
         sum(coalesce((x.sinal ->> 'quedas')::numeric, 0))::bigint, round(avg((x.sinal ->> 'rssi')::numeric))::integer
    from public.participacoes x join public.aulas a on a.id = x.aula_id
   where x.sinal is not null and app.e_equipe(x.academia_id) and (x.sinal ->> 'com')::numeric > 0
     and a.inicio_previsto > now() - make_interval(days => greatest(1, least(coalesce(p_dias, 30), 365)))
   group by x.pulseira_id
$$;

revoke execute on function public.tv_vincular, public.tv_criar_aula_avulsa, public.tv_copia, public.gestao_sinal_pulseiras from public, anon;
grant execute on function public.tv_vincular, public.tv_criar_aula_avulsa, public.tv_copia, public.gestao_sinal_pulseiras to authenticated;
