-- SlimFit Pulse — schema base (SPEC → "Modelo de dados").
-- Todas as tabelas têm academia_id (D7). A consistência com a tabela-mãe é
-- garantida pelo gatilho app.garantir_academia, que também preenche o campo.

create schema if not exists app;

-- ---------------------------------------------------------------- tipos
create type public.perfil as enum ('admin', 'coach', 'aluna');
create type public.sexo as enum ('F', 'M');
create type public.status_aula as enum ('agendada', 'em_andamento', 'finalizada');
create type public.status_pulseira as enum ('ativa', 'manutencao');
create type public.tipo_receptor as enum ('ble', 'ant');
create type public.resultado_parq as enum ('apto', 'apto_com_restricao', 'inapto');

-- ------------------------------------------------- utilitários de gatilho
create or replace function app.tocar_atualizado_em() returns trigger
language plpgsql as $$
begin
  new.atualizado_em := now();
  return new;
end $$;

-- Preenche/valida academia_id a partir da tabela-mãe.
-- Uso: execute function app.garantir_academia('<coluna_fk>', '<tabela_mae>')
create or replace function app.garantir_academia() returns trigger
language plpgsql security definer set search_path = '' as $$
declare
  fk_col text := tg_argv[0];
  mae text := tg_argv[1];
  fk_val uuid := (to_jsonb(new) ->> fk_col)::uuid;
  academia_mae uuid;
begin
  if fk_val is null then
    if new.academia_id is null then
      raise exception '%.academia_id é obrigatório', tg_table_name;
    end if;
    return new;
  end if;
  execute format('select academia_id from public.%I where id = $1', mae) into academia_mae using fk_val;
  if academia_mae is null then
    raise exception '% % não encontrado(a)', mae, fk_val;
  end if;
  if new.academia_id is null then
    new.academia_id := academia_mae;
  elsif new.academia_id <> academia_mae then
    raise exception '%.academia_id (%) difere de %.academia_id (%)', tg_table_name, new.academia_id, mae, academia_mae;
  end if;
  return new;
end $$;

-- FC máxima pela idade (Tanaka, D3).
create or replace function app.fc_max_tanaka(nascimento date, referencia date default current_date)
returns smallint language sql immutable as $$
  select round(208 - 0.7 * extract(year from age(referencia, nascimento)))::smallint
$$;

-- Valida um mapa {"1": n, ..., "5": n} com números não negativos (pontos, minutos por zona).
create or replace function app.mapa_zonas_valido(m jsonb) returns boolean
language sql immutable as $$
  select jsonb_typeof(m) = 'object'
     and (select count(*) from jsonb_object_keys(m)) = 5
     and (select bool_and(k.chave in ('1','2','3','4','5') and jsonb_typeof(k.valor) = 'number' and (k.valor::text)::numeric >= 0)
            from jsonb_each(m) as k(chave, valor))
$$;

-- --------------------------------------------------------------- tabelas
create table public.academias (
  id uuid primary key default gen_random_uuid(),
  nome text not null,
  fuso text not null default 'America/Sao_Paulo',
  configuracoes jsonb not null default '{}'::jsonb,
  criado_em timestamptz not null default now(),
  atualizado_em timestamptz not null default now()
);
comment on table public.academias is 'A própria academia é a raiz do multi-tenant: academia_id = id.';

create table public.salas (
  id uuid primary key default gen_random_uuid(),
  academia_id uuid not null references public.academias (id) on delete cascade,
  nome text not null,
  criado_em timestamptz not null default now(),
  unique (academia_id, nome)
);

create table public.usuarios (
  id uuid primary key default gen_random_uuid(),
  academia_id uuid not null references public.academias (id) on delete cascade,
  auth_user_id uuid unique references auth.users (id) on delete set null,
  perfil public.perfil not null default 'aluna',
  nome text not null,
  foto_url text,
  nascimento date,
  sexo public.sexo,
  peso_kg numeric(5, 1) check (peso_kg is null or peso_kg between 20 and 300),
  altura_cm numeric(5, 1) check (altura_cm is null or altura_cm between 100 and 250),
  fc_max smallint check (fc_max is null or fc_max between 100 and 240),
  fc_max_manual smallint check (fc_max_manual is null or fc_max_manual between 100 and 240),
  evo_id text,
  ativo boolean not null default true,
  criado_em timestamptz not null default now(),
  atualizado_em timestamptz not null default now(),
  unique (academia_id, evo_id)
);
comment on column public.usuarios.fc_max is 'FC máxima efetiva: fc_max_manual se houver, senão Tanaka pela idade (gatilho).';
create index usuarios_academia_perfil on public.usuarios (academia_id, perfil);

create or replace function app.calcular_fc_max() returns trigger
language plpgsql as $$
begin
  new.fc_max := coalesce(new.fc_max_manual,
                         case when new.nascimento is not null then app.fc_max_tanaka(new.nascimento) end);
  return new;
end $$;
create trigger usuarios_fc_max before insert or update of nascimento, fc_max_manual on public.usuarios
  for each row execute function app.calcular_fc_max();
create trigger usuarios_atualizado before update on public.usuarios
  for each row execute function app.tocar_atualizado_em();

create table public.parq (
  id uuid primary key default gen_random_uuid(),
  academia_id uuid not null references public.academias (id) on delete cascade,
  usuario_id uuid not null references public.usuarios (id) on delete cascade,
  data date not null default current_date,
  resultado public.resultado_parq not null,
  respostas jsonb,
  validade date,
  criado_em timestamptz not null default now(),
  check (validade is null or validade >= data)
);
create index parq_usuario on public.parq (usuario_id, data desc);
create trigger parq_academia before insert or update on public.parq
  for each row execute function app.garantir_academia('usuario_id', 'usuarios');

create table public.tipos_aula (
  id uuid primary key default gen_random_uuid(),
  academia_id uuid not null references public.academias (id) on delete cascade,
  nome text not null,
  zona_alvo smallint not null check (zona_alvo between 1 and 5),
  -- Pontos por minuto em cada zona: {"1": n, ..., "5": n}
  pontos_por_zona jsonb not null default '{"1":0,"2":0,"3":0,"4":0,"5":0}'::jsonb,
  criado_em timestamptz not null default now(),
  unique (academia_id, nome),
  constraint pontos_por_zona_valido check (app.mapa_zonas_valido(pontos_por_zona))
);

create table public.grades (
  id uuid primary key default gen_random_uuid(),
  academia_id uuid not null references public.academias (id) on delete cascade,
  sala_id uuid not null references public.salas (id) on delete cascade,
  tipo_aula_id uuid not null references public.tipos_aula (id),
  -- 0 = domingo … 6 = sábado (igual a extract(dow))
  dias_semana smallint[] not null check (cardinality(dias_semana) > 0 and dias_semana <@ array[0,1,2,3,4,5,6]::smallint[]),
  hora_inicio time not null,
  duracao_min smallint not null check (duracao_min between 10 and 240),
  vagas smallint not null default 9 check (vagas between 1 and 50),
  ativa boolean not null default true,
  criado_em timestamptz not null default now()
);
create trigger grades_academia before insert or update on public.grades
  for each row execute function app.garantir_academia('sala_id', 'salas');

create table public.aulas (
  id uuid primary key default gen_random_uuid(),
  academia_id uuid not null references public.academias (id) on delete cascade,
  grade_id uuid not null references public.grades (id) on delete cascade,
  -- Cópias da grade no momento da geração: mudar a grade não reescreve aulas passadas.
  sala_id uuid not null references public.salas (id),
  tipo_aula_id uuid not null references public.tipos_aula (id),
  data date not null,
  inicio_previsto timestamptz not null,
  duracao_min smallint not null check (duracao_min between 10 and 240),
  status public.status_aula not null default 'agendada',
  iniciada_em timestamptz,
  finalizada_em timestamptz,
  criado_em timestamptz not null default now(),
  unique (grade_id, data),
  check (status <> 'em_andamento' or iniciada_em is not null),
  check (status <> 'finalizada' or (iniciada_em is not null and finalizada_em is not null and finalizada_em >= iniciada_em))
);
create index aulas_sala_inicio on public.aulas (sala_id, inicio_previsto);
-- Nunca duas aulas em andamento na mesma sala (regra 3 / D1).
create unique index aulas_uma_em_andamento_por_sala on public.aulas (sala_id) where status = 'em_andamento';
create trigger aulas_academia before insert or update on public.aulas
  for each row execute function app.garantir_academia('grade_id', 'grades');

create table public.pulseiras (
  id uuid primary key default gen_random_uuid(),
  academia_id uuid not null references public.academias (id) on delete cascade,
  numero smallint not null check (numero > 0),
  modelo text not null,
  ant_id integer check (ant_id is null or ant_id between 0 and 1048575),
  ble_id text,
  status public.status_pulseira not null default 'ativa',
  bateria smallint check (bateria is null or bateria between 0 and 100),
  ultimo_sinal timestamptz,
  criado_em timestamptz not null default now(),
  unique (academia_id, numero),
  unique (academia_id, ant_id),
  unique (academia_id, ble_id)
);
comment on column public.pulseiras.ant_id is 'Número de dispositivo ANT+ (20 bits: device number + transmission type).';

create table public.receptores (
  id uuid primary key default gen_random_uuid(),
  academia_id uuid not null references public.academias (id) on delete cascade,
  sala_id uuid not null references public.salas (id) on delete cascade,
  tipo public.tipo_receptor not null,
  nome text not null,
  online boolean not null default false,
  versao_app text,
  ultima_sync timestamptz,
  criado_em timestamptz not null default now()
);
create trigger receptores_academia before insert or update on public.receptores
  for each row execute function app.garantir_academia('sala_id', 'salas');

create table public.participacoes (
  id uuid primary key default gen_random_uuid(),
  academia_id uuid not null references public.academias (id) on delete cascade,
  aula_id uuid not null references public.aulas (id) on delete cascade,
  usuario_id uuid not null references public.usuarios (id),
  pulseira_id uuid not null references public.pulseiras (id),
  -- Espelho de aulas.status, mantido por gatilho, para a restrição abaixo.
  aula_status public.status_aula not null default 'agendada',
  vinculada_em timestamptz not null default now(),
  pontos numeric(8, 2) not null default 0,
  calorias numeric(8, 1) not null default 0,
  -- Minutos em cada zona: {"1": n, ..., "5": n}
  min_zona jsonb not null default '{"1":0,"2":0,"3":0,"4":0,"5":0}'::jsonb
    check (app.mapa_zonas_valido(min_zona)),
  min_alvo numeric(6, 1) not null default 0,
  min_ativos numeric(6, 1) not null default 0,
  posicao smallint check (posicao is null or posicao > 0),
  unique (aula_id, usuario_id),
  unique (aula_id, pulseira_id)
);
-- SPEC: "Uma pulseira só pode estar em uma participação de aula em_andamento por vez".
create unique index participacoes_pulseira_uma_em_andamento
  on public.participacoes (pulseira_id) where aula_status = 'em_andamento';
create index participacoes_usuario on public.participacoes (usuario_id, vinculada_em desc);
create trigger participacoes_academia before insert or update on public.participacoes
  for each row execute function app.garantir_academia('aula_id', 'aulas');

create or replace function app.participacao_copiar_status() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  select a.status into new.aula_status from public.aulas a where a.id = new.aula_id;
  return new;
end $$;
create trigger participacoes_status before insert or update of aula_id on public.participacoes
  for each row execute function app.participacao_copiar_status();

-- Ao mudar o status da aula, propaga para as participações. Se a pulseira já
-- estiver em outra aula em andamento, o índice único acima aborta o início.
create or replace function app.aula_propagar_status() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  update public.participacoes set aula_status = new.status where aula_id = new.id;
  return null;
end $$;
create trigger aulas_propagar_status after update of status on public.aulas
  for each row when (old.status is distinct from new.status)
  execute function app.aula_propagar_status();

-- Pulseira em manutenção não pode ser vinculada; aluna precisa ser da academia e ter perfil aluna.
create or replace function app.participacao_validar() returns trigger
language plpgsql security definer set search_path = '' as $$
declare
  st public.status_pulseira;
  acad_pulseira uuid;
  acad_usuario uuid;
begin
  select status, academia_id into st, acad_pulseira from public.pulseiras where id = new.pulseira_id;
  if st = 'manutencao' and (tg_op = 'INSERT' or new.pulseira_id is distinct from old.pulseira_id) then
    raise exception 'pulseira em manutenção não pode ser vinculada' using errcode = 'check_violation';
  end if;
  select academia_id into acad_usuario from public.usuarios where id = new.usuario_id;
  if acad_pulseira <> new.academia_id or acad_usuario <> new.academia_id then
    raise exception 'pulseira e aluna precisam ser da mesma academia da aula' using errcode = 'check_violation';
  end if;
  return new;
end $$;
create trigger participacoes_validar before insert or update of pulseira_id, usuario_id on public.participacoes
  for each row execute function app.participacao_validar();

-- Leituras a cada 5 s durante a aula; agregadas ao fim em participacoes.
create table public.leituras_fc (
  academia_id uuid not null references public.academias (id) on delete cascade,
  participacao_id uuid not null references public.participacoes (id) on delete cascade,
  ts timestamptz not null,
  bpm smallint not null check (bpm between 20 and 250),
  receptor_id uuid references public.receptores (id) on delete set null,
  primary key (participacao_id, ts)
);
create trigger leituras_academia before insert on public.leituras_fc
  for each row execute function app.garantir_academia('participacao_id', 'participacoes');

-- ------------------------------------------------- rankings, desafios, metas
create type public.tipo_desafio as enum ('ranking', 'equipe');
create type public.tipo_meta as enum ('aulas_semana', 'calorias', 'pontos', 'minutos_ativos');

create table public.desafios (
  id uuid primary key default gen_random_uuid(),
  academia_id uuid not null references public.academias (id) on delete cascade,
  tipo public.tipo_desafio not null,
  nome text not null,
  periodo_inicio date not null,
  periodo_fim date not null,
  -- Ex.: {"metrica": "pontos"} ou {"metrica": "calorias", "equipes": ["Rosa", "Preta"]}
  regras jsonb not null default '{}'::jsonb,
  criado_em timestamptz not null default now(),
  check (periodo_fim >= periodo_inicio)
);

create table public.desafio_participantes (
  academia_id uuid not null references public.academias (id) on delete cascade,
  desafio_id uuid not null references public.desafios (id) on delete cascade,
  usuario_id uuid not null references public.usuarios (id) on delete cascade,
  equipe text,
  primary key (desafio_id, usuario_id)
);
create trigger desafio_participantes_academia before insert or update on public.desafio_participantes
  for each row execute function app.garantir_academia('desafio_id', 'desafios');

create table public.metas (
  id uuid primary key default gen_random_uuid(),
  academia_id uuid not null references public.academias (id) on delete cascade,
  usuario_id uuid not null references public.usuarios (id) on delete cascade,
  tipo public.tipo_meta not null,
  periodo_inicio date not null,
  periodo_fim date,
  -- Ex.: {"alvo": 3} (aulas por semana, vindo do contrato no PainelSF)
  regras jsonb not null default '{}'::jsonb,
  origem text not null default 'manual' check (origem in ('manual', 'painelsf')),
  criado_em timestamptz not null default now(),
  check (periodo_fim is null or periodo_fim >= periodo_inicio)
);
create index metas_usuario on public.metas (usuario_id, periodo_inicio desc);
create trigger metas_academia before insert or update on public.metas
  for each row execute function app.garantir_academia('usuario_id', 'usuarios');
