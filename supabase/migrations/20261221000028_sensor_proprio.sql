-- Sensor próprio da aluna (D66): é uma pulseira com dona, com número fixo a partir de 100.
-- Só ela usa, e as outras alunas não veem.
alter table public.pulseiras add column dona_id uuid references public.usuarios (id) on delete cascade;
comment on column public.pulseiras.dona_id is 'Sensor próprio: a dona (D66); sai junto quando os dados dela são apagados. Nula = pulseira do studio.';
create unique index pulseiras_uma_por_dona on public.pulseiras (dona_id) where arquivada_em is null;

drop policy pulseiras_aluna_ler on public.pulseiras;
create policy pulseiras_aluna_ler on public.pulseiras for select to authenticated
  using (app.tem_perfil(academia_id, 'aluna') and status = 'ativa' and arquivada_em is null
         and (dona_id is null or dona_id = app.usuario_atual_id()));

-- ------------------------------------------------------------ uso na aula
-- Um lugar só para app, gestão e TV.
create or replace function app.participacao_sensor_da_dona() returns trigger
language plpgsql security definer set search_path = '' as $$
declare p public.pulseiras;
begin
  if tg_op = 'UPDATE' and new.pulseira_id is not distinct from old.pulseira_id then
    return new;
  end if;
  select * into p from public.pulseiras where id = new.pulseira_id;
  if p.dona_id is null then
    return new;
  end if;
  if p.dona_id <> new.usuario_id then
    raise exception 'o sensor % é de outra aluna', p.numero using errcode = 'check_violation';
  end if;
  if p.ble_id is null and p.ant_id is null then
    raise exception 'o número % está sem sensor: escolha o sensor de novo em Meu sensor', p.numero using errcode = 'check_violation';
  end if;
  return new;
end $$;
create trigger participacoes_sensor_da_dona before insert or update of pulseira_id on public.participacoes
  for each row execute function app.participacao_sensor_da_dona();

-- Grade do app: o sensor dela entra (com `propria`), os das outras não.
drop function public.pulseiras_da_aula(uuid);
create function public.pulseiras_da_aula(p_aula uuid)
returns table (pulseira_id uuid, numero smallint, estado text, propria boolean)
language plpgsql stable security definer set search_path = '' as $$
declare
  eu public.usuarios := app.usuario_atual();
  a public.aulas;
begin
  select * into a from public.aulas where id = p_aula;
  if a.id is null or eu.id is null or a.academia_id <> eu.academia_id then
    raise exception 'aula não encontrada' using errcode = 'no_data_found';
  end if;
  return query
    select p.id, p.numero,
      case
        when exists (select 1 from public.participacoes x where x.aula_id = p_aula and x.pulseira_id = p.id and x.usuario_id = eu.id) then 'minha'
        when exists (select 1 from public.participacoes x where x.pulseira_id = p.id
                       and (x.aula_id = p_aula or x.aula_status = 'em_andamento')) then 'em_uso'
        else 'livre'
      end,
      p.dona_id is not null
    from public.pulseiras p
    where p.academia_id = a.academia_id and p.status = 'ativa' and p.arquivada_em is null
      and (p.dona_id is null or (p.dona_id = eu.id and (p.ble_id is not null or p.ant_id is not null)))
    order by p.numero;
end $$;
revoke execute on function public.pulseiras_da_aula(uuid) from public, anon;
grant execute on function public.pulseiras_da_aula(uuid) to authenticated;

-- Gestão: de quem é o sensor.
drop view public.pulseiras_resumo;
create view public.pulseiras_resumo with (security_invoker = true) as
select p.*, dona.nome as dona_nome,
       ult.usuario_nome as ultima_aluna, ult.data as ultima_aula, (ult.data is not null) as tem_historico, ult.ultimo_batimento
from public.pulseiras p
left join public.usuarios dona on dona.id = p.dona_id
left join lateral (
  select u.nome as usuario_nome, a.data,
         (select max(l.ts) from public.leituras_fc l where l.participacao_id = pa.id) as ultimo_batimento
  from public.participacoes pa
  join public.usuarios u on u.id = pa.usuario_id
  join public.aulas a on a.id = pa.aula_id
  where pa.pulseira_id = p.id
  order by pa.vinculada_em desc
  limit 1
) ult on true;
revoke all on public.pulseiras_resumo from anon;
grant select on public.pulseiras_resumo to authenticated;

-- -------------------------------------------- sensores sem dono perto da TV
-- O celular não enxerga o ID que a TV usa: quem ouve é a TV, e a aluna escolhe nesta lista.
create table public.sensores_vistos (
  id uuid primary key default gen_random_uuid(),
  academia_id uuid not null references public.academias (id) on delete cascade,
  receptor_id uuid not null references public.receptores (id) on delete cascade,
  ble_id text not null check (ble_id ~ '^[0-9A-F]{2}(:[0-9A-F]{2}){5}$'),
  nome text not null,
  rssi smallint,
  visto_em timestamptz not null default now(),
  unique (receptor_id, ble_id)
);
comment on table public.sensores_vistos is 'Sensores sem cadastro que a TV ouve agora (D66). Só as funções abaixo leem e gravam; some em minutos.';
create index sensores_vistos_academia on public.sensores_vistos (academia_id, ble_id);
alter table public.sensores_vistos enable row level security;
revoke all on public.sensores_vistos from anon, authenticated;

-- A TV manda a lista inteira a cada sinal; quem não veio nela há 3 min sai.
create or replace function app.anotar_sensores(p_receptor uuid, p_lista jsonb) returns void
language plpgsql volatile security definer set search_path = '' as $$
declare acad uuid;
begin
  select academia_id into acad from public.receptores where id = p_receptor;
  if acad is null or not app.e_equipe(acad) then
    return;
  end if;
  delete from public.sensores_vistos where academia_id = acad and visto_em < now() - interval '3 minutes';
  insert into public.sensores_vistos (academia_id, receptor_id, ble_id, nome, rssi)
  select distinct on (upper(e ->> 'ble_id')) acad, p_receptor, upper(e ->> 'ble_id'), left(btrim(e ->> 'nome'), 40), (e ->> 'rssi')::smallint
    from jsonb_array_elements(coalesce(p_lista, '[]'::jsonb)) e
   where nullif(btrim(e ->> 'nome'), '') is not null
     and upper(e ->> 'ble_id') ~ '^[0-9A-F]{2}(:[0-9A-F]{2}){5}$'
     and not exists (select 1 from public.pulseiras p
                      where p.academia_id = acad and p.arquivada_em is null and p.ble_id = upper(e ->> 'ble_id'))
   limit 30
  on conflict (receptor_id, ble_id) do update set nome = excluded.nome, rssi = excluded.rssi, visto_em = now();
end $$;
revoke execute on function app.anotar_sensores(uuid, jsonb) from public, anon;
grant execute on function app.anotar_sensores(uuid, jsonb) to authenticated;

-- Igual à anterior, mais a lista dos sem cadastro: itens com `nome` (e `rssi`).
create or replace function public.tv_sinal(p_receptor uuid, p_versao text, p_pulseiras jsonb default '[]'::jsonb)
returns integer language plpgsql volatile set search_path = '' as $$
declare
  acad uuid;
  n integer;
begin
  select academia_id into acad from public.receptores where id = p_receptor;
  if acad is null or not app.e_equipe(acad) then
    raise exception 'receptor não encontrado' using errcode = 'no_data_found';
  end if;
  update public.receptores set online = true, versao_app = left(p_versao, 40), ultima_sync = now()
   where id = p_receptor;
  update public.pulseiras p
     set ultimo_sinal = now(),
         bateria = coalesce((e ->> 'bateria')::smallint, p.bateria)
    from jsonb_array_elements(coalesce(p_pulseiras, '[]'::jsonb)) e
   where p.academia_id = acad and p.arquivada_em is null and p.ble_id = upper(e ->> 'ble_id')
     and ((e ->> 'bateria') is null or (e ->> 'bateria')::int between 0 and 100);
  get diagnostics n = row_count;
  perform app.anotar_sensores(p_receptor, p_pulseiras);
  return n;
end $$;

-- ------------------------------------------------------------ vincular o sensor à dona
-- Mantém o número dela se já tiver; senão, o menor livre a partir de 100. Quem chama confere a permissão.
create or replace function app.dar_sensor(p_usuario uuid, p_ble text, p_modelo text) returns smallint
language plpgsql volatile security definer set search_path = '' as $$
declare
  u public.usuarios;
  p public.pulseiras;
  outra public.pulseiras;
  v_numero smallint;
  v_modelo text := coalesce(nullif(left(btrim(p_modelo), 40), ''), 'Sensor próprio');
begin
  select * into u from public.usuarios where id = p_usuario;
  -- Uma por vez na academia: dois números iguais ou o mesmo sensor para duas alunas.
  perform pg_advisory_xact_lock(hashtextextended('dar_sensor:' || u.academia_id, 0));

  select * into p from public.pulseiras where dona_id = u.id and arquivada_em is null;
  select * into outra from public.pulseiras
   where academia_id = u.academia_id and arquivada_em is null and ble_id = upper(p_ble) and id is distinct from p.id;
  if outra.id is not null then
    raise exception 'este sensor já é o número %', outra.numero using errcode = 'check_violation';
  end if;
  if p.id is not null and p.ble_id is distinct from upper(p_ble)
     and exists (select 1 from public.participacoes where pulseira_id = p.id and aula_status = 'em_andamento') then
    raise exception 'o sensor % está numa aula em andamento: espere terminar', p.numero using errcode = 'check_violation';
  end if;

  if p.id is not null then
    update public.pulseiras set ble_id = upper(p_ble), modelo = v_modelo, status = 'ativa', bateria = null, ultimo_sinal = now() where id = p.id;
    v_numero := p.numero;
  else
    select n into v_numero from generate_series(100, 999) n
     where not exists (select 1 from public.pulseiras x where x.academia_id = u.academia_id and x.numero = n)
     order by n limit 1;
    if v_numero is null then
      raise exception 'não há número livre de 100 a 999' using errcode = 'check_violation';
    end if;
    insert into public.pulseiras (academia_id, numero, modelo, ble_id, dona_id, ultimo_sinal)
    values (u.academia_id, v_numero, v_modelo, upper(p_ble), u.id, now());
  end if;
  delete from public.sensores_vistos where academia_id = u.academia_id and ble_id = upper(p_ble);
  return v_numero;
end $$;
revoke execute on function app.dar_sensor(uuid, text, text) from public, anon, authenticated;

-- Tela "Meu sensor": o dela, os que a TV ouve agora e se há TV ligada para ouvir.
create or replace function public.aluna_sensor() returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare eu public.usuarios := app.usuario_atual();
begin
  if eu.id is null or not eu.treina then
    raise exception 'sem cadastro' using errcode = 'insufficient_privilege';
  end if;
  return jsonb_build_object(
    'meu', (select jsonb_build_object('numero', p.numero, 'nome', p.modelo, 'visto_em', p.ultimo_sinal, 'bateria', p.bateria,
                                      'em_aula', exists (select 1 from public.participacoes x where x.pulseira_id = p.id and x.aula_status = 'em_andamento'))
              from public.pulseiras p where p.dona_id = eu.id and p.arquivada_em is null and p.ble_id is not null),
    'tv_ligada', exists (select 1 from public.receptores r
                          where r.academia_id = eu.academia_id and r.modo = 'principal' and r.ultima_sync > now() - interval '2 minutes'),
    'perto', (select coalesce(jsonb_agg(to_jsonb(s) order by s.rssi desc nulls last, s.nome), '[]') from (
        -- O fim do ID só diferencia dois sensores com o mesmo nome.
        select distinct on (v.ble_id) v.id, v.nome, right(replace(v.ble_id, ':', ''), 4) as fim, v.rssi
          from public.sensores_vistos v
         where v.academia_id = eu.academia_id and v.visto_em > now() - interval '75 seconds'
           and not exists (select 1 from public.pulseiras p
                            where p.academia_id = v.academia_id and p.arquivada_em is null and p.ble_id = v.ble_id)
         order by v.ble_id, v.visto_em desc) s));
end $$;

create or replace function public.aluna_escolher_sensor(p_sensor uuid) returns smallint
language plpgsql volatile security definer set search_path = '' as $$
declare
  eu public.usuarios := app.usuario_atual();
  v public.sensores_vistos;
begin
  if eu.id is null or not eu.treina then
    raise exception 'sem cadastro' using errcode = 'insufficient_privilege';
  end if;
  select * into v from public.sensores_vistos
   where id = p_sensor and academia_id = eu.academia_id and visto_em > now() - interval '3 minutes';
  if v.id is null then
    raise exception 'a TV não está mais ouvindo este sensor' using errcode = 'no_data_found';
  end if;
  return app.dar_sensor(eu.id, v.ble_id, v.nome);
end $$;

-- Tira o sensor. Sem aula nenhuma com ele, o número também some; com histórico, o número continua dela.
create or replace function public.aluna_tirar_sensor() returns boolean
language plpgsql volatile security definer set search_path = '' as $$
declare
  eu uuid := app.usuario_atual_id();
  p public.pulseiras;
begin
  select * into p from public.pulseiras where dona_id = eu and arquivada_em is null for update;
  if p.id is null then
    return false;
  end if;
  if exists (select 1 from public.participacoes x join public.aulas a on a.id = x.aula_id
              where x.pulseira_id = p.id
                and (a.status = 'em_andamento' or (a.status = 'agendada' and a.inicio_previsto + make_interval(mins => a.duracao_min) > now()))) then
    raise exception 'o sensor está numa aula: troque a pulseira ou espere terminar' using errcode = 'check_violation';
  end if;
  if exists (select 1 from public.participacoes where pulseira_id = p.id) then
    update public.pulseiras set ble_id = null, ant_id = null where id = p.id;
  else
    delete from public.pulseiras where id = p.id;
  end if;
  return true;
end $$;

-- A professora faz pela TV, para quem não conseguir pelo celular.
create or replace function public.equipe_dar_sensor(p_usuario uuid, p_ble_id text, p_nome text default null) returns smallint
language plpgsql volatile security definer set search_path = '' as $$
begin
  if not exists (select 1 from public.usuarios u
                  where u.id = p_usuario and u.treina and u.ativo and app.e_equipe(u.academia_id)) then
    raise exception 'aluna não encontrada' using errcode = 'no_data_found';
  end if;
  return app.dar_sensor(p_usuario, p_ble_id, p_nome);
end $$;

revoke execute on function public.aluna_sensor(), public.aluna_escolher_sensor(uuid), public.aluna_tirar_sensor(),
  public.equipe_dar_sensor(uuid, text, text) from public, anon;
grant execute on function public.aluna_sensor(), public.aluna_escolher_sensor(uuid), public.aluna_tirar_sensor(),
  public.equipe_dar_sensor(uuid, text, text) to authenticated;
