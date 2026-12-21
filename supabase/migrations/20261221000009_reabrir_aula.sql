-- D30: retomar ou recomeçar uma aula finalizada, enquanto ainda está no horário previsto
-- (pedido do Rodrigo). Retomar mantém os totais; recomeçar zera os totais e apaga os
-- batimentos dessa aula. A TV também passa a receber os totais de cada aluna em tv_aula,
-- para continuar a contagem de onde parou.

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
      where x.aula_id = a.id), '[]'::jsonb)
  ) into r
  from public.grades g, public.tipos_aula t
  where g.id = a.grade_id and t.id = a.tipo_aula_id;
  return r;
end $$;

-- p_zerar = false: retomar (continua com pontos, calorias e minutos; o cronômetro segue do
-- início original). p_zerar = true: recomeçar do zero (cronômetro, totais e batimentos).
-- Security definer só para apagar os batimentos (a equipe não apaga leituras pela RLS);
-- quem chama precisa ser da equipe da academia da aula.
create or replace function public.tv_reabrir_aula(p_aula uuid, p_zerar boolean default false)
returns public.aulas language plpgsql volatile security definer set search_path = '' as $$
declare
  r public.aulas;
  num smallint;
begin
  select * into r from public.aulas where id = p_aula for update;
  if r.id is null or not app.e_equipe(r.academia_id) then
    raise exception 'aula não encontrada' using errcode = 'no_data_found';
  end if;
  if r.status = 'agendada' then
    raise exception 'aula ainda não foi iniciada' using errcode = 'check_violation';
  end if;
  if r.status = 'em_andamento' then
    return r; -- já reaberta (toque repetido)
  end if;
  if now() > r.inicio_previsto + make_interval(mins => r.duracao_min) then
    raise exception 'o horário desta aula já acabou; não dá para reabrir' using errcode = 'check_violation';
  end if;
  if exists (select 1 from public.aulas where sala_id = r.sala_id and status = 'em_andamento') then
    raise exception 'outra aula está em andamento nesta sala; finalize-a antes' using errcode = 'check_violation';
  end if;
  select p.numero into num
    from public.participacoes x join public.pulseiras p on p.id = x.pulseira_id
   where x.aula_id = r.id
     and exists (select 1 from public.participacoes y where y.pulseira_id = x.pulseira_id and y.aula_status = 'em_andamento')
   limit 1;
  if num is not null then
    raise exception 'a pulseira % está em outra aula em andamento', num using errcode = 'check_violation';
  end if;

  if p_zerar then
    delete from public.leituras_fc where participacao_id in (select id from public.participacoes where aula_id = r.id);
    update public.participacoes
       set pontos = 0, calorias = 0, min_zona = '{"1":0,"2":0,"3":0,"4":0,"5":0}'::jsonb,
           min_alvo = 0, min_ativos = 0, posicao = null
     where aula_id = r.id;
    update public.aulas set status = 'em_andamento', iniciada_em = now(), finalizada_em = null
     where id = r.id returning * into r;
  else
    update public.participacoes set posicao = null where aula_id = r.id;
    update public.aulas set status = 'em_andamento', finalizada_em = null
     where id = r.id returning * into r;
  end if;
  return r;
end $$;

revoke execute on function public.tv_reabrir_aula from public, anon;
grant execute on function public.tv_reabrir_aula to authenticated;
