-- D38: verso do card da TV. tv_aula passa a mandar o modelo da pulseira, as aulas da aluna no
-- mês e o recorde de pontos dela. Peso e altura não vão para a TV (decisão do Rodrigo).
create or replace function public.tv_aula(p_aula uuid)
returns jsonb language plpgsql stable set search_path = '' as $$
declare
  a public.aulas;
  r jsonb;
begin
  select * into a from public.aulas where id = p_aula;
  if a.id is null or not app.e_equipe(a.academia_id) then
    raise exception 'aula não encontrada' using errcode = 'no_data_found';
  end if;
  select jsonb_build_object(
    'id', a.id,
    'sala_id', a.sala_id,
    'status', a.status,
    'inicio_previsto', a.inicio_previsto,
    'duracao_min', a.duracao_min,
    'iniciada_em', a.iniciada_em,
    'finalizada_em', a.finalizada_em,
    'vagas', g.vagas,
    'tipo', jsonb_build_object('nome', t.nome, 'zona_alvo', t.zona_alvo, 'pontos_por_zona', t.pontos_por_zona),
    'participantes', coalesce((
      select jsonb_agg(jsonb_build_object(
        'participacao_id', x.id,
        'usuario_id', u.id,
        'nome', u.nome,
        'foto_url', u.foto_url,
        'nascimento', u.nascimento,
        'sexo', u.sexo,
        'peso_kg', u.peso_kg,
        'fc_max', u.fc_max,
        'pulseira_id', p.id,
        'pulseira_numero', p.numero,
        'ble_id', p.ble_id,
        'pulseira_modelo', p.modelo,
        -- Verso do card (D38): aulas da aluna no mês (fuso da academia) e o recorde de pontos.
        'aulas_mes', (select count(*) from public.participacoes y join public.aulas b on b.id = y.aula_id
                       where y.usuario_id = u.id and b.status = 'finalizada'
                         and date_trunc('month', b.inicio_previsto at time zone ac.fuso)
                           = date_trunc('month', now() at time zone ac.fuso)),
        'recorde_pontos', (select max(y.pontos) from public.participacoes y
                            where y.usuario_id = u.id and y.aula_id <> a.id and y.aula_status = 'finalizada'),
        'ant_id', p.ant_id,
        'pontos', x.pontos,
        'calorias', x.calorias,
        'min_zona', x.min_zona,
        'min_alvo', x.min_alvo,
        'min_ativos', x.min_ativos
      ) order by p.numero)
      from public.participacoes x
      join public.usuarios u on u.id = x.usuario_id
      join public.pulseiras p on p.id = x.pulseira_id
      join public.academias ac on ac.id = a.academia_id
      where x.aula_id = a.id), '[]'::jsonb)
  ) into r
  from public.grades g, public.tipos_aula t
  where g.id = a.grade_id and t.id = a.tipo_aula_id;
  return r;
end $$;
