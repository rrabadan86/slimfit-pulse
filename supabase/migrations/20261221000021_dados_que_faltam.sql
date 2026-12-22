-- D54: a tela inicial diz o que falta no cadastro dela, para o app pedir depois do login.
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
    'semana', public.aluna_semana(),
    'faltam', (select to_jsonb(array_remove(array[
        case when u.peso_kg is null then 'peso' end,
        case when u.altura_cm is null then 'altura' end,
        case when u.nascimento is null then 'nascimento' end,
        case when u.sexo is null then 'sexo' end], null))
      from public.usuarios u where u.auth_user_id = auth.uid()));
end $$;
