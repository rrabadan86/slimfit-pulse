-- D55: 30 dias depois de a equipe desativar o cadastro de uma aluna, os dados dela são apagados.
-- O banco apaga o que é dele; foto e login saem pela API do Supabase, a partir de `exclusoes_restos`.

alter table public.usuarios
  add column inativa_desde timestamptz,
  add column apagada_em timestamptz;
comment on column public.usuarios.inativa_desde is 'Início dos 30 dias até a exclusão (D55). Só alunas; mantido por gatilho.';
comment on column public.usuarios.apagada_em is 'Dados apagados: ficaram só o nome e o histórico do termo (D55).';

-- As duas datas não são editáveis pela API. Sem security definer: current_user precisa ser quem chamou.
create or replace function app.marcar_inativa() returns trigger
language plpgsql set search_path = '' as $$
declare
  antes timestamptz := case when tg_op = 'UPDATE' then old.inativa_desde end;
  apagada timestamptz := case when tg_op = 'UPDATE' then old.apagada_em end;
begin
  new.inativa_desde := case when new.perfil = 'aluna' and not new.ativo then coalesce(antes, now()) end;
  if new.ativo then
    new.apagada_em := null; -- voltou a treinar
  elsif current_user in ('authenticated', 'service_role') then
    new.apagada_em := apagada;
  end if;
  return new;
end $$;
create trigger usuarios_marcar_inativa before insert or update on public.usuarios
  for each row execute function app.marcar_inativa();

-- Quem já está inativa hoje ganha 30 dias a partir de agora.
update public.usuarios set ativo = false where perfil = 'aluna' and not ativo;

-- O que falta apagar fora do banco. Só o servidor (service_role) lê e baixa.
create table public.exclusoes_restos (
  id bigint generated always as identity primary key,
  academia_id uuid not null,
  usuario_id uuid,   -- fotos em <academia>/<usuária>-*
  auth_user_id uuid, -- login
  criado_em timestamptz not null default now()
);
comment on table public.exclusoes_restos is 'Fotos e logins a remover depois de uma exclusão (D55); a linha some quando termina.';
alter table public.exclusoes_restos enable row level security;
revoke all on public.exclusoes_restos from anon, authenticated;
grant select, delete on public.exclusoes_restos to service_role;

-- Apaga de vez. Quem chama confere permissão e prazo.
create or replace function app.apagar_aluna(p_usuario uuid, p_por uuid) returns void
language plpgsql volatile security definer set search_path = '' as $$
declare u public.usuarios;
begin
  select * into u from public.usuarios where id = p_usuario for update;
  if u.id is null or u.perfil <> 'aluna' or u.ativo or u.apagada_em is not null then
    raise exception 'só dá para apagar aluna com o cadastro inativo' using errcode = 'check_violation';
  end if;
  if exists (select 1 from public.participacoes where usuario_id = u.id and aula_status = 'em_andamento') then
    raise exception 'ela está numa aula em andamento: espere terminar' using errcode = 'check_violation';
  end if;
  insert into public.exclusoes_restos (academia_id, usuario_id, auth_user_id) values (u.academia_id, u.id, u.auth_user_id);
  delete from public.participacoes where usuario_id = u.id; -- leituras_fc saem em cascata
  if exists (select 1 from public.consentimentos where usuario_id = u.id and acao = 'aceito') then
    -- Aceitou o termo algum dia: ficam o nome e o histórico, como prova.
    delete from public.metas where usuario_id = u.id;
    delete from public.desafio_participantes where usuario_id = u.id;
    delete from public.parq where usuario_id = u.id;
    update public.usuarios
       set auth_user_id = null, email = null, foto_url = null, nascimento = null, sexo = null, peso_kg = null, altura_cm = null,
           fc_max_manual = null, evo_id = null, apagada_em = now()
     where id = u.id;
    insert into public.consentimentos (academia_id, usuario_id, acao, origem, registrado_por)
    values (u.academia_id, u.id, 'dados_apagados', 'equipe', p_por);
  else
    delete from public.usuarios where id = u.id; -- o resto sai em cascata
  end if;
end $$;

-- Antes do prazo, só o admin.
create or replace function public.admin_apagar_aluna(p_usuario uuid) returns void
language plpgsql volatile security definer set search_path = '' as $$
begin
  if not exists (select 1 from public.usuarios u where u.id = p_usuario and app.e_admin(u.academia_id)) then
    raise exception 'aluna não encontrada' using errcode = 'no_data_found';
  end if;
  perform app.apagar_aluna(p_usuario, app.usuario_atual_id());
end $$;

-- Rotina diária do servidor. Quem falhar (ex.: em aula) fica para a próxima.
create or replace function public.servico_exclusoes() returns jsonb
language plpgsql volatile security definer set search_path = '' as $$
declare
  a record;
  v_apagadas int := 0;
  v_falhas int := 0;
  v_pedidos int;
begin
  for a in select u.id from public.usuarios u
            where u.perfil = 'aluna' and not u.ativo and u.apagada_em is null and u.inativa_desde <= now() - interval '30 days'
  loop
    begin
      perform app.apagar_aluna(a.id, null);
      v_apagadas := v_apagadas + 1;
    exception when others then
      v_falhas := v_falhas + 1;
      raise warning 'exclusão de % falhou: %', a.id, sqlerrm;
    end;
  end loop;
  with p as (
    delete from public.pedidos_acesso where recusado_em <= now() - interval '30 days' returning academia_id, auth_user_id
  ), r as (
    insert into public.exclusoes_restos (academia_id, auth_user_id) select academia_id, auth_user_id from p returning 1
  ) select count(*) into v_pedidos from r;
  return jsonb_build_object('apagadas', v_apagadas, 'falhas', v_falhas, 'pedidos', v_pedidos);
end $$;

revoke execute on function app.marcar_inativa, app.apagar_aluna from public, anon, authenticated, service_role;
revoke execute on function public.admin_apagar_aluna from public, anon;
grant execute on function public.admin_apagar_aluna to authenticated;
revoke execute on function public.servico_exclusoes from public, anon, authenticated;
grant execute on function public.servico_exclusoes to service_role;
