-- D56: a exclusão de 30 dias leva tudo, inclusive o nome e o registro do termo. Não sobra cadastro "apagado".
create or replace function app.apagar_aluna(p_usuario uuid, p_por uuid) returns void
language plpgsql volatile security definer set search_path = '' as $$
declare u public.usuarios;
begin
  select * into u from public.usuarios where id = p_usuario for update;
  if u.id is null or u.perfil <> 'aluna' or u.ativo then
    raise exception 'só dá para apagar aluna com o cadastro inativo' using errcode = 'check_violation';
  end if;
  if exists (select 1 from public.participacoes where usuario_id = u.id and aula_status = 'em_andamento') then
    raise exception 'ela está numa aula em andamento: espere terminar' using errcode = 'check_violation';
  end if;
  insert into public.exclusoes_restos (academia_id, usuario_id, auth_user_id) values (u.academia_id, u.id, u.auth_user_id);
  delete from public.participacoes where usuario_id = u.id; -- leituras_fc saem em cascata
  delete from public.usuarios where id = u.id; -- termo, metas, desafios e PAR-Q saem em cascata
end $$;

create or replace function public.servico_exclusoes() returns jsonb
language plpgsql volatile security definer set search_path = '' as $$
declare
  a record;
  v_apagadas int := 0;
  v_falhas int := 0;
  v_pedidos int;
begin
  for a in select u.id from public.usuarios u
            where u.perfil = 'aluna' and not u.ativo and u.inativa_desde <= now() - interval '30 days'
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

create or replace function app.marcar_inativa() returns trigger
language plpgsql set search_path = '' as $$
begin
  new.inativa_desde := case when new.perfil = 'aluna' and not new.ativo
    then coalesce(case when tg_op = 'UPDATE' then old.inativa_desde end, now()) end;
  return new;
end $$;

alter table public.usuarios drop column apagada_em;
