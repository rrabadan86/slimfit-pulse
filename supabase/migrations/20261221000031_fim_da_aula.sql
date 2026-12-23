-- O resultado da aula não se perde (D75): relógio adiantado, início recusado, aula esquecida aberta ou vínculo refeito
-- pelo celular não impedem mais a TV de gravar o fim.

create function app.termo_revogado(p_usuario uuid) returns boolean
language sql stable security definer set search_path = '' as $$
  select coalesce(app.termo_situacao(p_usuario) = 'revogado', false)
$$;
revoke execute on function app.termo_revogado from public, anon;
grant execute on function app.termo_revogado to authenticated;

CREATE OR REPLACE FUNCTION app.horario_da_tv(t timestamp with time zone)
 RETURNS timestamp with time zone
 LANGUAGE plpgsql
 STABLE
 set search_path = ''
AS $$
begin
  -- Relógio adiantado: vale a hora do banco, sem recusar a aula.
  if t is null then return now(); end if;
  if t < now() - interval '7 days' then
    raise exception 'horário inválido (confira o relógio da TV)' using errcode = 'check_violation';
  end if;
  return least(t, now());
end $$;

CREATE OR REPLACE FUNCTION public.tv_iniciar_aula(p_aula uuid, p_iniciada_em timestamp with time zone DEFAULT NULL::timestamp with time zone)
 RETURNS aulas
 LANGUAGE plpgsql
 set search_path = ''
AS $$
declare
  r public.aulas;
  inicio timestamptz;
begin
  select * into r from public.aulas where id = p_aula;
  if r.id is null or not app.e_equipe(r.academia_id) then
    raise exception 'aula não encontrada' using errcode = 'no_data_found';
  end if;
  if r.status <> 'agendada' then
    return r; -- já iniciada (ou finalizada): repetição da fila
  end if;
  inicio := app.horario_da_tv(p_iniciada_em);
  -- Aula esquecida aberta não impede a seguinte: fecha no fim previsto dela. Os totais ainda podem chegar depois.
  update public.aulas a
     set status = 'finalizada', finalizada_em = greatest(a.iniciada_em, a.inicio_previsto + make_interval(mins => a.duracao_min))
   where a.sala_id = r.sala_id and a.id <> r.id and a.status = 'em_andamento'
     and a.inicio_previsto + make_interval(mins => a.duracao_min) < inicio;
  update public.aulas set status = 'em_andamento', iniciada_em = inicio
   where id = p_aula
  returning * into r;
  return r;
end $$;

-- Totais por zona vazios ou estranhos não derrubam os outros resultados; quem retirou o termo no meio não tem totais gravados.
CREATE OR REPLACE FUNCTION public.tv_finalizar_aula(p_aula uuid, p_finalizada_em timestamp with time zone DEFAULT NULL::timestamp with time zone, p_resultados jsonb DEFAULT '[]'::jsonb)
 RETURNS aulas
 LANGUAGE plpgsql
 set search_path = ''
AS $$
declare
  r public.aulas;
  fim timestamptz;
begin
  select * into r from public.aulas where id = p_aula for update;
  if r.id is null or not app.e_equipe(r.academia_id) then
    raise exception 'aula não encontrada' using errcode = 'no_data_found';
  end if;
  update public.participacoes x
     set pontos = round(greatest(0, (e ->> 'pontos')::numeric), 2),
         calorias = round(greatest(0, (e ->> 'calorias')::numeric), 1),
         min_zona = case when app.mapa_zonas_valido(e -> 'min_zona') then e -> 'min_zona' else x.min_zona end,
         min_alvo = round(greatest(0, (e ->> 'min_alvo')::numeric), 1),
         min_ativos = round(greatest(0, (e ->> 'min_ativos')::numeric), 1),
         sinal = case when jsonb_typeof(e -> 'sinal') = 'object' then e -> 'sinal' else x.sinal end
    from jsonb_array_elements(coalesce(p_resultados, '[]'::jsonb)) e
   where x.aula_id = r.id and not app.termo_revogado(x.usuario_id)
     -- Se ela saiu e entrou de novo pelo celular, o id mudou: vale a aluna.
     and x.id = coalesce(
           (select y.id from public.participacoes y where y.aula_id = r.id and y.id = (e ->> 'participacao_id')::uuid),
           (select y.id from public.participacoes y where y.aula_id = r.id and y.usuario_id = (e ->> 'usuario_id')::uuid));

  update public.participacoes x set posicao = o.pos
    from (select id, rank() over (order by pontos desc) as pos from public.participacoes where aula_id = r.id) o
   where x.id = o.id;

  if r.status <> 'finalizada' then
    fim := app.horario_da_tv(p_finalizada_em);
    -- O início pode ter sido recusado ou perdido: começou no primeiro batimento, ou no horário marcado.
    if r.iniciada_em is null then
      select min(l.ts) into r.iniciada_em
        from public.leituras_fc l join public.participacoes x on x.id = l.participacao_id
       where x.aula_id = r.id and l.ts <= fim;
      r.iniciada_em := coalesce(r.iniciada_em, least(r.inicio_previsto, fim));
    end if;
    update public.aulas set status = 'finalizada', iniciada_em = r.iniciada_em, finalizada_em = greatest(fim, r.iniciada_em)
     where id = r.id
    returning * into r;
  end if;
  return r;
end $$;

CREATE OR REPLACE FUNCTION public.tv_reabrir_aula(p_aula uuid, p_zerar boolean DEFAULT false)
 RETURNS aulas
 LANGUAGE plpgsql
 SECURITY DEFINER
 set search_path = ''
AS $$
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
           min_alvo = 0, min_ativos = 0, posicao = null, sinal = null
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

CREATE OR REPLACE FUNCTION public.excluir_pulseiras(p_ids uuid[])
 RETURNS TABLE(apagadas integer, arquivadas integer)
 LANGUAGE plpgsql
 set search_path = ''
AS $$
declare
  acad uuid := app.academia_atual();
  em_uso smallint;
  n_arq integer;
  n_apag integer;
begin
  if acad is null or not app.e_admin(acad) then
    raise exception 'só o admin exclui pulseiras' using errcode = 'insufficient_privilege';
  end if;
  select p.numero into em_uso
    from public.pulseiras p join public.participacoes x on x.pulseira_id = p.id
   where p.id = any (p_ids) and p.academia_id = acad and x.aula_status = 'em_andamento'
   limit 1;
  if em_uso is not null then
    raise exception 'pulseira % está numa aula em andamento', em_uso using errcode = 'check_violation';
  end if;

  -- Reserva em aula que ainda não começou não é histórico: ela sai, e a aluna escolhe outra.
  delete from public.participacoes x using public.pulseiras p
   where x.pulseira_id = p.id and p.id = any (p_ids) and p.academia_id = acad and x.aula_status = 'agendada';

  update public.pulseiras p set arquivada_em = now()
   where p.id = any (p_ids) and p.academia_id = acad and p.arquivada_em is null
     and exists (select 1 from public.participacoes x where x.pulseira_id = p.id);
  get diagnostics n_arq = row_count;

  delete from public.pulseiras p
   where p.id = any (p_ids) and p.academia_id = acad
     and not exists (select 1 from public.participacoes x where x.pulseira_id = p.id);
  get diagnostics n_apag = row_count;

  return query select n_apag, n_arq;
end $$;

-- Aplica um horário salvo às aulas dele (D24), numa transação só. A aula sem alunas muda no lugar, com o mesmo id: a TV
-- pode estar com ela sem internet. Vale para a de hoje que não aconteceu, se o horário novo ainda não passou.
create function public.gestao_aplicar_horario(p_grade uuid) returns integer
language plpgsql set search_path = '' as $$
declare
  g public.grades;
  v_fuso text;
  v_hoje date;
  v_ate date;
  n integer;
begin
  select * into g from public.grades where id = p_grade;
  if g.id is null or not app.e_admin(g.academia_id) then
    raise exception 'horário não encontrado' using errcode = 'no_data_found';
  end if;
  select fuso, (now() at time zone fuso)::date into v_fuso, v_hoje from public.academias where id = g.academia_id;
  select max(data) into v_ate from public.aulas where academia_id = g.academia_id;

  delete from public.aulas a
   where a.grade_id = g.id and a.status = 'agendada' and a.inicio_previsto > now()
     and not (g.ativa and extract(dow from a.data)::smallint = any (g.dias_semana))
     and not exists (select 1 from public.participacoes x where x.aula_id = a.id);

  update public.aulas a
     set sala_id = g.sala_id, tipo_aula_id = g.tipo_aula_id, duracao_min = g.duracao_min,
         inicio_previsto = (a.data + g.hora_inicio) at time zone v_fuso
   where a.grade_id = g.id and a.status = 'agendada' and a.data >= v_hoje and g.ativa
     and extract(dow from a.data)::smallint = any (g.dias_semana)
     and greatest(a.inicio_previsto, (a.data + g.hora_inicio) at time zone v_fuso) > now()
     and not exists (select 1 from public.participacoes x where x.aula_id = a.id);
  get diagnostics n = row_count;

  if v_ate >= v_hoje then
    n := n + public.gerar_aulas(g.academia_id, v_hoje, v_ate);
  end if;
  return n;
end $$;
revoke execute on function public.gestao_aplicar_horario from public, anon;
grant execute on function public.gestao_aplicar_horario to authenticated;
