-- Excluir pulseiras (D25): sem histórico é apagada; com histórico é arquivada.
-- Arquivada some da lista, da TV e do app das alunas, mas o histórico das aulas fica.

alter table public.pulseiras add column arquivada_em timestamptz;
comment on column public.pulseiras.arquivada_em is
  'Preenchida quando a pulseira é excluída mas tem histórico de aulas. Nula = em uso.';

-- Número e IDs só precisam ser únicos entre as não arquivadas: dá para reusar a etiqueta.
alter table public.pulseiras drop constraint pulseiras_academia_id_numero_key;
alter table public.pulseiras drop constraint pulseiras_academia_id_ant_id_key;
alter table public.pulseiras drop constraint pulseiras_academia_id_ble_id_key;
create unique index pulseiras_numero_unico on public.pulseiras (academia_id, numero) where arquivada_em is null;
create unique index pulseiras_ant_id_unico on public.pulseiras (academia_id, ant_id) where arquivada_em is null;
create unique index pulseiras_ble_id_unico on public.pulseiras (academia_id, ble_id) where arquivada_em is null;

-- A aluna não vê pulseira arquivada.
drop policy pulseiras_aluna_ler on public.pulseiras;
create policy pulseiras_aluna_ler on public.pulseiras for select to authenticated
  using (app.tem_perfil(academia_id, 'aluna') and status = 'ativa' and arquivada_em is null);

-- Pulseira arquivada não pode ser vinculada (mesma regra da manutenção).
create or replace function app.participacao_validar() returns trigger
language plpgsql security definer set search_path = '' as $$
declare
  st public.status_pulseira;
  arq timestamptz;
  acad_pulseira uuid;
  acad_usuario uuid;
begin
  select status, arquivada_em, academia_id into st, arq, acad_pulseira from public.pulseiras where id = new.pulseira_id;
  if (tg_op = 'INSERT' or new.pulseira_id is distinct from old.pulseira_id) then
    if st = 'manutencao' then
      raise exception 'pulseira em manutenção não pode ser vinculada' using errcode = 'check_violation';
    end if;
    if arq is not null then
      raise exception 'pulseira arquivada não pode ser vinculada' using errcode = 'check_violation';
    end if;
  end if;
  select academia_id into acad_usuario from public.usuarios where id = new.usuario_id;
  if acad_pulseira <> new.academia_id or acad_usuario <> new.academia_id then
    raise exception 'pulseira e aluna precisam ser da mesma academia da aula' using errcode = 'check_violation';
  end if;
  return new;
end $$;

-- Grade de pulseiras do app: sem as arquivadas.
create or replace function public.pulseiras_da_aula(p_aula uuid)
returns table (pulseira_id uuid, numero smallint, estado text)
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
      end
    from public.pulseiras p
    where p.academia_id = a.academia_id and p.status = 'ativa' and p.arquivada_em is null
    order by p.numero;
end $$;

-- O resumo ganha arquivada_em (p.* é fixado na criação da visão) e tem_historico.
drop view public.pulseiras_resumo;
create view public.pulseiras_resumo with (security_invoker = true) as
select p.*, ult.usuario_nome as ultima_aluna, ult.data as ultima_aula, (ult.data is not null) as tem_historico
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

-- Exclui várias de uma vez: apaga as sem histórico, arquiva as com histórico.
-- Recusa tudo se alguma estiver numa aula em andamento. Só admin.
-- Sem security definer: roda com a RLS de quem chamou (admin pode apagar e alterar).
create or replace function public.excluir_pulseiras(p_ids uuid[])
returns table (apagadas integer, arquivadas integer)
language plpgsql volatile set search_path = '' as $$
declare
  acad uuid := app.academia_atual();
  em_uso smallint;
  n_arq integer;
  n_apag integer;
begin
  if acad is null or not app.e_admin(acad) then
    raise exception 'só o admin exclui pulseiras' using errcode = 'insufficient_privilege';
  end if;
  select p.numero into em_uso
    from public.pulseiras p join public.participacoes x on x.pulseira_id = p.id
   where p.id = any (p_ids) and p.academia_id = acad and x.aula_status = 'em_andamento'
   limit 1;
  if em_uso is not null then
    raise exception 'pulseira % está numa aula em andamento', em_uso using errcode = 'check_violation';
  end if;

  update public.pulseiras p set arquivada_em = now()
   where p.id = any (p_ids) and p.academia_id = acad and p.arquivada_em is null
     and exists (select 1 from public.participacoes x where x.pulseira_id = p.id);
  get diagnostics n_arq = row_count;

  delete from public.pulseiras p
   where p.id = any (p_ids) and p.academia_id = acad
     and not exists (select 1 from public.participacoes x where x.pulseira_id = p.id);
  get diagnostics n_apag = row_count;

  return query select n_apag, n_arq;
end $$;

-- Restaura uma arquivada. Falha (unique) se o número ou um ID já estiver em outra pulseira.
create or replace function public.restaurar_pulseira(p_id uuid)
returns boolean language plpgsql volatile set search_path = '' as $$
declare
  acad uuid := app.academia_atual();
begin
  if acad is null or not app.e_admin(acad) then
    raise exception 'só o admin restaura pulseiras' using errcode = 'insufficient_privilege';
  end if;
  update public.pulseiras set arquivada_em = null where id = p_id and academia_id = acad and arquivada_em is not null;
  return found;
end $$;

revoke execute on function public.excluir_pulseiras, public.restaurar_pulseira from public, anon;
grant execute on function public.excluir_pulseiras, public.restaurar_pulseira to authenticated;
