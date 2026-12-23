-- Privacidade (D76) e presença (D77).

CREATE OR REPLACE FUNCTION app.termo_situacao(p_usuario uuid)
 RETURNS text
 LANGUAGE sql
 STABLE SECURITY DEFINER
 set search_path = ''
AS $$
  select case
           when e.acao = 'revogado' then 'revogado'
           when v.id is null then 'sem_termo'
           -- Menor de idade: só vale o papel assinado pelo responsável.
           when e.acao = 'aceito' and e.origem = 'app' and app.e_menor(u.nascimento) then 'pendente'
           when e.acao = 'aceito' and e.termo_id = v.id then 'aceito'
           else 'pendente'
         end
    from public.usuarios u
    left join lateral (select t.id from public.termos t where t.academia_id = u.academia_id
                        order by t.versao desc limit 1) v on true
    left join lateral (select c.acao, c.termo_id, c.origem from public.consentimentos c
                        where c.usuario_id = u.id and c.acao in ('aceito', 'revogado')
                        order by c.id desc limit 1) e on true
   where u.id = p_usuario
$$;

-- Autorizar de novo desfaz o pedido de exclusão em aberto.
CREATE OR REPLACE FUNCTION app.exclusao_pendente(p_usuario uuid)
 RETURNS timestamp with time zone
 LANGUAGE sql
 STABLE SECURITY DEFINER
 set search_path = ''
AS $$
  select c.criado_em
    from (select x.acao, x.criado_em from public.consentimentos x
           where x.usuario_id = p_usuario and x.acao in ('exclusao_pedida', 'dados_apagados', 'aceito')
           order by x.id desc limit 1) c
   where c.acao = 'exclusao_pedida'
$$;

CREATE OR REPLACE FUNCTION app.participacao_exigir_termo()
 RETURNS trigger
 LANGUAGE plpgsql
 SECURITY DEFINER
 set search_path = ''
AS $$
declare
  situacao text := app.termo_situacao(new.usuario_id);
  quem text;
begin
  -- Troca de pulseira de quem já está na aula: só quem retirou o termo não pode.
  if tg_op = 'UPDATE' and situacao is distinct from 'revogado' then
    return new;
  end if;
  if situacao = 'revogado' or (situacao = 'pendente' and app.termo_exigido(new.academia_id)) then
    select split_part(btrim(u.nome), ' ', 1) into quem from public.usuarios u where u.id = new.usuario_id;
    if situacao = 'revogado' then
      raise exception '% não autoriza o uso dos batimentos: ela pode treinar sem pulseira (termo revogado)', quem
        using errcode = 'check_violation';
    end if;
    raise exception '% ainda não aceitou o termo da pulseira: peça para abrir o app ou registre o papel na gestão', quem
      using errcode = 'check_violation';
  end if;
  return new;
end $$;

create trigger participacoes_termo_troca before update of pulseira_id on public.participacoes
  for each row when (new.pulseira_id is distinct from old.pulseira_id) execute function app.participacao_exigir_termo();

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
  update public.usuarios set peso_kg = null, altura_cm = null, fc_max_manual = null where id = u.id;
  insert into public.consentimentos (academia_id, usuario_id, acao, origem, registrado_por)
  values (u.academia_id, u.id, 'dados_apagados', 'equipe', app.usuario_atual_id());
end $$;

-- Ano digitado errado (ex.: o ano atual) passava.
CREATE OR REPLACE FUNCTION app.nascimento_valido(d date)
 RETURNS boolean
 LANGUAGE sql
 STABLE
 set search_path = ''
AS $$
  select d is null or d between date '1921-01-01' and (current_date - interval '5 years')::date
$$;

-- Fez a aula quem teve batimentos: estar na lista, sozinho, não conta.
create function app.fez_aula(p public.participacoes) returns boolean
language sql stable security definer set search_path = '' as $$
  select p.pontos > 0 or p.calorias > 0 or p.min_ativos > 0
      or exists (select 1 from public.leituras_fc l where l.participacao_id = p.id)
$$;
revoke execute on function app.fez_aula from public, anon;
grant execute on function app.fez_aula to authenticated;

CREATE OR REPLACE FUNCTION public.gestao_ranking(p_metrica text, p_periodo text, p_limite integer DEFAULT 10)
 RETURNS TABLE(posicao integer, usuario_id uuid, nome text, foto_url text, valor numeric)
 LANGUAGE plpgsql
 STABLE
 set search_path = ''
AS $$
declare
  v_academia uuid := app.academia_atual();
  v_hoje date;
  v_desde date;
begin
  if p_metrica not in ('pontos', 'calorias', 'aulas') then
    raise exception 'métrica inválida: %', p_metrica using errcode = '22023';
  end if;
  if p_periodo not in ('semana', 'mes', 'sempre') then
    raise exception 'período inválido: %', p_periodo using errcode = '22023';
  end if;
  if v_academia is null or not app.e_equipe(v_academia) then
    return;
  end if;
  select (now() at time zone ac.fuso)::date into v_hoje from public.academias ac where ac.id = v_academia;
  -- Semana começa na segunda-feira; mês no dia 1.
  v_desde := case p_periodo
               when 'semana' then date_trunc('week', v_hoje)::date
               when 'mes' then date_trunc('month', v_hoje)::date
             end;
  return query
  with soma as (
    select pa.usuario_id as uid,
           case p_metrica
             when 'pontos' then sum(pa.pontos)
             when 'calorias' then sum(pa.calorias)
             else count(*) filter (where app.fez_aula(pa))::numeric
           end as total
      from public.participacoes pa
      join public.aulas a on a.id = pa.aula_id
     where pa.academia_id = v_academia
       and a.status = 'finalizada'
       and (v_desde is null or a.data >= v_desde)
     group by pa.usuario_id
  )
  select (rank() over (order by s.total desc))::integer, u.id, u.nome, u.foto_url, round(s.total, 1)
    from soma s
    join public.usuarios u on u.id = s.uid
   where s.total > 0 and u.treina
   order by 1, u.nome
   limit greatest(1, least(coalesce(p_limite, 10), 50));
end
$$;

CREATE OR REPLACE FUNCTION public.gestao_resumo_aluna(p_usuario uuid, p_periodo text)
 RETURNS TABLE(aulas integer, calorias numeric, pontos numeric, min_alvo numeric, posicao integer, participantes integer)
 LANGUAGE plpgsql
 STABLE
 set search_path = ''
AS $$
declare
  v_academia uuid := app.academia_atual();
  v_hoje date;
  v_desde date;
begin
  if p_periodo not in ('semana', 'mes', 'sempre') then
    raise exception 'período inválido: %', p_periodo using errcode = '22023';
  end if;
  if v_academia is null or not app.e_equipe(v_academia) then
    return;
  end if;
  select (now() at time zone ac.fuso)::date into v_hoje from public.academias ac where ac.id = v_academia;
  v_desde := case p_periodo
               when 'semana' then date_trunc('week', v_hoje)::date
               when 'mes' then date_trunc('month', v_hoje)::date
             end;
  return query
  with soma as (
    select pa.usuario_id as uid, (count(*) filter (where app.fez_aula(pa)))::integer as n, sum(pa.calorias) as kcal, sum(pa.pontos) as pts, sum(pa.min_alvo) as alvo
      from public.participacoes pa
      join public.aulas a on a.id = pa.aula_id
      join public.usuarios u on u.id = pa.usuario_id and u.treina
     where pa.academia_id = v_academia
       and a.status = 'finalizada'
       and (v_desde is null or a.data >= v_desde)
     group by pa.usuario_id
  ), pos as (
    select s.uid, (rank() over (order by s.pts desc))::integer as lugar, (count(*) over ())::integer as total
      from soma s where s.pts > 0
  )
  select coalesce(s.n, 0), coalesce(s.kcal, 0), coalesce(s.pts, 0), coalesce(s.alvo, 0), p.lugar,
         coalesce((select max(x.total) from pos x), 0)
    from public.usuarios u
    left join soma s on s.uid = u.id
    left join pos p on p.uid = u.id
   where u.id = p_usuario and u.academia_id = v_academia and u.treina;
end
$$;

CREATE OR REPLACE FUNCTION public.aluna_semana()
 RETURNS jsonb
 LANGUAGE sql
 STABLE SECURITY DEFINER
 set search_path = ''
AS $$
  select jsonb_build_object('aulas', count(*), 'pontos', coalesce(sum(x.pontos), 0))
    from public.participacoes x
    join public.aulas a on a.id = x.aula_id
    join public.academias ac on ac.id = a.academia_id
   where x.usuario_id = app.usuario_atual_id() and a.status = 'finalizada' and app.fez_aula(x)
     and a.data >= date_trunc('week', now() at time zone ac.fuso)::date
$$;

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

CREATE OR REPLACE FUNCTION public.aluna_aulas(p_aula uuid DEFAULT NULL::uuid, p_limite integer DEFAULT 100)
 RETURNS TABLE(aula_id uuid, inicio timestamp with time zone, duracao_min smallint, status status_aula, tipo text, zona_alvo smallint, pulseira smallint, pontos numeric, calorias numeric, min_zona jsonb, min_alvo numeric, min_ativos numeric, posicao smallint, turma integer, avulsa boolean)
 LANGUAGE sql
 STABLE SECURITY DEFINER
 set search_path = ''
AS $$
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
   where x.usuario_id = app.usuario_atual_id()
     and (p_aula is null or a.id = p_aula)
     and (a.status <> 'finalizada' or p_aula is not null or app.fez_aula(x))
   order by a.inicio_previsto desc
   limit greatest(1, least(coalesce(p_limite, 100), 500))
$$;

CREATE OR REPLACE FUNCTION public.aluna_aula_detalhe(p_aula uuid)
 RETURNS jsonb
 LANGUAGE plpgsql
 STABLE SECURITY DEFINER
 set search_path = ''
AS $$
declare
  eu uuid := app.usuario_atual_id();
  v record;
begin
  select x.id, a.iniciada_em, a.finalizada_em, u.fc_max into v
    from public.participacoes x
    join public.aulas a on a.id = x.aula_id
    join public.usuarios u on u.id = x.usuario_id
   where x.aula_id = p_aula and x.usuario_id = eu and a.status = 'finalizada';
  if not found then
    return null;
  end if;
  return jsonb_build_object(
    'segundos', extract(epoch from v.finalizada_em - v.iniciada_em)::integer,
    'fc_max', v.fc_max,
    'media', (select round(avg(l.bpm)) from public.leituras_fc l
               where l.participacao_id = v.id and l.ts between v.iniciada_em and v.finalizada_em),
    -- [segundos desde o início, bpm]: o maior de cada 10 s, para o pico aparecer na linha.
    'curva', (select coalesce(jsonb_agg(jsonb_build_array(c.s, c.bpm) order by c.s), '[]') from (
                select (floor(extract(epoch from l.ts - v.iniciada_em) / 10) * 10)::integer as s, max(l.bpm) as bpm
                  from public.leituras_fc l
                 where l.participacao_id = v.id and l.ts between v.iniciada_em and v.finalizada_em
                 group by 1) c),
    'ranking', (select jsonb_agg(jsonb_build_object(
                         'eu', r.eu,
                         'nome', case when r.visivel then app.nome_curto(r.nome) end,
                         'foto', case when r.visivel then r.foto_url end,
                         'pontos', case when r.visivel then r.pontos end,
                         'calorias', case when r.visivel then r.calorias end,
                         'pos_pontos', r.pos_pontos, 'pos_calorias', r.pos_calorias)
                       order by r.pos_pontos, r.pos_calorias, r.eu desc, r.nome)
                  from (select x.usuario_id = eu as eu, u.nome, u.foto_url, x.pontos, x.calorias,
                               x.usuario_id = eu or (app.termo_situacao(u.id) <> 'revogado' and app.exclusao_pendente(u.id) is null) as visivel,
                               rank() over (order by x.pontos desc) as pos_pontos,
                               rank() over (order by x.calorias desc) as pos_calorias
                          from public.participacoes x
                          join public.usuarios u on u.id = x.usuario_id
                         where x.aula_id = p_aula and (x.usuario_id = eu or app.fez_aula(x))) r));
end $$;
