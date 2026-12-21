-- Fase 4: app da aluna (D34).
-- Aulas da própria aluna com os totais, para o resumo e o histórico.
-- `turma` conta as alunas da aula; não revela quem são nem os números delas.
-- p_aula: só aquela aula (resumo). Sem p_aula: as últimas p_limite (histórico).
create or replace function public.aluna_aulas(p_aula uuid default null, p_limite integer default 100)
returns table (
  aula_id uuid, inicio timestamptz, duracao_min smallint, status public.status_aula,
  tipo text, zona_alvo smallint, pulseira smallint,
  pontos numeric, calorias numeric, min_zona jsonb, min_alvo numeric, min_ativos numeric,
  posicao smallint, turma integer
)
language sql stable security definer set search_path = '' as $$
  select a.id, coalesce(a.iniciada_em, a.inicio_previsto), a.duracao_min, a.status,
         t.nome, t.zona_alvo, p.numero,
         x.pontos, x.calorias, x.min_zona, x.min_alvo, x.min_ativos,
         x.posicao, (select count(*)::integer from public.participacoes y where y.aula_id = a.id)
    from public.participacoes x
    join public.aulas a on a.id = x.aula_id
    join public.tipos_aula t on t.id = a.tipo_aula_id
    join public.pulseiras p on p.id = x.pulseira_id
   where x.usuario_id = app.usuario_atual_id()
     and (p_aula is null or a.id = p_aula)
   order by a.inicio_previsto desc
   limit greatest(1, least(coalesce(p_limite, 100), 500))
$$;

revoke execute on function public.aluna_aulas from public, anon;
grant execute on function public.aluna_aulas to authenticated;
