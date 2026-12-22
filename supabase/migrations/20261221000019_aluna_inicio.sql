-- D49: tudo o que a tela inicial da aluna precisa, numa viagem só entre o site e o banco.
-- Junta sala, situação do termo, aula da vez, próxima, pulseiras e última aula. Roda com a RLS de quem
-- chama (security invoker); as regras continuam nas funções já existentes. O texto do termo não vai junto:
-- a tela só usa a situação e o app chama isto a cada 5 s.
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
    'ultima', (select to_jsonb(u) from public.aluna_aulas(null, 1) u));
end $$;

-- Auxiliar de aluna_inicio: os dados de uma aula para o cartão. Também com a RLS de quem chama.
create or replace function public.aluna_inicio_aula(p_aula uuid) returns jsonb
language sql stable security invoker set search_path = '' as $$
  select jsonb_build_object('id', a.id, 'inicio_previsto', a.inicio_previsto, 'duracao_min', a.duracao_min,
                            'tipo', t.nome, 'zona_alvo', t.zona_alvo, 'avulsa', a.grade_id is null)
    from public.aulas a join public.tipos_aula t on t.id = a.tipo_aula_id
   where a.id = p_aula
$$;

revoke execute on function public.aluna_inicio, public.aluna_inicio_aula from public, anon;
grant execute on function public.aluna_inicio, public.aluna_inicio_aula to authenticated;
