-- D57: no resumo da aula, a aluna vê o gráfico dos próprios batimentos e o ranking da turma; na tela inicial, as últimas aulas.

-- Só para quem participou da aula, e só depois de terminada. Das colegas saem nome curto, foto, pontos e calorias, nunca
-- batimentos, zonas ou dados do cadastro. Quem retirou a autorização ou pediu a exclusão vai sem nome, foto nem números.
create or replace function public.aluna_aula_detalhe(p_aula uuid) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare
  eu uuid := app.usuario_atual_id();
  v record;
begin
  select x.id, a.iniciada_em, a.finalizada_em, u.fc_max into v
    from public.participacoes x
    join public.aulas a on a.id = x.aula_id
    join public.usuarios u on u.id = x.usuario_id
   where x.aula_id = p_aula and x.usuario_id = eu and a.status = 'finalizada';
  if not found then
    return null;
  end if;
  return jsonb_build_object(
    'segundos', extract(epoch from v.finalizada_em - v.iniciada_em)::integer,
    'fc_max', v.fc_max,
    'media', (select round(avg(l.bpm)) from public.leituras_fc l
               where l.participacao_id = v.id and l.ts between v.iniciada_em and v.finalizada_em),
    -- [segundos desde o início, bpm]: o maior de cada 10 s, para o pico aparecer na linha.
    'curva', (select coalesce(jsonb_agg(jsonb_build_array(c.s, c.bpm) order by c.s), '[]') from (
                select (floor(extract(epoch from l.ts - v.iniciada_em) / 10) * 10)::integer as s, max(l.bpm) as bpm
                  from public.leituras_fc l
                 where l.participacao_id = v.id and l.ts between v.iniciada_em and v.finalizada_em
                 group by 1) c),
    'ranking', (select jsonb_agg(jsonb_build_object(
                         'eu', r.eu,
                         'nome', case when r.visivel then app.nome_curto(r.nome) end,
                         'foto', case when r.visivel then r.foto_url end,
                         'pontos', case when r.visivel then r.pontos end,
                         'calorias', case when r.visivel then r.calorias end,
                         'pos_pontos', r.pos_pontos, 'pos_calorias', r.pos_calorias)
                       order by r.pos_pontos, r.pos_calorias, r.eu desc, r.nome)
                  from (select x.usuario_id = eu as eu, u.nome, u.foto_url, x.pontos, x.calorias,
                               x.usuario_id = eu or (app.termo_situacao(u.id) <> 'revogado' and app.exclusao_pendente(u.id) is null) as visivel,
                               rank() over (order by x.pontos desc) as pos_pontos,
                               rank() over (order by x.calorias desc) as pos_calorias
                          from public.participacoes x
                          join public.usuarios u on u.id = x.usuario_id
                         where x.aula_id = p_aula) r));
end $$;

-- "Ana Paula Souza" vira "Ana S."
create or replace function app.nome_curto(p_nome text) returns text
language sql immutable set search_path = '' as $$
  select case when cardinality(n) > 1 then n[1] || ' ' || upper(left(n[cardinality(n)], 1)) || '.' else n[1] end
    from (select regexp_split_to_array(btrim(p_nome), '\s+') as n) x
$$;

revoke execute on function public.aluna_aula_detalhe from public, anon;
grant execute on function public.aluna_aula_detalhe to authenticated;

-- Tela inicial: igual à anterior, mais `ultimas` (três últimas aulas terminadas).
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
    'ultimas', (select coalesce(jsonb_agg(to_jsonb(u) order by u.inicio desc), '[]') from (
        select x.* from public.aluna_aulas(null, 10) x where x.status = 'finalizada' order by x.inicio desc limit 3) u),
    'semana', public.aluna_semana(),
    'faltam', (select to_jsonb(array_remove(array[
        case when u.peso_kg is null then 'peso' end,
        case when u.altura_cm is null then 'altura' end,
        case when u.nascimento is null then 'nascimento' end,
        case when u.sexo is null then 'sexo' end], null))
      from public.usuarios u where u.auth_user_id = auth.uid()));
end $$;
