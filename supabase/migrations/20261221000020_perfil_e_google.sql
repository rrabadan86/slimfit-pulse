-- D51: a aluna edita o próprio perfil; D52: entrar com Google, com pedido de acesso para quem não tem cadastro.

-- ------------------------------------------------------- perfil da aluna
-- Só o que é dela para mudar. Nascimento e sexo entram uma vez, se estiverem vazios: o nascimento define as
-- zonas e se o termo precisa ser em papel. FC máxima, e-mail, perfil e situação ficam com a equipe.
create or replace function public.aluna_salvar_perfil(
  p_nome text, p_altura numeric, p_peso numeric, p_nascimento date default null, p_sexo public.sexo default null
) returns void
language plpgsql volatile security definer set search_path = '' as $$
declare
  eu public.usuarios := app.usuario_atual();
  v_nome text := regexp_replace(btrim(coalesce(p_nome, '')), '\s+', ' ', 'g');
begin
  if eu.id is null or eu.perfil <> 'aluna' then
    raise exception 'só a aluna edita o próprio perfil' using errcode = 'insufficient_privilege';
  end if;
  if length(v_nome) not between 2 and 120 then
    raise exception 'informe o seu nome' using errcode = 'check_violation';
  end if;
  if eu.nascimento is null and not app.nascimento_valido(p_nascimento) then
    raise exception 'data de nascimento inválida' using errcode = 'check_violation';
  end if;
  update public.usuarios
     set nome = v_nome, altura_cm = p_altura, peso_kg = p_peso,
         nascimento = coalesce(nascimento, p_nascimento), sexo = coalesce(sexo, p_sexo)
   where id = eu.id;
end $$;

-- Vazio vale: a data é opcional no perfil.
create or replace function app.nascimento_valido(d date) returns boolean
language sql stable set search_path = '' as $$
  select d is null or d between date '1921-01-01' and current_date - 365
$$;

-- Grava (ou tira, com null) o caminho da foto que ela enviou. O caminho precisa ser o dela.
create or replace function public.aluna_trocar_foto(p_caminho text) returns void
language plpgsql volatile security definer set search_path = '' as $$
declare eu public.usuarios := app.usuario_atual();
begin
  if eu.id is null or eu.perfil <> 'aluna' then
    raise exception 'só a aluna troca a própria foto' using errcode = 'insufficient_privilege';
  end if;
  if p_caminho is not null and not app.foto_e_minha(p_caminho) then
    raise exception 'foto inválida' using errcode = 'insufficient_privilege';
  end if;
  update public.usuarios set foto_url = p_caminho where id = eu.id;
end $$;

-- <academia>/<usuária>-<carimbo>.jpg da própria aluna. Usada também nas regras do bucket.
create or replace function app.foto_e_minha(p_caminho text) returns boolean
language sql stable security definer set search_path = '' as $$
  select exists (
    select 1 from public.usuarios u
     where u.auth_user_id = auth.uid() and u.ativo and u.perfil = 'aluna'
       and p_caminho ~ ('^' || u.academia_id || '/' || u.id || '-[0-9]+\.(jpg|png|webp)$'))
$$;

do $$
begin
  if not exists (select 1 from pg_namespace where nspname = 'storage') then
    return; -- Postgres de teste local
  end if;
  execute $p$create policy fotos_aluna_inserir on storage.objects for insert to authenticated
    with check (bucket_id = 'fotos' and app.foto_e_minha(name))$p$;
  execute $p$create policy fotos_aluna_excluir on storage.objects for delete to authenticated
    using (bucket_id = 'fotos' and app.foto_e_minha(name))$p$;
end $$;

-- ------------------------------------------------------ pedidos de acesso
create table public.pedidos_acesso (
  id uuid primary key default gen_random_uuid(),
  academia_id uuid not null references public.academias (id) on delete cascade,
  auth_user_id uuid not null unique references auth.users (id) on delete cascade,
  email text not null,
  nome text not null check (length(nome) between 2 and 120),
  nascimento date,
  sexo public.sexo,
  altura_cm numeric(5, 1) check (altura_cm is null or altura_cm between 100 and 250),
  peso_kg numeric(5, 1) check (peso_kg is null or peso_kg between 20 and 300),
  recusado_em timestamptz,
  recusado_por uuid references public.usuarios (id) on delete set null,
  criado_em timestamptz not null default now()
);
comment on table public.pedidos_acesso is 'Quem entrou com Google sem ter cadastro (D52). Aprovado, some daqui; recusado, perde os dados pessoais.';
create index pedidos_acesso_abertos on public.pedidos_acesso (academia_id, criado_em) where recusado_em is null;
alter table public.pedidos_acesso enable row level security;
-- A equipe lê; toda escrita passa pelas funções abaixo.
create policy pedidos_acesso_equipe_ler on public.pedidos_acesso for select to authenticated using (app.e_equipe(academia_id));
revoke all on public.pedidos_acesso from anon, authenticated;
grant select on public.pedidos_acesso to authenticated;

-- O login ganhou cadastro (aprovado, ligado pelo e-mail ou pelo link da gestão): o pedido some.
create or replace function app.pedido_resolvido() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  delete from public.pedidos_acesso where auth_user_id = new.auth_user_id;
  return null;
end $$;
create trigger usuarios_pedido_resolvido after insert or update of auth_user_id on public.usuarios
  for each row when (new.auth_user_id is not null) execute function app.pedido_resolvido();

-- E-mail do login atual, só se o Google o confirmou. Digitar um e-mail alheio não serve.
create or replace function app.email_google() returns text
language sql stable security definer set search_path = '' as $$
  select lower(u.email) from auth.users u
   where u.id = auth.uid() and u.email_confirmed_at is not null
     and exists (select 1 from auth.identities i
                  where i.user_id = u.id and i.provider = 'google' and lower(i.identity_data ->> 'email') = lower(u.email))
$$;

-- Chamada depois do Google. Liga o login ao cadastro de aluna com o mesmo e-mail e diz para onde ir:
-- ok | sem_cadastro (pode pedir) | pendente | recusado | recepcao.
create or replace function public.entrar_com_google() returns text
language plpgsql volatile security definer set search_path = '' as $$
declare
  v_email text;
  c public.usuarios;
  p public.pedidos_acesso;
begin
  select * into c from public.usuarios where auth_user_id = auth.uid();
  if c.id is not null then
    return case when c.ativo then 'ok' else 'recepcao' end;
  end if;
  v_email := app.email_google();
  if v_email is null then
    return 'recepcao';
  end if;
  select * into c from public.usuarios where email = v_email order by criado_em limit 1 for update;
  if c.id is not null then
    -- Equipe, cadastro inativo ou já ligado a outro login: não se resolve sozinho.
    if c.perfil <> 'aluna' or not c.ativo or c.auth_user_id is not null then
      return 'recepcao';
    end if;
    update public.usuarios set auth_user_id = auth.uid() where id = c.id;
    return 'ok';
  end if;
  select * into p from public.pedidos_acesso where auth_user_id = auth.uid();
  return case when p.id is null then 'sem_cadastro' when p.recusado_em is null then 'pendente' else 'recusado' end;
end $$;

create or replace function public.pedir_acesso(
  p_nome text, p_nascimento date, p_sexo public.sexo default null, p_altura numeric default null, p_peso numeric default null
) returns void
language plpgsql volatile security definer set search_path = '' as $$
declare v_academia uuid;
begin
  if public.entrar_com_google() <> 'sem_cadastro' then
    return; -- toque duplo, ou a equipe acabou de cadastrar
  end if;
  if p_nascimento is null or not app.nascimento_valido(p_nascimento) then
    raise exception 'data de nascimento inválida' using errcode = 'check_violation';
  end if;
  -- Uma academia por instalação, por enquanto.
  select a.id into v_academia from public.academias a order by a.criado_em limit 1;
  insert into public.pedidos_acesso (academia_id, auth_user_id, email, nome, nascimento, sexo, altura_cm, peso_kg)
  values (v_academia, auth.uid(), app.email_google(), regexp_replace(btrim(p_nome), '\s+', ' ', 'g'), p_nascimento, p_sexo, p_altura, p_peso)
  on conflict (auth_user_id) do nothing;
end $$;

-- p_usuario: cadastro de aluna que já existe e ainda não tem login; null cria um cadastro novo.
create or replace function public.equipe_aprovar_pedido(p_pedido uuid, p_usuario uuid default null) returns uuid
language plpgsql volatile security definer set search_path = '' as $$
declare
  p public.pedidos_acesso;
  c public.usuarios;
begin
  select * into p from public.pedidos_acesso where id = p_pedido for update;
  if p.id is null or not app.e_equipe(p.academia_id) or p.recusado_em is not null then
    raise exception 'pedido não encontrado' using errcode = 'no_data_found';
  end if;
  if p_usuario is null then
    if exists (select 1 from public.usuarios u where u.academia_id = p.academia_id and u.email = p.email) then
      raise exception 'já existe um cadastro com o e-mail %', p.email using errcode = 'unique_violation';
    end if;
    insert into public.usuarios (academia_id, auth_user_id, perfil, nome, email, nascimento, sexo, altura_cm, peso_kg)
    values (p.academia_id, p.auth_user_id, 'aluna', p.nome, p.email, p.nascimento, p.sexo, p.altura_cm, p.peso_kg)
    returning * into c;
  else
    select * into c from public.usuarios where id = p_usuario for update;
    if c.id is null or c.academia_id <> p.academia_id or c.perfil <> 'aluna' or not c.ativo then
      raise exception 'aluna não encontrada' using errcode = 'no_data_found';
    end if;
    if c.auth_user_id is not null then
      raise exception '% já tem acesso ao app', c.nome using errcode = 'unique_violation';
    end if;
    if exists (select 1 from public.usuarios u where u.academia_id = p.academia_id and u.email = p.email and u.id <> c.id) then
      raise exception 'já existe outro cadastro com o e-mail %', p.email using errcode = 'unique_violation';
    end if;
    -- O que a equipe cadastrou vale; o pedido só preenche o que falta. O e-mail passa a ser o do login.
    update public.usuarios
       set auth_user_id = p.auth_user_id, email = p.email,
           nascimento = coalesce(nascimento, p.nascimento), sexo = coalesce(sexo, p.sexo),
           altura_cm = coalesce(altura_cm, p.altura_cm), peso_kg = coalesce(peso_kg, p.peso_kg)
     where id = c.id;
  end if;
  return c.id;
end $$;

-- Recusar apaga os dados pessoais e guarda só o e-mail e o nome, para não virar pedido de novo.
create or replace function public.equipe_recusar_pedido(p_pedido uuid) returns void
language plpgsql volatile security definer set search_path = '' as $$
begin
  update public.pedidos_acesso
     set recusado_em = now(), recusado_por = app.usuario_atual_id(), nascimento = null, sexo = null, altura_cm = null, peso_kg = null
   where id = p_pedido and app.e_equipe(academia_id) and recusado_em is null;
  if not found then
    raise exception 'pedido não encontrado' using errcode = 'no_data_found';
  end if;
end $$;

-- ------------------------------------------------ resumo da semana no início
create or replace function public.aluna_inicio() returns jsonb
language plpgsql stable security invoker set search_path = '' as $$
declare
  v_sala uuid;
  v record;
  v_tem boolean;
begin
  select s.id into v_sala from public.salas s order by s.criado_em limit 1;
  select x.* into v from public.aula_da_vez(v_sala) x;
  v_tem := found;
  return jsonb_build_object(
    'em', now(),
    'sala', v_sala,
    'termo', public.meu_termo() - 'texto' - 'resumo',
    'estado', case when v_tem then v.estado end,
    'abre_em', case when v_tem then v.abre_em end,
    'aula', case when v_tem then public.aluna_inicio_aula(v.aula_id) end,
    'proxima', case when v_tem then public.aluna_inicio_aula(v.proxima_id) end,
    'pulseiras', case when v_tem and v.estado <> 'fechada'
      then (select coalesce(jsonb_agg(to_jsonb(p) order by p.numero), '[]') from public.pulseiras_da_aula(v.aula_id) p)
      else '[]'::jsonb end,
    'ultima', (select to_jsonb(u) from public.aluna_aulas(null, 1) u),
    'semana', public.aluna_semana());
end $$;

-- Aulas finalizadas e pontos dela desde segunda-feira (mesma semana do ranking, D42).
create or replace function public.aluna_semana() returns jsonb
language sql stable security definer set search_path = '' as $$
  select jsonb_build_object('aulas', count(*), 'pontos', coalesce(sum(x.pontos), 0))
    from public.participacoes x
    join public.aulas a on a.id = x.aula_id
    join public.academias ac on ac.id = a.academia_id
   where x.usuario_id = app.usuario_atual_id() and a.status = 'finalizada'
     and a.data >= date_trunc('week', now() at time zone ac.fuso)::date
$$;

revoke execute on function public.aluna_salvar_perfil, public.aluna_trocar_foto, public.entrar_com_google, public.pedir_acesso,
  public.equipe_aprovar_pedido, public.equipe_recusar_pedido, public.aluna_semana from public, anon;
grant execute on function public.aluna_salvar_perfil, public.aluna_trocar_foto, public.entrar_com_google, public.pedir_acesso,
  public.equipe_aprovar_pedido, public.equipe_recusar_pedido, public.aluna_semana to authenticated;
revoke execute on function app.email_google, app.nascimento_valido, app.pedido_resolvido from public, anon, authenticated;
revoke execute on function app.foto_e_minha from public, anon;
grant execute on function app.foto_e_minha to authenticated; -- usada nas regras do bucket
