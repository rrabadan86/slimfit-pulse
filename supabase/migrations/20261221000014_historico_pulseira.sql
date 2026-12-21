-- D40: histórico de uso da pulseira, para não perder relógio com aluna que vai embora.

-- Lista de pulseiras: além da última aluna, o horário do último batimento dela.
create or replace view public.pulseiras_resumo with (security_invoker = true) as
select p.*, ult.usuario_nome as ultima_aluna, ult.data as ultima_aula, (ult.data is not null) as tem_historico,
       ult.ultimo_batimento
from public.pulseiras p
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

-- Quem usou a pulseira, da vez mais recente para a mais antiga. Roda com a RLS de quem chama:
-- a equipe vê tudo da academia; aluna só veria as próprias participações.
create or replace function public.pulseira_historico(p_pulseira uuid, p_limite integer default 20)
returns table (
  participacao_id uuid, usuario_id uuid, nome text, foto_url text,
  aula_id uuid, inicio timestamptz, status public.status_aula, finalizada_em timestamptz,
  tipo text, avulsa boolean, sala text,
  vinculada_em timestamptz, ultimo_batimento timestamptz, batimentos integer
)
language sql stable set search_path = '' as $$
  select pa.id, u.id, u.nome, u.foto_url,
         a.id, coalesce(a.iniciada_em, a.inicio_previsto), a.status, a.finalizada_em,
         t.nome, a.grade_id is null, s.nome,
         pa.vinculada_em, l.ultimo, coalesce(l.n, 0)
    from public.participacoes pa
    join public.usuarios u on u.id = pa.usuario_id
    join public.aulas a on a.id = pa.aula_id
    join public.tipos_aula t on t.id = a.tipo_aula_id
    join public.salas s on s.id = a.sala_id
    left join lateral (
      select max(x.ts) as ultimo, count(*)::integer as n from public.leituras_fc x where x.participacao_id = pa.id
    ) l on true
   where pa.pulseira_id = p_pulseira
     and app.e_equipe(pa.academia_id)
   order by pa.vinculada_em desc
   limit greatest(1, least(coalesce(p_limite, 20), 200))
$$;
revoke execute on function public.pulseira_historico from public, anon;
grant execute on function public.pulseira_historico to authenticated;
