-- Fase 2 (gestão): e-mail de login, professora cadastra alunas, fotos e resumo de pulseiras.
-- PAR-Q fica em espera (D20): a tabela public.parq existe mas não é usada pela gestão.

-- ------------------------------------------------------------ usuarios
alter table public.usuarios add column email text
  check (email is null or (email = lower(email) and email ~ '^[^@\s]+@[^@\s]+\.[^@\s]+$'));
alter table public.usuarios add constraint usuarios_email_unico unique (academia_id, email);

-- A professora (coach) cadastra e edita alunas; equipe e perfis continuam só com o admin.
create policy usuarios_equipe_inserir_aluna on public.usuarios for insert to authenticated
  with check (app.e_equipe(academia_id) and perfil = 'aluna');
create policy usuarios_equipe_alterar_aluna on public.usuarios for update to authenticated
  using (app.e_equipe(academia_id) and perfil = 'aluna')
  with check (app.e_equipe(academia_id) and perfil = 'aluna');

-- O vínculo com o login (auth_user_id) só é mexido pelo servidor (service_role) ou pelo admin.
-- Sem security definer de propósito: current_user precisa ser o papel de quem chamou.
create or replace function app.proteger_login() returns trigger
language plpgsql set search_path = '' as $$
begin
  if current_user = 'authenticated'
     and new.auth_user_id is distinct from (case when tg_op = 'UPDATE' then old.auth_user_id end)
     and not app.e_admin(new.academia_id) then
    raise exception 'só o admin pode ligar um login ao cadastro' using errcode = 'insufficient_privilege';
  end if;
  return new;
end $$;
create trigger usuarios_proteger_login before insert or update on public.usuarios
  for each row execute function app.proteger_login();

-- ------------------------------------------------------------ pulseiras
-- ble_id no formato do Android: AA:BB:CC:DD:EE:FF (maiúsculas).
alter table public.pulseiras add constraint pulseiras_ble_id_formato
  check (ble_id is null or ble_id ~ '^[0-9A-F]{2}(:[0-9A-F]{2}){5}$');

-- Resumo para a gestão: última aluna que usou cada pulseira.
create view public.pulseiras_resumo with (security_invoker = true) as
select p.*, ult.usuario_nome as ultima_aluna, ult.data as ultima_aula
from public.pulseiras p
left join lateral (
  select u.nome as usuario_nome, a.data
  from public.participacoes pa
  join public.usuarios u on u.id = pa.usuario_id
  join public.aulas a on a.id = pa.aula_id
  where pa.pulseira_id = p.id
  order by pa.vinculada_em desc
  limit 1
) ult on true;
revoke all on public.pulseiras_resumo from anon;
grant select on public.pulseiras_resumo to authenticated;

-- ---------------------------------------------------------------- fotos
-- Bucket privado "fotos", caminho <academia_id>/<usuario_id>-<carimbo>.jpg.
-- Só existe no Supabase (o schema storage não existe no Postgres de teste local).
do $$
begin
  if not exists (select 1 from pg_namespace where nspname = 'storage') then
    raise notice 'schema storage ausente: bucket de fotos não criado';
    return;
  end if;
  insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
  values ('fotos', 'fotos', false, 5242880, array['image/jpeg', 'image/png', 'image/webp'])
  on conflict (id) do nothing;

  execute $p$create policy fotos_ler on storage.objects for select to authenticated
    using (bucket_id = 'fotos' and (storage.foldername(name))[1] = app.academia_atual()::text)$p$;
  execute $p$create policy fotos_equipe_inserir on storage.objects for insert to authenticated
    with check (bucket_id = 'fotos' and (storage.foldername(name))[1] = app.academia_atual()::text
                and app.e_equipe(app.academia_atual()))$p$;
  execute $p$create policy fotos_equipe_alterar on storage.objects for update to authenticated
    using (bucket_id = 'fotos' and (storage.foldername(name))[1] = app.academia_atual()::text
           and app.e_equipe(app.academia_atual()))$p$;
  execute $p$create policy fotos_equipe_excluir on storage.objects for delete to authenticated
    using (bucket_id = 'fotos' and (storage.foldername(name))[1] = app.academia_atual()::text
           and app.e_equipe(app.academia_atual()))$p$;
end $$;
