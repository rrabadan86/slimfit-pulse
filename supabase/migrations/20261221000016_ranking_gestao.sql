-- D42: ranking da academia no início da gestão. Só a equipe; soma as aulas finalizadas.
create or replace function public.gestao_ranking(p_metrica text, p_periodo text, p_limite integer default 10)
returns table (posicao integer, usuario_id uuid, nome text, foto_url text, valor numeric)
language plpgsql stable set search_path = '' as $$
declare
  v_academia uuid := app.academia_atual();
  v_hoje date;
  v_desde date;
begin
  if p_metrica not in ('pontos', 'calorias', 'aulas') then
    raise exception 'métrica inválida: %', p_metrica using errcode = '22023';
  end if;
  if p_periodo not in ('semana', 'mes', 'sempre') then
    raise exception 'período inválido: %', p_periodo using errcode = '22023';
  end if;
  if v_academia is null or not app.e_equipe(v_academia) then
    return;
  end if;
  select (now() at time zone ac.fuso)::date into v_hoje from public.academias ac where ac.id = v_academia;
  -- Semana começa na segunda-feira; mês no dia 1.
  v_desde := case p_periodo
               when 'semana' then date_trunc('week', v_hoje)::date
               when 'mes' then date_trunc('month', v_hoje)::date
             end;
  return query
  with soma as (
    select pa.usuario_id as uid,
           case p_metrica
             when 'pontos' then sum(pa.pontos)
             when 'calorias' then sum(pa.calorias)
             else count(*)::numeric
           end as total
      from public.participacoes pa
      join public.aulas a on a.id = pa.aula_id
     where pa.academia_id = v_academia
       and a.status = 'finalizada'
       and (v_desde is null or a.data >= v_desde)
     group by pa.usuario_id
  )
  select (rank() over (order by s.total desc))::integer, u.id, u.nome, u.foto_url, round(s.total, 1)
    from soma s
    join public.usuarios u on u.id = s.uid
   where s.total > 0 and u.perfil = 'aluna'
   order by 1, u.nome
   limit greatest(1, least(coalesce(p_limite, 10), 50));
end
$$;
revoke execute on function public.gestao_ranking from public, anon;
grant execute on function public.gestao_ranking to authenticated;
