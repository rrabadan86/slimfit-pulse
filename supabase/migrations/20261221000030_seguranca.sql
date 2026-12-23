-- Permissões (D74): foto só da própria aluna ou para a equipe; pulseira e aula finalizada só o admin mexe.

do $$
begin
  if not exists (select 1 from pg_namespace where nspname = 'storage') then
    return; -- Postgres de teste local
  end if;
  execute 'drop policy fotos_ler on storage.objects';
  execute $p$create policy fotos_ler on storage.objects for select to authenticated
    using (bucket_id = 'fotos' and (storage.foldername(name))[1] = app.academia_atual()::text
           and (app.foto_e_minha(name) or app.e_equipe(app.academia_atual())))$p$;
end $$;

-- A TV entra como professora e grava só o sensor, a bateria e o sinal. O resto é cadastro, do admin (D25).
-- current_user só é 'authenticated' fora das funções security definer, que têm as próprias regras.
create function app.pulseira_so_admin() returns trigger
language plpgsql set search_path = '' as $$
begin
  if current_user = 'authenticated' and not app.e_admin(old.academia_id)
     and (new.id, new.academia_id, new.numero, new.modelo, new.ant_id, new.status, new.arquivada_em, new.dona_id)
         is distinct from (old.id, old.academia_id, old.numero, old.modelo, old.ant_id, old.status, old.arquivada_em, old.dona_id) then
    raise exception 'só o admin muda o cadastro da pulseira' using errcode = 'insufficient_privilege';
  end if;
  return new;
end $$;
create trigger pulseiras_so_admin before update on public.pulseiras
  for each row execute function app.pulseira_so_admin();

create function app.participacao_nao_apagar() returns trigger
language plpgsql set search_path = '' as $$
begin
  if current_user = 'authenticated' and old.aula_status = 'finalizada' and not app.e_admin(old.academia_id) then
    raise exception 'aula finalizada: só o admin apaga participações' using errcode = 'insufficient_privilege';
  end if;
  return old;
end $$;
create trigger participacoes_nao_apagar before delete on public.participacoes
  for each row execute function app.participacao_nao_apagar();

revoke execute on function app.pulseira_so_admin, app.participacao_nao_apagar from public, anon, authenticated;
