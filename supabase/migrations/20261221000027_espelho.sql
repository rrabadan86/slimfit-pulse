-- TV espelho (D64): mostra a mesma aula da TV principal da sala, pela internet, sem Bluetooth e sem gravar nada.
alter table public.receptores add column modo text not null default 'principal' check (modo in ('principal', 'espelho'));
comment on column public.receptores.modo is 'principal: lê as pulseiras e grava a aula. espelho: só mostra o que a principal da sala publica (D64).';
-- Duas principais na mesma sala disputariam as pulseiras e a gravação.
create unique index receptores_uma_principal on public.receptores (sala_id) where modo = 'principal';

-- O retrato mais recente da aula de cada sala. Cada um substitui o anterior; a linha some quando a aula sai da tela da principal.
create table public.espelhos (
  sala_id uuid primary key references public.salas (id) on delete cascade,
  dados jsonb not null check (octet_length(dados::text) < 200000),
  atualizado_em timestamptz not null default now()
);
comment on table public.espelhos is 'Retrato da aula ao vivo para as TVs espelho (D64). Só as funções tv_espelho_* leem e gravam.';
alter table public.espelhos enable row level security;
revoke all on public.espelhos from anon, authenticated;

-- A principal manda o retrato (ou null: nenhuma aula na tela). Devolve se há espelho ligada na sala; sem nenhuma, não grava.
create function public.tv_espelho_publicar(p_receptor uuid, p_dados jsonb default null)
returns boolean language plpgsql volatile security definer set search_path = '' as $$
declare
  r public.receptores;
  ha boolean;
begin
  select * into r from public.receptores where id = p_receptor;
  if r.id is null or not app.e_equipe(r.academia_id) then
    raise exception 'receptor não encontrado' using errcode = 'no_data_found';
  end if;
  if r.modo <> 'principal' then
    raise exception 'só a TV principal publica a aula' using errcode = 'check_violation';
  end if;
  ha := exists (select 1 from public.receptores e
                 where e.sala_id = r.sala_id and e.modo = 'espelho' and e.ultima_sync > now() - interval '90 seconds');
  if p_dados is null or p_dados = 'null'::jsonb then
    delete from public.espelhos where sala_id = r.sala_id;
  elsif ha then
    insert into public.espelhos (sala_id, dados) values (r.sala_id, p_dados)
      on conflict (sala_id) do update set dados = excluded.dados, atualizado_em = now();
  end if;
  return ha;
end $$;

-- A espelho busca o retrato da sala dela. idade_ms é contada pelo relógio do servidor: o das TVs pode estar errado.
create function public.tv_espelho_ler(p_receptor uuid)
returns jsonb language plpgsql volatile security definer set search_path = '' as $$
declare
  r public.receptores;
  e public.espelhos;
begin
  select * into r from public.receptores where id = p_receptor;
  if r.id is null or not app.e_equipe(r.academia_id) then
    raise exception 'receptor não encontrado' using errcode = 'no_data_found';
  end if;
  select * into e from public.espelhos where sala_id = r.sala_id;
  if e.sala_id is null then
    return null;
  end if;
  -- A principal sumiu no meio da aula: o retrato não fica guardado.
  if e.atualizado_em < now() - interval '10 minutes' then
    delete from public.espelhos where sala_id = r.sala_id and atualizado_em = e.atualizado_em;
    return null;
  end if;
  return jsonb_build_object('idade_ms', floor(extract(epoch from clock_timestamp() - e.atualizado_em) * 1000), 'dados', e.dados);
end $$;

revoke execute on function public.tv_espelho_publicar, public.tv_espelho_ler from public, anon;
grant execute on function public.tv_espelho_publicar, public.tv_espelho_ler to authenticated;
