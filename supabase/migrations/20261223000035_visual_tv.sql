-- TV 0.14.0 (D83 a D86): limite de batimentos por aluna e o que a TV precisa para o novo visual.

-- ------------------------------------------------------------ limite de bpm (D83)
-- Fica fora de usuarios porque a aluna lê o próprio cadastro pela API, e este dado é só da equipe. O motivo nunca é gravado.
create table public.limites_bpm (
  usuario_id uuid primary key references public.usuarios (id) on delete cascade,
  academia_id uuid not null references public.academias (id) on delete cascade,
  bpm smallint not null check (bpm between 80 and 220),
  registrado_por uuid default app.usuario_atual_id() references public.usuarios (id) on delete set null,
  atualizado_em timestamptz not null default now()
);
comment on table public.limites_bpm is 'Batimentos que a aluna não deve passar, conforme a orientação médica dela. Só a equipe lê.';
create trigger limites_bpm_academia before insert or update on public.limites_bpm
  for each row execute function app.garantir_academia('usuario_id', 'usuarios');
create trigger limites_bpm_atualizado before update on public.limites_bpm
  for each row execute function app.tocar_atualizado_em();
create function app.perfil_de(p_usuario uuid) returns public.perfil
language sql stable security definer set search_path = '' as $$ select perfil from public.usuarios where id = p_usuario $$;

alter table public.limites_bpm enable row level security;
revoke all on public.limites_bpm from anon;
grant select, insert, update, delete on public.limites_bpm to authenticated;
create policy limites_bpm_ler on public.limites_bpm for select to authenticated
  using (academia_id = (select app.academia_da_equipe()));
-- A professora mexe só no das alunas, como no cadastro (D74).
create policy limites_bpm_inserir on public.limites_bpm for insert to authenticated
  with check (app.e_equipe(academia_id) and (app.e_admin(academia_id) or app.perfil_de(usuario_id) = 'aluna'));
create policy limites_bpm_alterar on public.limites_bpm for update to authenticated
  using (app.e_equipe(academia_id) and (app.e_admin(academia_id) or app.perfil_de(usuario_id) = 'aluna'))
  with check (app.e_equipe(academia_id) and (app.e_admin(academia_id) or app.perfil_de(usuario_id) = 'aluna'));
create policy limites_bpm_apagar on public.limites_bpm for delete to authenticated
  using (app.e_equipe(academia_id) and (app.e_admin(academia_id) or app.perfil_de(usuario_id) = 'aluna'));

-- ------------------------------------------------------------ histórico para a meta e as conquistas (D84, D85)
-- Só aulas em que ela teve batimentos. Média e última aula são do mesmo tipo: cada tipo tem a sua tabela de pontos.
create function app.historico_tv(p_usuario uuid, p_aula uuid, p_tipo uuid, p_fuso text) returns jsonb
language sql stable set search_path = '' as $$
  with feitas as materialized (
    select y.pontos, b.tipo_aula_id, b.inicio_previsto, b.inicio_previsto at time zone p_fuso as quando
      from public.participacoes y join public.aulas b on b.id = y.aula_id
     where y.usuario_id = p_usuario and y.aula_id <> p_aula and b.status = 'finalizada' and app.fez_aula(y)
  ), semana as (select date_trunc('week', now() at time zone p_fuso) as esta)
  select jsonb_build_object(
    'aulas', (select count(*) from feitas),
    'media', (select round(avg(x.pontos), 1) from (select pontos from feitas where tipo_aula_id = p_tipo order by inicio_previsto desc limit 10) x),
    'ultima', (select pontos from feitas where tipo_aula_id = p_tipo order by inicio_previsto desc limit 1),
    'melhor_mes', (select max(pontos) from feitas, semana where date_trunc('month', quando) = date_trunc('month', now() at time zone p_fuso)),
    -- Semanas seguidas com aula, da passada para trás; a de hoje completa a conta na TV.
    'semanas', (select count(*) from (
        select w, row_number() over (order by w desc) as n
          from (select distinct date_trunc('week', quando) as w from feitas) d, semana where d.w < semana.esta) s, semana
       where s.w = semana.esta - s.n * interval '7 days'))
$$;

-- "Quem costuma vir" (D86): aulas de cada aluna nas últimas 4 semanas, por hora de início. Ex.: {"07:00": 6}
create function app.horarios_da_aluna(p_academia uuid) returns table (usuario_id uuid, horarios jsonb)
language sql stable set search_path = '' as $$
  select x.usuario_id, jsonb_object_agg(x.hora, x.vezes)
    from (select y.usuario_id, to_char(a.inicio_previsto at time zone ac.fuso, 'HH24:MI') as hora, count(*) as vezes
            from public.aulas a join public.academias ac on ac.id = a.academia_id join public.participacoes y on y.aula_id = a.id
           where a.academia_id = p_academia and a.status = 'finalizada' and a.inicio_previsto > now() - interval '28 days' and app.fez_aula(y)
           group by 1, 2) x
   group by x.usuario_id
$$;

revoke execute on function app.historico_tv, app.horarios_da_aluna, app.perfil_de from public, anon;
grant execute on function app.historico_tv, app.horarios_da_aluna, app.perfil_de to authenticated;

CREATE OR REPLACE FUNCTION public.tv_aula(p_aula uuid)
 RETURNS jsonb
 LANGUAGE plpgsql
 STABLE
 set search_path = ''
AS $$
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
                       where y.usuario_id = u.id and b.status = 'finalizada' and app.fez_aula(y)
                         and date_trunc('month', b.inicio_previsto at time zone ac.fuso)
                           = date_trunc('month', now() at time zone ac.fuso)),
        'recorde_pontos', (select max(y.pontos) from public.participacoes y
                            where y.usuario_id = u.id and y.aula_id <> a.id and y.aula_status = 'finalizada'),
        'fc_limite', (select l.bpm from public.limites_bpm l where l.usuario_id = u.id),
        'historico', app.historico_tv(u.id, a.id, a.tipo_aula_id, ac.fuso),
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

create or replace function public.tv_copia(p_sala uuid) returns jsonb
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
          'fc_limite', b.bpm, 'horarios', h.horarios, 'liberada', l.liberada) order by u.nome)
        from app.liberadas(acad) l join public.usuarios u on u.id = l.usuario_id
          left join public.limites_bpm b on b.usuario_id = u.id left join app.horarios_da_aluna(acad) h on h.usuario_id = u.id), '[]'::jsonb),
    'pulseiras', coalesce((select jsonb_agg(jsonb_build_object('id', p.id, 'numero', p.numero, 'modelo', p.modelo, 'ble_id', p.ble_id,
          'status', p.status, 'bateria', p.bateria, 'ultimo_sinal', p.ultimo_sinal, 'dona_id', p.dona_id,
          'dona', case when d.id is not null then jsonb_build_object('nome', d.nome) end) order by p.numero)
        from public.pulseiras p left join public.usuarios d on d.id = p.dona_id
       where p.academia_id = acad and p.arquivada_em is null and (p.dona_id is null or p.ble_id is not null)), '[]'::jsonb),
    'tipos', coalesce((select jsonb_agg(jsonb_build_object('id', t.id, 'nome', t.nome, 'zona_alvo', t.zona_alvo,
          'pontos_por_zona', t.pontos_por_zona) order by t.nome) from public.tipos_aula t where t.academia_id = acad), '[]'::jsonb));
end $$;

-- Lista de "Adicionar aluna" com internet: o limite e quem costuma vir.
create function public.tv_extras(p_sala uuid) returns table (usuario_id uuid, fc_limite smallint, horarios jsonb)
language sql stable set search_path = '' as $$
  select u.id, b.bpm, h.horarios
    from public.salas s join public.usuarios u on u.academia_id = s.academia_id
    left join public.limites_bpm b on b.usuario_id = u.id
    left join app.horarios_da_aluna(s.academia_id) h on h.usuario_id = u.id
   where s.id = p_sala and app.e_equipe(s.academia_id) and (b.bpm is not null or h.horarios is not null)
$$;
revoke execute on function public.tv_extras from public, anon;
grant execute on function public.tv_extras to authenticated;

-- A exclusão dos dados leva o limite.
CREATE OR REPLACE FUNCTION public.admin_apagar_dados(p_usuario uuid)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 set search_path = ''
AS $$
declare u public.usuarios;
begin
  select * into u from public.usuarios where id = p_usuario;
  if u.id is null or not app.e_admin(u.academia_id) then
    raise exception 'aluna não encontrada' using errcode = 'no_data_found';
  end if;
  if app.exclusao_pendente(u.id) is null then
    raise exception 'não há pedido de exclusão em aberto' using errcode = 'check_violation';
  end if;
  if exists (select 1 from public.participacoes where usuario_id = u.id and aula_status = 'em_andamento') then
    raise exception 'ela está numa aula em andamento: espere terminar' using errcode = 'check_violation';
  end if;
  delete from public.participacoes where usuario_id = u.id; -- leituras_fc saem em cascata
  delete from public.pulseiras where dona_id = u.id; -- o sensor próprio dela (D66)
  delete from public.metas where usuario_id = u.id;
  delete from public.desafio_participantes where usuario_id = u.id;
  delete from public.parq where usuario_id = u.id;
  delete from public.limites_bpm where usuario_id = u.id;
  update public.usuarios set peso_kg = null, altura_cm = null, fc_max_manual = null where id = u.id;
  insert into public.consentimentos (academia_id, usuario_id, acao, origem, registrado_por)
  values (u.academia_id, u.id, 'dados_apagados', 'equipe', app.usuario_atual_id());
end $$;
