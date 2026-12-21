-- D39: aula avulsa criada na hora pela TV da sala (eventos fora da grade).
-- A aula passa a poder existir sem horário da grade (grade_id nulo = avulsa).

alter table public.aulas alter column grade_id drop not null;
comment on column public.aulas.grade_id is 'Horário da grade que gerou a aula; nulo = aula avulsa (D39).';

-- A academia da aula passa a ser conferida pela sala (sempre preenchida), não pela grade.
drop trigger aulas_academia on public.aulas;
create trigger aulas_academia before insert or update on public.aulas
  for each row execute function app.garantir_academia('sala_id', 'salas');

-- Cria a aula avulsa começando agora. Recusa se a sala já tem aula em andamento ou se cruza
-- com outra aula agendada (da grade ou avulsa) nesse intervalo.
create or replace function public.tv_criar_aula_avulsa(p_sala uuid, p_tipo uuid, p_duracao_min integer default 50)
returns public.aulas
language plpgsql volatile set search_path = '' as $$
declare
  s public.salas;
  t public.tipos_aula;
  fuso text;
  agora timestamptz := date_trunc('minute', now());
  conflito public.aulas;
  r public.aulas;
begin
  select * into s from public.salas where id = p_sala;
  if s.id is null or not app.e_equipe(s.academia_id) then
    raise exception 'sala não encontrada' using errcode = 'no_data_found';
  end if;
  select * into t from public.tipos_aula where id = p_tipo and academia_id = s.academia_id;
  if t.id is null then
    raise exception 'tipo de aula não encontrado' using errcode = 'no_data_found';
  end if;
  if p_duracao_min is null or p_duracao_min not between 10 and 240 then
    raise exception 'duração inválida' using errcode = 'check_violation';
  end if;
  select ac.fuso into fuso from public.academias ac where ac.id = s.academia_id;

  if exists (select 1 from public.aulas where sala_id = s.id and status = 'em_andamento') then
    raise exception 'já tem uma aula em andamento nesta sala' using errcode = 'check_violation';
  end if;
  select * into conflito from public.aulas
   where sala_id = s.id and status = 'agendada'
     and inicio_previsto < agora + make_interval(mins => p_duracao_min)
     and inicio_previsto + make_interval(mins => duracao_min) > agora
   order by inicio_previsto limit 1;
  if conflito.id is not null then
    raise exception 'já tem aula marcada às % nesta sala', to_char(conflito.inicio_previsto at time zone fuso, 'HH24:MI')
      using errcode = 'check_violation';
  end if;

  insert into public.aulas (academia_id, grade_id, sala_id, tipo_aula_id, data, inicio_previsto, duracao_min)
  values (s.academia_id, null, s.id, t.id, (agora at time zone fuso)::date, agora, p_duracao_min)
  returning * into r;
  return r;
end $$;

revoke execute on function public.tv_criar_aula_avulsa from public, anon;
grant execute on function public.tv_criar_aula_avulsa to authenticated;

-- tv_aula: avulsa não tem grade (sem limite de vagas) e diz que é avulsa.
create or replace function public.tv_aula(p_aula uuid)
returns jsonb language plpgsql stable set search_path = '' as $$
declare
  a public.aulas;
  r jsonb;
begin
  select * into a from public.aulas where id = p_aula;
  if a.id is null or not app.e_equipe(a.academia_id) then
    raise exception 'aula não encontrada' using errcode = 'no_data_found';
  end if;
  select jsonb_build_object(
    'id', a.id,
    'sala_id', a.sala_id,
    'status', a.status,
    'inicio_previsto', a.inicio_previsto,
    'duracao_min', a.duracao_min,
    'iniciada_em', a.iniciada_em,
    'finalizada_em', a.finalizada_em,
    'vagas', g.vagas,
    'avulsa', a.grade_id is null,
    'tipo', jsonb_build_object('nome', t.nome, 'zona_alvo', t.zona_alvo, 'pontos_por_zona', t.pontos_por_zona),
    'participantes', coalesce((
      select jsonb_agg(jsonb_build_object(
        'participacao_id', x.id,
        'usuario_id', u.id,
        'nome', u.nome,
        'foto_url', u.foto_url,
        'nascimento', u.nascimento,
        'sexo', u.sexo,
        'peso_kg', u.peso_kg,
        'fc_max', u.fc_max,
        'pulseira_id', p.id,
        'pulseira_numero', p.numero,
        'ble_id', p.ble_id,
        'pulseira_modelo', p.modelo,
        -- Verso do card (D38): aulas da aluna no mês (fuso da academia) e o recorde de pontos.
        'aulas_mes', (select count(*) from public.participacoes y join public.aulas b on b.id = y.aula_id
                       where y.usuario_id = u.id and b.status = 'finalizada'
                         and date_trunc('month', b.inicio_previsto at time zone ac.fuso)
                           = date_trunc('month', now() at time zone ac.fuso)),
        'recorde_pontos', (select max(y.pontos) from public.participacoes y
                            where y.usuario_id = u.id and y.aula_id <> a.id and y.aula_status = 'finalizada'),
        'ant_id', p.ant_id,
        'pontos', x.pontos,
        'calorias', x.calorias,
        'min_zona', x.min_zona,
        'min_alvo', x.min_alvo,
        'min_ativos', x.min_ativos
      ) order by p.numero)
      from public.participacoes x
      join public.usuarios u on u.id = x.usuario_id
      join public.pulseiras p on p.id = x.pulseira_id
      join public.academias ac on ac.id = a.academia_id
      where x.aula_id = a.id), '[]'::jsonb)
  ) into r
  from public.tipos_aula t
  left join public.grades g on g.id = a.grade_id
  where t.id = a.tipo_aula_id;
  return r;
end $$;

-- aluna_aulas: marca a aula avulsa (muda o retorno, então recria).
drop function public.aluna_aulas(uuid, integer);
create or replace function public.aluna_aulas(p_aula uuid default null, p_limite integer default 100)
returns table (
  aula_id uuid, inicio timestamptz, duracao_min smallint, status public.status_aula,
  tipo text, zona_alvo smallint, pulseira smallint,
  pontos numeric, calorias numeric, min_zona jsonb, min_alvo numeric, min_ativos numeric,
  posicao smallint, turma integer, avulsa boolean
)
language sql stable security definer set search_path = '' as $$
  select a.id, coalesce(a.iniciada_em, a.inicio_previsto), a.duracao_min, a.status,
         t.nome, t.zona_alvo, p.numero,
         x.pontos, x.calorias, x.min_zona, x.min_alvo, x.min_ativos,
         x.posicao, (select count(*)::integer from public.participacoes y where y.aula_id = a.id),
         a.grade_id is null
    from public.participacoes x
    join public.aulas a on a.id = x.aula_id
    join public.tipos_aula t on t.id = a.tipo_aula_id
    join public.pulseiras p on p.id = x.pulseira_id
   where x.usuario_id = app.usuario_atual_id()
     and (p_aula is null or a.id = p_aula)
   order by a.inicio_previsto desc
   limit greatest(1, least(coalesce(p_limite, 100), 500))
$$;

revoke execute on function public.aluna_aulas from public, anon;
grant execute on function public.aluna_aulas to authenticated;
