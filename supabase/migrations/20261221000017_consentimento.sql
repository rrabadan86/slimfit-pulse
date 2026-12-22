-- D45: termo de consentimento (LGPD) para os dados de frequência cardíaca.
-- Termos versionados, histórico de aceites que não se edita, bloqueio opcional da pulseira
-- para quem não aceitou e bloqueio sempre para quem revogou.

create table public.termos (
  id uuid primary key default gen_random_uuid(),
  academia_id uuid not null references public.academias (id) on delete cascade,
  versao integer not null check (versao > 0),
  resumo text not null check (length(btrim(resumo)) > 0),
  texto text not null check (length(btrim(texto)) > 0),
  publicado_por uuid references public.usuarios (id) on delete set null,
  publicado_em timestamptz not null default now(),
  unique (academia_id, versao)
);
comment on table public.termos is 'Versões publicadas do termo de consentimento; texto publicado não muda (D45).';

create type public.acao_consentimento as enum ('aceito', 'revogado', 'exclusao_pedida', 'dados_apagados');
create type public.origem_consentimento as enum ('app', 'papel', 'equipe');

create table public.consentimentos (
  id bigint generated always as identity primary key,
  academia_id uuid not null references public.academias (id) on delete cascade,
  usuario_id uuid not null references public.usuarios (id) on delete cascade,
  termo_id uuid references public.termos (id) on delete cascade,
  acao public.acao_consentimento not null,
  origem public.origem_consentimento not null,
  -- Quem assinou no papel por uma menor de idade.
  responsavel text,
  -- Quem da equipe registrou; nulo quando foi a própria aluna no app.
  registrado_por uuid references public.usuarios (id) on delete set null,
  criado_em timestamptz not null default clock_timestamp(),
  check (acao <> 'aceito' or termo_id is not null)
);
comment on table public.consentimentos is 'Histórico de aceite, revogação e exclusão; só recebe linhas novas (D45).';
create index consentimentos_usuario on public.consentimentos (usuario_id, id desc);
create trigger consentimentos_academia before insert on public.consentimentos
  for each row execute function app.garantir_academia('usuario_id', 'usuarios');

-- Só leitura pela API; gravar só pelas funções abaixo.
alter table public.termos enable row level security;
alter table public.consentimentos enable row level security;
revoke all on public.termos, public.consentimentos from anon, authenticated;
grant select on public.termos, public.consentimentos to authenticated;
create policy termos_ler on public.termos for select to authenticated using (app.e_membro(academia_id));
create policy consentimentos_ler_proprios on public.consentimentos for select to authenticated
  using (usuario_id = app.usuario_atual_id());
create policy consentimentos_equipe_ler on public.consentimentos for select to authenticated
  using (app.e_equipe(academia_id));

-- Nem o servidor edita o histórico. Apagar em cascata (cadastro ou academia excluídos) e soltar
-- a referência de quem registrou continuam possíveis: são gatilhos do próprio banco.
create or replace function app.historico_imutavel() returns trigger
language plpgsql set search_path = '' as $$
begin
  if pg_trigger_depth() > 1 then
    return case when tg_op = 'DELETE' then old else new end;
  end if;
  raise exception 'este histórico não pode ser alterado' using errcode = 'insufficient_privilege';
end $$;
create trigger termos_imutavel before update or delete on public.termos
  for each row execute function app.historico_imutavel();
create trigger consentimentos_imutavel before update or delete on public.consentimentos
  for each row execute function app.historico_imutavel();

-- ------------------------------------------------------------- situação
create or replace function app.termo_vigente(p_academia uuid) returns public.termos
language sql stable security definer set search_path = '' as $$
  select t.* from public.termos t where t.academia_id = p_academia order by t.versao desc limit 1
$$;

-- 'sem_termo' (nada publicado), 'pendente' (não aceitou a versão atual), 'aceito' ou 'revogado'.
create or replace function app.termo_situacao(p_usuario uuid) returns text
language sql stable security definer set search_path = '' as $$
  select case
           when e.acao = 'revogado' then 'revogado'
           when v.id is null then 'sem_termo'
           when e.acao = 'aceito' and e.termo_id = v.id then 'aceito'
           else 'pendente'
         end
    from public.usuarios u
    left join lateral (select t.id from public.termos t where t.academia_id = u.academia_id
                        order by t.versao desc limit 1) v on true
    left join lateral (select c.acao, c.termo_id from public.consentimentos c
                        where c.usuario_id = u.id and c.acao in ('aceito', 'revogado')
                        order by c.id desc limit 1) e on true
   where u.id = p_usuario
$$;

create or replace function app.termo_exigido(p_academia uuid) returns boolean
language sql stable security definer set search_path = '' as $$
  select coalesce((select a.configuracoes -> 'exigir_termo' = 'true'::jsonb from public.academias a where a.id = p_academia), false)
$$;

-- Pedido de exclusão ainda não atendido.
create or replace function app.exclusao_pendente(p_usuario uuid) returns timestamptz
language sql stable security definer set search_path = '' as $$
  select c.criado_em
    from (select x.acao, x.criado_em from public.consentimentos x
           where x.usuario_id = p_usuario and x.acao in ('exclusao_pedida', 'dados_apagados')
           order by x.id desc limit 1) c
   where c.acao = 'exclusao_pedida'
$$;

create or replace function app.e_menor(p_nascimento date) returns boolean
language sql stable set search_path = '' as $$
  select coalesce(p_nascimento > ((now() at time zone 'America/Sao_Paulo')::date - interval '18 years'), false)
$$;

-- ------------------------------------------------------------- bloqueio
-- Um lugar só para app, gestão e TV: ninguém entra na aula com pulseira sem poder.
create or replace function app.participacao_exigir_termo() returns trigger
language plpgsql security definer set search_path = '' as $$
declare
  situacao text := app.termo_situacao(new.usuario_id);
  quem text;
begin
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
create trigger participacoes_termo before insert on public.participacoes
  for each row execute function app.participacao_exigir_termo();

-- Revogou no meio da aula: os batimentos seguintes não são guardados, mesmo que a TV mande.
create or replace function app.leitura_exigir_termo() returns trigger
language plpgsql security definer set search_path = '' as $$
declare revogado_em timestamptz;
begin
  select case when c.acao = 'revogado' then c.criado_em end into revogado_em
    from public.participacoes p
    join public.consentimentos c on c.usuario_id = p.usuario_id and c.acao in ('aceito', 'revogado')
   where p.id = new.participacao_id
   order by c.id desc limit 1;
  if revogado_em is not null and new.ts >= revogado_em then
    return null;
  end if;
  return new;
end $$;
create trigger leituras_termo before insert on public.leituras_fc
  for each row execute function app.leitura_exigir_termo();

-- Tira das aulas que ainda não começaram e grava a revogação.
create or replace function app.revogar_termo_de(p_usuario uuid, p_origem public.origem_consentimento, p_por uuid) returns void
language plpgsql volatile security definer set search_path = '' as $$
declare u public.usuarios;
begin
  select * into u from public.usuarios where id = p_usuario;
  insert into public.consentimentos (academia_id, usuario_id, termo_id, acao, origem, registrado_por)
  values (u.academia_id, u.id, (app.termo_vigente(u.academia_id)).id, 'revogado', p_origem, p_por);
  delete from public.participacoes where usuario_id = u.id and aula_status = 'agendada';
end $$;

-- ---------------------------------------------------------- app da aluna
create or replace function public.meu_termo() returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare
  eu public.usuarios := app.usuario_atual();
  v public.termos;
  e record;
begin
  if eu.id is null then
    return null;
  end if;
  v := app.termo_vigente(eu.academia_id);
  select c.acao, c.origem, c.criado_em, t.versao into e
    from public.consentimentos c left join public.termos t on t.id = c.termo_id
   where c.usuario_id = eu.id and c.acao in ('aceito', 'revogado') order by c.id desc limit 1;
  return jsonb_build_object(
    'situacao', app.termo_situacao(eu.id),
    'exigido', app.termo_exigido(eu.academia_id),
    'versao', v.versao, 'resumo', v.resumo, 'texto', v.texto, 'publicado_em', v.publicado_em,
    'menor', app.e_menor(eu.nascimento),
    'sem_nascimento', eu.nascimento is null,
    'ultima_acao', e.acao, 'ultima_origem', e.origem, 'ultima_em', e.criado_em, 'ultima_versao', e.versao,
    'exclusao_pedida_em', app.exclusao_pendente(eu.id));
end $$;

-- p_versao: a versão que ela leu na tela (se saiu outra enquanto isso, precisa ler de novo).
create or replace function public.aceitar_termo(p_versao integer) returns void
language plpgsql volatile security definer set search_path = '' as $$
declare
  eu public.usuarios := app.usuario_atual();
  v public.termos;
begin
  if eu.id is null or eu.perfil <> 'aluna' then
    raise exception 'só a aluna aceita o termo pelo app' using errcode = 'insufficient_privilege';
  end if;
  v := app.termo_vigente(eu.academia_id);
  if v.id is null or v.versao is distinct from p_versao then
    raise exception 'o termo mudou: leia a versão nova' using errcode = 'check_violation';
  end if;
  if app.e_menor(eu.nascimento) then
    raise exception 'menor de 18 anos: o termo é em papel, assinado pelo responsável' using errcode = 'check_violation';
  end if;
  if app.termo_situacao(eu.id) = 'aceito' then
    return; -- toque duplo
  end if;
  insert into public.consentimentos (academia_id, usuario_id, termo_id, acao, origem)
  values (eu.academia_id, eu.id, v.id, 'aceito', 'app');
end $$;

create or replace function public.revogar_termo() returns void
language plpgsql volatile security definer set search_path = '' as $$
declare eu public.usuarios := app.usuario_atual();
begin
  if eu.id is null or eu.perfil <> 'aluna' then
    raise exception 'só a aluna revoga o próprio termo' using errcode = 'insufficient_privilege';
  end if;
  if app.termo_situacao(eu.id) <> 'revogado' then
    perform app.revogar_termo_de(eu.id, 'app', null);
  end if;
end $$;

-- Pedir a exclusão também revoga: não faz sentido apagar e continuar coletando.
create or replace function public.pedir_exclusao_dados() returns void
language plpgsql volatile security definer set search_path = '' as $$
declare eu public.usuarios := app.usuario_atual();
begin
  if eu.id is null or eu.perfil <> 'aluna' then
    raise exception 'só a aluna pede a exclusão dos próprios dados' using errcode = 'insufficient_privilege';
  end if;
  perform public.revogar_termo();
  if app.exclusao_pendente(eu.id) is null then
    insert into public.consentimentos (academia_id, usuario_id, acao, origem) values (eu.academia_id, eu.id, 'exclusao_pedida', 'app');
  end if;
end $$;

-- --------------------------------------------------------------- gestão
-- Situação de cada aluna (ou só de uma).
create or replace function public.gestao_termos(p_usuario uuid default null)
returns table (usuario_id uuid, situacao text, em timestamptz, versao integer, origem public.origem_consentimento,
               responsavel text, registrado_por text, exclusao_pedida_em timestamptz)
language sql stable security definer set search_path = '' as $$
  select u.id, app.termo_situacao(u.id), e.criado_em, t.versao, e.origem, e.responsavel, r.nome, app.exclusao_pendente(u.id)
    from public.usuarios u
    left join lateral (select * from public.consentimentos c
                        where c.usuario_id = u.id and c.acao in ('aceito', 'revogado') order by c.id desc limit 1) e on true
    left join public.termos t on t.id = e.termo_id
    left join public.usuarios r on r.id = e.registrado_por
   where u.academia_id = app.academia_atual() and app.e_equipe(u.academia_id) and u.perfil = 'aluna'
     and (p_usuario is null or u.id = p_usuario)
$$;

-- Termo assinado em papel, ou revogação pedida na recepção.
create or replace function public.equipe_registrar_termo(p_usuario uuid, p_aceito boolean, p_responsavel text default null)
returns void language plpgsql volatile security definer set search_path = '' as $$
declare
  u public.usuarios;
  v public.termos;
  resp text := nullif(btrim(coalesce(p_responsavel, '')), '');
begin
  select * into u from public.usuarios where id = p_usuario;
  if u.id is null or u.perfil <> 'aluna' or not app.e_equipe(u.academia_id) then
    raise exception 'aluna não encontrada' using errcode = 'no_data_found';
  end if;
  if p_aceito is null then
    raise exception 'diga se ela aceitou ou revogou' using errcode = 'check_violation';
  end if;
  if not p_aceito then
    if app.termo_situacao(u.id) <> 'revogado' then
      perform app.revogar_termo_de(u.id, 'equipe', app.usuario_atual_id());
    end if;
    return;
  end if;
  v := app.termo_vigente(u.academia_id);
  if v.id is null then
    raise exception 'publique o termo antes de registrar aceites' using errcode = 'check_violation';
  end if;
  if app.e_menor(u.nascimento) and resp is null then
    raise exception 'menor de 18 anos: informe o nome do responsável que assinou' using errcode = 'check_violation';
  end if;
  insert into public.consentimentos (academia_id, usuario_id, termo_id, acao, origem, responsavel, registrado_por)
  values (u.academia_id, u.id, v.id, 'aceito', 'papel', resp, app.usuario_atual_id());
end $$;

create or replace function public.admin_publicar_termo(p_resumo text, p_texto text) returns integer
language plpgsql volatile security definer set search_path = '' as $$
declare
  acad uuid := app.academia_atual();
  n integer;
begin
  if acad is null or not app.e_admin(acad) then
    raise exception 'só o admin publica o termo' using errcode = 'insufficient_privilege';
  end if;
  if p_resumo ~ '\[PREENCHER' or p_texto ~ '\[PREENCHER' then
    raise exception 'ainda há trechos [PREENCHER] no texto' using errcode = 'check_violation';
  end if;
  perform 1 from public.academias where id = acad for update;
  select coalesce(max(versao), 0) + 1 into n from public.termos where academia_id = acad;
  insert into public.termos (academia_id, versao, resumo, texto, publicado_por)
  values (acad, n, btrim(p_resumo), btrim(p_texto), app.usuario_atual_id());
  return n;
end $$;

create or replace function public.admin_exigir_termo(p_exigir boolean) returns void
language plpgsql volatile security definer set search_path = '' as $$
declare acad uuid := app.academia_atual();
begin
  if acad is null or not app.e_admin(acad) then
    raise exception 'só o admin muda o bloqueio' using errcode = 'insufficient_privilege';
  end if;
  if p_exigir and (app.termo_vigente(acad)).id is null then
    raise exception 'publique o termo antes de ligar o bloqueio' using errcode = 'check_violation';
  end if;
  update public.academias set configuracoes = configuracoes || jsonb_build_object('exigir_termo', coalesce(p_exigir, false)) where id = acad;
end $$;

-- Atende ao pedido de exclusão: apaga aulas, batimentos, metas, desafios, PAR-Q, peso, altura e FC manual.
-- Nome, contato, nascimento e o histórico do termo ficam. Só com pedido em aberto.
create or replace function public.admin_apagar_dados(p_usuario uuid) returns void
language plpgsql volatile security definer set search_path = '' as $$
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
  delete from public.metas where usuario_id = u.id;
  delete from public.desafio_participantes where usuario_id = u.id;
  delete from public.parq where usuario_id = u.id;
  update public.usuarios set peso_kg = null, altura_cm = null, fc_max_manual = null where id = u.id;
  insert into public.consentimentos (academia_id, usuario_id, acao, origem, registrado_por)
  values (u.academia_id, u.id, 'dados_apagados', 'equipe', app.usuario_atual_id());
end $$;

revoke execute on function public.meu_termo, public.aceitar_termo, public.revogar_termo, public.pedir_exclusao_dados,
  public.gestao_termos, public.equipe_registrar_termo, public.admin_publicar_termo, public.admin_exigir_termo,
  public.admin_apagar_dados from public, anon;
grant execute on function public.meu_termo, public.aceitar_termo, public.revogar_termo, public.pedir_exclusao_dados,
  public.gestao_termos, public.equipe_registrar_termo, public.admin_publicar_termo, public.admin_exigir_termo,
  public.admin_apagar_dados to authenticated;
-- Auxiliares: só por dentro das funções e gatilhos acima.
revoke execute on function app.historico_imutavel, app.termo_vigente, app.termo_situacao, app.termo_exigido,
  app.exclusao_pendente, app.e_menor, app.participacao_exigir_termo, app.leitura_exigir_termo, app.revogar_termo_de
  from public, anon, authenticated;
