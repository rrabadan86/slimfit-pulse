-- Testes de regras de negócio e RLS. Rodam numa transação e desfazem tudo.
-- Uso (banco local com migrations + seed aplicados):
--   psql "$DATABASE_URL" -v ON_ERROR_STOP=1 -f supabase/tests/regras.sql
-- Local do Supabase: DATABASE_URL=postgresql://postgres:postgres@127.0.0.1:54322/postgres

\set QUIET on
\pset tuples_only on
\pset format unaligned
begin;

create function pg_temp.ok(cond boolean, msg text) returns void language plpgsql as $$
begin
  if cond is not true then raise exception 'FALHOU: %', msg; end if;
  raise notice 'ok - %', msg;
end $$;

-- Executa `cmd` e exige que dê erro contendo `trecho`.
create function pg_temp.falha(cmd text, trecho text, msg text) returns void language plpgsql as $$
begin
  begin
    execute cmd;
  exception when others then
    if position(trecho in sqlerrm) > 0 then
      raise notice 'ok - % (erro: %)', msg, sqlerrm;
      return;
    end if;
    raise exception 'FALHOU: % — erro inesperado: %', msg, sqlerrm;
  end;
  raise exception 'FALHOU: % — não deu erro', msg;
end $$;

create function pg_temp.como(sub uuid) returns void language plpgsql as $$
begin
  perform set_config('request.jwt.claim.sub', sub::text, true);
  perform set_config('request.jwt.claims', json_build_object('sub', sub, 'role', 'authenticated')::text, true);
end $$;

-- ---------------------------------------------------------------- dados
insert into auth.users (id, email) values
  ('aaaaaaaa-0000-0000-0000-000000000001', 'ana@exemplo.test'),
  ('aaaaaaaa-0000-0000-0000-000000000002', 'bruna@exemplo.test'),
  ('aaaaaaaa-0000-0000-0000-000000000003', 'coach@exemplo.test'),
  ('aaaaaaaa-0000-0000-0000-000000000004', 'outra@exemplo.test');

update public.usuarios set auth_user_id = 'aaaaaaaa-0000-0000-0000-000000000001' where nome = 'Ana Paula Exemplo';
update public.usuarios set auth_user_id = 'aaaaaaaa-0000-0000-0000-000000000002' where nome = 'Bruna Lima Exemplo';
update public.usuarios set auth_user_id = 'aaaaaaaa-0000-0000-0000-000000000003' where nome = 'Professora Exemplo';

insert into public.academias (id, nome) values ('00000000-0000-0000-0000-00000000b002', 'Outra academia');
insert into public.usuarios (academia_id, auth_user_id, perfil, nome)
values ('00000000-0000-0000-0000-00000000b002', 'aaaaaaaa-0000-0000-0000-000000000004', 'admin', 'Admin Outra');

-- Duas aulas controladas na sala principal: A começa daqui a 10 min, B daqui a 70 min.
create temp table t_aulas on commit drop as
with g as (select id from public.grades order by hora_inicio limit 1)
select
  (select id from public.aulas where grade_id = (select id from g) order by data desc limit 1 offset 0) as a,
  (select id from public.aulas where grade_id = (select id from g) order by data desc limit 1 offset 1) as b;
update public.aulas set inicio_previsto = now() + interval '10 minutes', status = 'agendada' where id = (select a from t_aulas);
update public.aulas set inicio_previsto = now() + interval '70 minutes', status = 'agendada' where id = (select b from t_aulas);
-- Tira as demais aulas futuras da frente.
update public.aulas set inicio_previsto = inicio_previsto + interval '30 days'
 where id not in (select a from t_aulas union select b from t_aulas) and inicio_previsto > now() - interval '2 hours';
grant select on t_aulas to authenticated;

create temp table t_pulseiras on commit drop as select numero, id from public.pulseiras where academia_id = '00000000-0000-0000-0000-00000000a001';
grant select on t_pulseiras to authenticated;

-- ------------------------------------------------- integridade do schema
select pg_temp.falha(
  $$insert into public.grades (academia_id, sala_id, tipo_aula_id, dias_semana, hora_inicio, duracao_min)
    values ('00000000-0000-0000-0000-00000000b002', '00000000-0000-0000-0000-0000000005a1',
            '00000000-0000-0000-0000-0000000071a1', '{1}', '10:00', 50)$$,
  'difere', 'academia_id precisa bater com a da tabela-mãe');
select pg_temp.falha(
  $$update public.tipos_aula set pontos_por_zona = '{"1":0,"2":1}' where nome = 'SlimFit'$$,
  'pontos_por_zona_valido', 'pontos_por_zona exige Z1–Z5');
select pg_temp.ok((select fc_max from public.usuarios where nome = 'Carla Souza Exemplo') = 182,
  'fc_max_manual prevalece sobre a idade');

-- ------------------------------------------------------- RLS da aluna
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000001');

select pg_temp.ok((select count(*) from public.usuarios) = 1, 'aluna só vê o próprio cadastro');
select pg_temp.ok((select count(*) from public.parq) = 1, 'aluna só vê o próprio PAR-Q');
select pg_temp.ok((select count(*) from public.receptores) = 0, 'aluna não vê receptores');
select pg_temp.ok((select count(*) from public.tipos_aula) = 2, 'aluna vê os tipos de aula');
-- Update sem permissão não dá erro (0 linhas): checamos o efeito.
update public.tipos_aula set zona_alvo = 5;
select pg_temp.ok((select count(*) from public.tipos_aula where zona_alvo = 5) = 0, 'update da aluna não tem efeito');
select pg_temp.falha($$insert into public.participacoes (aula_id, usuario_id, pulseira_id)
  select a, app.usuario_atual_id(), (select id from t_pulseiras where numero = 40) from t_aulas$$,
  'row-level security', 'aluna não insere participação direto (só via vincular_pulseira)');

-- --------------------------------------------------------- vinculação
select pg_temp.ok((select estado from public.aula_da_vez('00000000-0000-0000-0000-0000000005a1')) = 'aberta',
  'aula que começa em 10 min está aberta');
select pg_temp.falha($$select public.vincular_pulseira((select b from t_aulas), (select id from t_pulseiras where numero = 40))$$,
  'vinculação fechada', 'não vincula na próxima aula (ainda fechada)');

select pg_temp.ok((select pulseira_id from public.vincular_pulseira((select a from t_aulas), (select id from t_pulseiras where numero = 40)))
  = (select id from t_pulseiras where numero = 40), 'Ana vincula a pulseira 40');
select pg_temp.ok((select estado from public.pulseiras_da_aula((select a from t_aulas)) where numero = 40) = 'minha',
  'pulseira 40 aparece como minha');
select pg_temp.ok((select count(*) from public.vincular_pulseira((select a from t_aulas), (select id from t_pulseiras where numero = 42))) = 1,
  'Ana troca para a 42');
select pg_temp.ok((select estado from public.pulseiras_da_aula((select a from t_aulas)) where numero = 40) = 'livre',
  'a 40 volta a ficar livre');

select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000002');
select pg_temp.ok((select estado from public.pulseiras_da_aula((select a from t_aulas)) where numero = 42) = 'em_uso',
  'para Bruna, a 42 está em uso');
select pg_temp.falha($$select public.vincular_pulseira((select a from t_aulas), (select id from t_pulseiras where numero = 42))$$,
  'em uso', 'Bruna não pega a pulseira da Ana');
select pg_temp.ok((select count(*) from public.vincular_pulseira((select a from t_aulas), (select id from t_pulseiras where numero = 41))) = 1,
  'Bruna vincula a 41');
select pg_temp.ok((select count(*) from public.participacoes where aula_id = (select a from t_aulas)) = 1,
  'Bruna só vê a própria participação na aula');
select pg_temp.ok((select bool_and(usuario_id = app.usuario_atual_id()) from public.participacoes), '...e em nenhuma aula vê as das outras');

-- Pulseira em manutenção some do app e não vincula.
reset role;
update public.pulseiras set status = 'manutencao' where numero = 49;
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000002');
select pg_temp.ok(not exists (select 1 from public.pulseiras where numero = 49), 'pulseira em manutenção não aparece para a aluna');
select pg_temp.ok(not exists (select 1 from public.pulseiras_da_aula((select a from t_aulas)) where numero = 49), '...nem na grade da aula');
select pg_temp.falha($$select public.vincular_pulseira((select a from t_aulas), (select id from public.pulseiras where false))$$,
  'indisponível', 'vincular pulseira inexistente/oculta falha');

-- ------------------------------------------ coach inicia: regra 3
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003');
select pg_temp.ok((select count(*) from public.participacoes where aula_id = (select a from t_aulas)) = 2, 'coach vê as participações');
select pg_temp.ok((select status from public.iniciar_aula((select a from t_aulas))) = 'em_andamento', 'coach inicia a aula A');
select pg_temp.ok((select count(*) from public.participacoes where aula_status = 'em_andamento') = 2, 'status propagado às participações');

reset role;
update public.aulas set inicio_previsto = now() + interval '10 minutes' where id = (select b from t_aulas);
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000002');
select pg_temp.ok((select estado || ':' || (proxima_id = (select b from t_aulas))::text
                     from public.aula_da_vez('00000000-0000-0000-0000-0000000005a1')) = 'em_andamento:true',
  'com A em andamento, B (em 10 min) fica trancada');
select pg_temp.falha($$select public.vincular_pulseira((select b from t_aulas), (select id from t_pulseiras where numero = 43))$$,
  'vinculação fechada', 'não vincula em B enquanto A está em andamento');

select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003');
select pg_temp.falha($$select public.iniciar_aula((select b from t_aulas))$$,
  'aulas_uma_em_andamento_por_sala', 'nunca duas aulas em andamento na mesma sala');

-- ------------------------------ uma pulseira por aula em andamento (banco)
reset role;
insert into public.salas (id, academia_id, nome) values ('00000000-0000-0000-0000-0000000005a2', '00000000-0000-0000-0000-00000000a001', 'Sala 2');
insert into public.grades (id, sala_id, tipo_aula_id, dias_semana, hora_inicio, duracao_min)
values ('00000000-0000-0000-0000-00000000c0a2', '00000000-0000-0000-0000-0000000005a2', '00000000-0000-0000-0000-0000000071a1', '{0,1,2,3,4,5,6}', '12:00', 50);
insert into public.aulas (id, grade_id, sala_id, tipo_aula_id, data, inicio_previsto, duracao_min)
values ('00000000-0000-0000-0000-00000000a0a2', '00000000-0000-0000-0000-00000000c0a2', '00000000-0000-0000-0000-0000000005a2',
        '00000000-0000-0000-0000-0000000071a1', current_date, now(), 50);
insert into public.participacoes (aula_id, usuario_id, pulseira_id)
select '00000000-0000-0000-0000-00000000a0a2', (select id from public.usuarios where nome = 'Carla Souza Exemplo'),
       (select id from t_pulseiras where numero = 42);
select pg_temp.falha($$select public.iniciar_aula('00000000-0000-0000-0000-00000000a0a2')$$,
  'participacoes_pulseira_uma_em_andamento', 'pulseira 42 não pode estar em duas aulas em andamento');
select pg_temp.falha($$insert into public.participacoes (aula_id, usuario_id, pulseira_id)
  select '00000000-0000-0000-0000-00000000a0a2', (select id from public.usuarios where nome = 'Daniela Reis Exemplo'),
         (select id from t_pulseiras where numero = 49)$$,
  'manutenção', 'banco recusa vincular pulseira em manutenção');

-- ------------------------------------------------ gestão (fase 2)
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003'); -- professora
insert into public.usuarios (academia_id, perfil, nome, email, nascimento, sexo)
values ('00000000-0000-0000-0000-00000000a001', 'aluna', 'Nova Aluna Exemplo', 'nova@exemplo.test', '1990-01-01', 'F');
select pg_temp.ok((select fc_max from public.usuarios where email = 'nova@exemplo.test') is not null,
  'professora cadastra aluna (FC máx calculada)');
select pg_temp.falha($$insert into public.usuarios (academia_id, perfil, nome)
  values ('00000000-0000-0000-0000-00000000a001', 'coach', 'Outra Professora')$$,
  'row-level security', 'professora não cadastra equipe');
select pg_temp.falha($$update public.usuarios set perfil = 'admin' where email = 'nova@exemplo.test'$$,
  'row-level security', 'professora não promove aluna');
select pg_temp.falha($$update public.usuarios set auth_user_id = 'aaaaaaaa-0000-0000-0000-000000000004'
  where email = 'nova@exemplo.test'$$, 'só o admin', 'professora não liga login a cadastro');
select pg_temp.falha($$insert into public.usuarios (academia_id, perfil, nome, email)
  values ('00000000-0000-0000-0000-00000000a001', 'aluna', 'Duplicada', 'nova@exemplo.test')$$,
  'usuarios_email_unico', 'e-mail único por academia');
select pg_temp.falha($$update public.pulseiras set ble_id = 'c4:8a:1f' where numero = 50$$,
  'pulseiras_ble_id_formato', 'ble_id no formato AA:BB:CC:DD:EE:FF');
update public.pulseiras set ble_id = 'C4:8A:1F:00:00:50' where numero = 50;
select pg_temp.ok((select ultima_aluna from public.pulseiras_resumo where numero = 42) =
  (select u.nome from public.participacoes pa join public.usuarios u on u.id = pa.usuario_id
    where pa.pulseira_id = (select id from t_pulseiras where numero = 42) order by pa.vinculada_em desc limit 1)
  and (select ultima_aluna from public.pulseiras_resumo where numero = 51) is null,
  'resumo mostra a última aluna da pulseira');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000001'); -- aluna
select pg_temp.ok((select count(*) from public.pulseiras_resumo) = (select count(*) from public.pulseiras_resumo where status = 'ativa'),
  'aluna não vê pulseiras em manutenção no resumo');
reset role;

-- -------------------------------------------- isolamento entre academias
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000004');
select pg_temp.ok((select count(*) from public.usuarios) = 1, 'admin de outra academia só vê a própria academia');
select pg_temp.ok((select count(*) from public.pulseiras) = 0, '...e nenhuma pulseira da SlimFit');
select pg_temp.ok((select count(*) from public.aulas) = 0, '...nem aulas');

-- Sem login, nada.
select pg_temp.como('00000000-0000-0000-0000-000000000000');
select pg_temp.ok((select count(*) from public.aulas) = 0, 'sem cadastro, nenhuma aula visível');
reset role;

rollback;
