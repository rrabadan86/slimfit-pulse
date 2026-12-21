-- RLS por perfil (admin, coach, aluna) e academia_id em todas as tabelas.
-- As funções auxiliares ficam no schema `app`, que não é exposto pela API.

grant usage on schema app to authenticated, anon;

-- Usuário do sistema ligado ao login atual (null se não houver).
create or replace function app.usuario_atual() returns public.usuarios
language sql stable security definer set search_path = '' as $$
  select u.* from public.usuarios u where u.auth_user_id = auth.uid() and u.ativo
$$;

create or replace function app.usuario_atual_id() returns uuid
language sql stable security definer set search_path = '' as $$
  select u.id from public.usuarios u where u.auth_user_id = auth.uid() and u.ativo
$$;

create or replace function app.academia_atual() returns uuid
language sql stable security definer set search_path = '' as $$
  select u.academia_id from public.usuarios u where u.auth_user_id = auth.uid() and u.ativo
$$;

create or replace function app.perfil_atual() returns public.perfil
language sql stable security definer set search_path = '' as $$
  select u.perfil from public.usuarios u where u.auth_user_id = auth.uid() and u.ativo
$$;

-- Membro da academia com um dos perfis informados.
create or replace function app.tem_perfil(academia uuid, variadic perfis public.perfil[]) returns boolean
language sql stable security definer set search_path = '' as $$
  select exists (
    select 1 from public.usuarios u
    where u.auth_user_id = auth.uid() and u.ativo and u.academia_id = academia and u.perfil = any (perfis)
  )
$$;

create or replace function app.e_membro(academia uuid) returns boolean
language sql stable security definer set search_path = '' as $$
  select app.tem_perfil(academia, 'admin', 'coach', 'aluna')
$$;

create or replace function app.e_equipe(academia uuid) returns boolean
language sql stable security definer set search_path = '' as $$
  select app.tem_perfil(academia, 'admin', 'coach')
$$;

create or replace function app.e_admin(academia uuid) returns boolean
language sql stable security definer set search_path = '' as $$
  select app.tem_perfil(academia, 'admin')
$$;

grant execute on all functions in schema app to authenticated;
revoke execute on all functions in schema app from anon, public;

-- Ativa RLS em todas as tabelas do schema public.
do $$
declare t text;
begin
  for t in select tablename from pg_tables where schemaname = 'public' loop
    execute format('alter table public.%I enable row level security', t);
  end loop;
end $$;

-- ------------------------------------------------------------- academias
create policy academias_ler on public.academias for select to authenticated
  using (app.e_membro(id));
create policy academias_admin_alterar on public.academias for update to authenticated
  using (app.e_admin(id)) with check (app.e_admin(id));

-- ------------------------------------- cadastros lidos por todas da academia
-- salas, tipos_aula, grades, aulas, receptores: leitura para membros.
create policy salas_ler on public.salas for select to authenticated using (app.e_membro(academia_id));
create policy salas_admin on public.salas for all to authenticated
  using (app.e_admin(academia_id)) with check (app.e_admin(academia_id));

create policy tipos_aula_ler on public.tipos_aula for select to authenticated using (app.e_membro(academia_id));
create policy tipos_aula_admin on public.tipos_aula for all to authenticated
  using (app.e_admin(academia_id)) with check (app.e_admin(academia_id));

create policy grades_ler on public.grades for select to authenticated using (app.e_membro(academia_id));
create policy grades_admin on public.grades for all to authenticated
  using (app.e_admin(academia_id)) with check (app.e_admin(academia_id));

-- Aulas: coach (e a TV, que entra como coach — D11) inicia e finaliza.
create policy aulas_ler on public.aulas for select to authenticated using (app.e_membro(academia_id));
create policy aulas_equipe_inserir on public.aulas for insert to authenticated
  with check (app.e_equipe(academia_id));
create policy aulas_equipe_alterar on public.aulas for update to authenticated
  using (app.e_equipe(academia_id)) with check (app.e_equipe(academia_id));
create policy aulas_admin_excluir on public.aulas for delete to authenticated using (app.e_admin(academia_id));

create policy receptores_ler on public.receptores for select to authenticated using (app.e_equipe(academia_id));
create policy receptores_equipe_alterar on public.receptores for update to authenticated
  using (app.e_equipe(academia_id)) with check (app.e_equipe(academia_id));
create policy receptores_admin on public.receptores for all to authenticated
  using (app.e_admin(academia_id)) with check (app.e_admin(academia_id));

-- ------------------------------------------------------------- pulseiras
-- A aluna só vê pulseiras ativas (manutenção não aparece no app); a disponibilidade
-- por aula vem de public.pulseiras_da_aula(), que não expõe quem está com qual.
create policy pulseiras_equipe_ler on public.pulseiras for select to authenticated
  using (app.e_equipe(academia_id));
create policy pulseiras_aluna_ler on public.pulseiras for select to authenticated
  using (app.tem_perfil(academia_id, 'aluna') and status = 'ativa');
create policy pulseiras_equipe_alterar on public.pulseiras for update to authenticated
  using (app.e_equipe(academia_id)) with check (app.e_equipe(academia_id));
create policy pulseiras_admin on public.pulseiras for all to authenticated
  using (app.e_admin(academia_id)) with check (app.e_admin(academia_id));

-- --------------------------------------------------------------- usuarios
create policy usuarios_ler_proprio on public.usuarios for select to authenticated
  using (auth_user_id = auth.uid());
create policy usuarios_equipe_ler on public.usuarios for select to authenticated
  using (app.e_equipe(academia_id));
create policy usuarios_admin on public.usuarios for all to authenticated
  using (app.e_admin(academia_id)) with check (app.e_admin(academia_id));

-- ------------------------------------------------------------------- parq
create policy parq_ler_proprio on public.parq for select to authenticated
  using (usuario_id = app.usuario_atual_id());
create policy parq_equipe on public.parq for all to authenticated
  using (app.e_equipe(academia_id)) with check (app.e_equipe(academia_id));

-- ---------------------------------------------------------- participacoes
-- Aluna lê as próprias; vincular/desvincular só pelas funções public.vincular_pulseira
-- e public.desvincular_pulseira, que aplicam a regra da aula da vez.
create policy participacoes_ler_proprias on public.participacoes for select to authenticated
  using (usuario_id = app.usuario_atual_id());
create policy participacoes_equipe on public.participacoes for all to authenticated
  using (app.e_equipe(academia_id)) with check (app.e_equipe(academia_id));

-- ------------------------------------------------------------- leituras_fc
create policy leituras_ler_proprias on public.leituras_fc for select to authenticated
  using (exists (
    select 1 from public.participacoes p
    where p.id = participacao_id and p.usuario_id = app.usuario_atual_id()
  ));
create policy leituras_equipe_ler on public.leituras_fc for select to authenticated
  using (app.e_equipe(academia_id));
create policy leituras_equipe_inserir on public.leituras_fc for insert to authenticated
  with check (app.e_equipe(academia_id));
create policy leituras_admin_excluir on public.leituras_fc for delete to authenticated
  using (app.e_admin(academia_id));

-- ------------------------------------------------- desafios, metas, rankings
create policy desafios_ler on public.desafios for select to authenticated using (app.e_membro(academia_id));
create policy desafios_equipe on public.desafios for all to authenticated
  using (app.e_equipe(academia_id)) with check (app.e_equipe(academia_id));

create policy desafio_participantes_ler on public.desafio_participantes for select to authenticated
  using (app.e_membro(academia_id));
create policy desafio_participantes_equipe on public.desafio_participantes for all to authenticated
  using (app.e_equipe(academia_id)) with check (app.e_equipe(academia_id));

create policy metas_ler_proprias on public.metas for select to authenticated
  using (usuario_id = app.usuario_atual_id());
create policy metas_equipe on public.metas for all to authenticated
  using (app.e_equipe(academia_id)) with check (app.e_equipe(academia_id));

-- Nada é acessível sem login.
revoke all on all tables in schema public from anon;
