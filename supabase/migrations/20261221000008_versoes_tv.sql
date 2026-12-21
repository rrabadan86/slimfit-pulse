-- D29: atualização do app da TV sem reinstalar à mão.
-- O admin envia o APK pela gestão; a TV confere a última versão e baixa sozinha.

create table public.versoes_tv (
  id uuid primary key default gen_random_uuid(),
  academia_id uuid not null references public.academias (id) on delete cascade,
  version_code integer not null check (version_code > 0),
  versao text not null check (versao ~ '^[0-9]+\.[0-9]+\.[0-9]+$'),
  caminho text not null,
  tamanho_bytes bigint not null check (tamanho_bytes > 0),
  sha256 text not null check (sha256 ~ '^[0-9a-f]{64}$'),
  notas text,
  publicada_em timestamptz not null default now(),
  publicada_por uuid references public.usuarios (id) on delete set null default app.usuario_atual_id(),
  unique (academia_id, version_code)
);

alter table public.versoes_tv enable row level security;
create policy versoes_tv_equipe_ler on public.versoes_tv for select to authenticated
  using (app.e_equipe(academia_id));
create policy versoes_tv_admin on public.versoes_tv for all to authenticated
  using (app.e_admin(academia_id)) with check (app.e_admin(academia_id));

revoke all on public.versoes_tv from anon;
grant select, insert, delete on public.versoes_tv to authenticated;

-- Bucket privado "apps-tv", caminho <academia_id>/<version_code>-<versao>.apk.
do $$
begin
  if not exists (select 1 from pg_namespace where nspname = 'storage') then
    raise notice 'schema storage ausente: bucket apps-tv não criado';
    return;
  end if;
  insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
  values ('apps-tv', 'apps-tv', false, 104857600,
          array['application/vnd.android.package-archive', 'application/octet-stream'])
  on conflict (id) do nothing;

  execute $p$create policy apps_tv_equipe_ler on storage.objects for select to authenticated
    using (bucket_id = 'apps-tv' and (storage.foldername(name))[1] = app.academia_atual()::text
           and app.e_equipe(app.academia_atual()))$p$;
  execute $p$create policy apps_tv_admin_inserir on storage.objects for insert to authenticated
    with check (bucket_id = 'apps-tv' and (storage.foldername(name))[1] = app.academia_atual()::text
                and app.e_admin(app.academia_atual()))$p$;
  execute $p$create policy apps_tv_admin_excluir on storage.objects for delete to authenticated
    using (bucket_id = 'apps-tv' and (storage.foldername(name))[1] = app.academia_atual()::text
           and app.e_admin(app.academia_atual()))$p$;
end $$;
