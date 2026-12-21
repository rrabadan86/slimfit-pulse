-- Fase 3: TV ligada ao Supabase (D11: a TV entra com um login próprio de perfil coach).
-- Vínculo pela equipe (TV e gestão, D26), dados da aula para a TV, sinal de vida,
-- início e fim com horário informado (a TV pode estar sem internet e mandar depois)
-- e resultado da aula.

-- ------------------------------------------------- vínculo pela equipe (D26)
-- A professora coloca uma aluna na aula, ou troca a pulseira dela. Mesmas regras do app,
-- mas vale para qualquer aula agendada que ainda não terminou (gestão monta a turma antes)
-- e para a aula em andamento (aluna que chegou atrasada).
create or replace function public.equipe_vincular(p_aula uuid, p_usuario uuid, p_pulseira uuid)
returns public.participacoes
language plpgsql volatile set search_path = '' as $$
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
  if a.status = 'finalizada'
     or (a.status = 'agendada' and a.inicio_previsto + make_interval(mins => a.duracao_min) < now()) then
    raise exception 'esta aula já terminou' using errcode = 'check_violation';
  end if;

  select * into u from public.usuarios where id = p_usuario;
  if u.id is null or u.academia_id <> a.academia_id or u.perfil <> 'aluna' then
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

-- Tira a aluna da aula. Com a aula em andamento, só se ainda não chegou nenhum batimento dela.
create or replace function public.equipe_desvincular(p_aula uuid, p_usuario uuid)
returns boolean language plpgsql volatile set search_path = '' as $$
declare
  a public.aulas;
  part uuid;
begin
  select * into a from public.aulas where id = p_aula;
  if a.id is null or not app.e_equipe(a.academia_id) then
    raise exception 'aula não encontrada' using errcode = 'no_data_found';
  end if;
  if a.status = 'finalizada' then
    raise exception 'esta aula já terminou' using errcode = 'check_violation';
  end if;
  select id into part from public.participacoes where aula_id = a.id and usuario_id = p_usuario;
  if part is null then
    return false;
  end if;
  if exists (select 1 from public.leituras_fc where participacao_id = part) then
    raise exception 'a aluna já tem batimentos nesta aula; ela fica na aula' using errcode = 'check_violation';
  end if;
  delete from public.participacoes where id = part;
  return true;
end $$;

-- ------------------------------------------------------ dados para a TV
-- Tudo o que a TV precisa de uma aula numa chamada só.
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
        'ant_id', p.ant_id
      ) order by p.numero)
      from public.participacoes x
      join public.usuarios u on u.id = x.usuario_id
      join public.pulseiras p on p.id = x.pulseira_id
      where x.aula_id = a.id), '[]'::jsonb)
  ) into r
  from public.grades g, public.tipos_aula t
  where g.id = a.grade_id and t.id = a.tipo_aula_id;
  return r;
end $$;

-- ------------------------------------------------------- sinal de vida
-- A cada ~30 s a TV avisa que está online e manda bateria das pulseiras que está ouvindo.
-- p_pulseiras: [{"ble_id": "AA:BB:CC:DD:EE:FF", "bateria": 80}, ...] (bateria pode ser null).
create or replace function public.tv_sinal(p_receptor uuid, p_versao text, p_pulseiras jsonb default '[]'::jsonb)
returns integer language plpgsql volatile set search_path = '' as $$
declare
  acad uuid;
  n integer;
begin
  select academia_id into acad from public.receptores where id = p_receptor;
  if acad is null or not app.e_equipe(acad) then
    raise exception 'receptor não encontrado' using errcode = 'no_data_found';
  end if;
  update public.receptores set online = true, versao_app = left(p_versao, 40), ultima_sync = now()
   where id = p_receptor;
  update public.pulseiras p
     set ultimo_sinal = now(),
         bateria = coalesce((e ->> 'bateria')::smallint, p.bateria)
    from jsonb_array_elements(coalesce(p_pulseiras, '[]'::jsonb)) e
   where p.academia_id = acad and p.arquivada_em is null and p.ble_id = upper(e ->> 'ble_id')
     and ((e ->> 'bateria') is null or (e ->> 'bateria')::int between 0 and 100);
  get diagnostics n = row_count;
  return n;
end $$;

-- ------------------------------------------- início e fim com horário da TV
-- A TV registra a hora em que a professora tocou no botão e manda quando tiver internet.
-- Aceita até 6 h no passado e 2 min no futuro (relógio da TV adiantado). Idempotentes:
-- repetir a mesma chamada (fila offline) não dá erro.
create or replace function app.horario_da_tv(t timestamptz) returns timestamptz
language plpgsql stable set search_path = '' as $$
begin
  if t is null then return now(); end if;
  if t > now() + interval '2 minutes' or t < now() - interval '6 hours' then
    raise exception 'horário inválido (confira o relógio da TV)' using errcode = 'check_violation';
  end if;
  return least(t, now());
end $$;

create or replace function public.tv_iniciar_aula(p_aula uuid, p_iniciada_em timestamptz default null)
returns public.aulas language plpgsql volatile set search_path = '' as $$
declare r public.aulas;
begin
  select * into r from public.aulas where id = p_aula;
  if r.id is null or not app.e_equipe(r.academia_id) then
    raise exception 'aula não encontrada' using errcode = 'no_data_found';
  end if;
  if r.status <> 'agendada' then
    return r; -- já iniciada (ou finalizada): repetição da fila
  end if;
  update public.aulas set status = 'em_andamento', iniciada_em = app.horario_da_tv(p_iniciada_em)
   where id = p_aula
  returning * into r;
  return r;
end $$;

-- p_resultados: [{"participacao_id": "...", "pontos": 12.5, "calorias": 310.2,
--   "min_zona": {"1":0,"2":3.5,"3":10,"4":25,"5":2}, "min_alvo": 25, "min_ativos": 40.5}, ...]
-- A posição é calculada aqui, por pontos.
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
         min_ativos = round(greatest(0, (e ->> 'min_ativos')::numeric), 1)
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

revoke execute on function public.equipe_vincular, public.equipe_desvincular, public.tv_aula, public.tv_sinal,
  public.tv_iniciar_aula, public.tv_finalizar_aula from public, anon;
grant execute on function public.equipe_vincular, public.equipe_desvincular, public.tv_aula, public.tv_sinal,
  public.tv_iniciar_aula, public.tv_finalizar_aula to authenticated;
revoke execute on function app.horario_da_tv from public, anon;
grant execute on function app.horario_da_tv to authenticated;
