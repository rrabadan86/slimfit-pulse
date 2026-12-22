-- D47: resumo da aluna no perfil da gestão. Mesmas regras do ranking (D42): só aulas finalizadas,
-- semana desde segunda, empate divide a posição. A posição é por pontos; nula para quem não pontuou.
create or replace function public.gestao_resumo_aluna(p_usuario uuid, p_periodo text)
returns table (aulas integer, calorias numeric, pontos numeric, min_alvo numeric, posicao integer, participantes integer)
language plpgsql stable set search_path = '' as $$
declare
  v_academia uuid := app.academia_atual();
  v_hoje date;
  v_desde date;
begin
  if p_periodo not in ('semana', 'mes', 'sempre') then
    raise exception 'período inválido: %', p_periodo using errcode = '22023';
  end if;
  if v_academia is null or not app.e_equipe(v_academia) then
    return;
  end if;
  select (now() at time zone ac.fuso)::date into v_hoje from public.academias ac where ac.id = v_academia;
  v_desde := case p_periodo
               when 'semana' then date_trunc('week', v_hoje)::date
               when 'mes' then date_trunc('month', v_hoje)::date
             end;
  return query
  with soma as (
    select pa.usuario_id as uid, count(*)::integer as n, sum(pa.calorias) as kcal, sum(pa.pontos) as pts, sum(pa.min_alvo) as alvo
      from public.participacoes pa
      join public.aulas a on a.id = pa.aula_id
      join public.usuarios u on u.id = pa.usuario_id and u.perfil = 'aluna'
     where pa.academia_id = v_academia
       and a.status = 'finalizada'
       and (v_desde is null or a.data >= v_desde)
     group by pa.usuario_id
  ), pos as (
    select s.uid, (rank() over (order by s.pts desc))::integer as lugar, (count(*) over ())::integer as total
      from soma s where s.pts > 0
  )
  select coalesce(s.n, 0), coalesce(s.kcal, 0), coalesce(s.pts, 0), coalesce(s.alvo, 0), p.lugar,
         coalesce((select max(x.total) from pos x), 0)
    from public.usuarios u
    left join soma s on s.uid = u.id
    left join pos p on p.uid = u.id
   where u.id = p_usuario and u.academia_id = v_academia and u.perfil = 'aluna';
end
$$;
revoke execute on function public.gestao_resumo_aluna from public, anon;
grant execute on function public.gestao_resumo_aluna to authenticated;
