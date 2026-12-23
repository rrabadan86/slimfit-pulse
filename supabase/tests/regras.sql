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

-- ------------------------------------- excluir / arquivar pulseiras (D25)
insert into auth.users (id, email) values ('aaaaaaaa-0000-0000-0000-000000000005', 'admin@exemplo.test');
insert into public.usuarios (academia_id, auth_user_id, perfil, nome)
values ('00000000-0000-0000-0000-00000000a001', 'aaaaaaaa-0000-0000-0000-000000000005', 'admin', 'Admin Exemplo');
-- 45 ganha histórico (aula agendada na sala 2); 51 nunca foi usada.
insert into public.participacoes (aula_id, usuario_id, pulseira_id)
select '00000000-0000-0000-0000-00000000a0a2', (select id from public.usuarios where nome = 'Daniela Reis Exemplo'),
       (select id from t_pulseiras where numero = 45);
create temp table t_em_uso on commit drop as
  select pulseira_id as id from public.participacoes where aula_id = (select a from t_aulas) limit 1;
grant select on t_em_uso to authenticated;

set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003'); -- professora
select pg_temp.falha($$select * from public.excluir_pulseiras(array[(select id from t_pulseiras where numero = 51)])$$,
  'só o admin', 'professora não exclui pulseira');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000005'); -- admin
select pg_temp.falha($$select * from public.excluir_pulseiras(array[(select id from t_em_uso), (select id from t_pulseiras where numero = 51)])$$,
  'aula em andamento', 'não exclui pulseira em aula em andamento (e não mexe nas outras)');
select pg_temp.ok(exists (select 1 from public.pulseiras where numero = 51), '...a 51 continua lá');
select pg_temp.ok((select apagadas || '/' || arquivadas from public.excluir_pulseiras(
    array[(select id from t_pulseiras where numero = 45), (select id from t_pulseiras where numero = 51)])) = '1/1',
  'exclusão em lote: 51 apagada, 45 (com histórico) arquivada');
select pg_temp.ok(not exists (select 1 from public.pulseiras where numero = 51)
  and (select arquivada_em is not null and tem_historico from public.pulseiras_resumo where numero = 45),
  'resumo mostra a 45 arquivada e com histórico');
select pg_temp.ok((select count(*) from public.participacoes where pulseira_id = (select id from t_pulseiras where numero = 45)) >= 1,
  'histórico da arquivada continua');
insert into public.pulseiras (academia_id, numero, modelo) values ('00000000-0000-0000-0000-00000000a001', 45, 'Coospo HW807');
select pg_temp.ok((select count(*) from public.pulseiras where numero = 45) = 2, 'número da arquivada pode ser reusado');
select pg_temp.falha($$select public.restaurar_pulseira((select id from t_pulseiras where numero = 45))$$,
  'pulseiras_numero_unico', 'não restaura se o número já está em outra pulseira');
delete from public.pulseiras where numero = 45 and arquivada_em is null;
select pg_temp.ok(public.restaurar_pulseira((select id from t_pulseiras where numero = 45)), 'admin restaura a 45');
select pg_temp.ok((select apagadas = 0 and arquivadas = 1 from public.excluir_pulseiras(array[(select id from t_pulseiras where numero = 45)])),
  'arquiva de novo');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000001'); -- aluna
select pg_temp.ok(not exists (select 1 from public.pulseiras where numero = 45), 'aluna não vê pulseira arquivada');
select pg_temp.ok(not exists (select 1 from public.pulseiras_da_aula((select a from t_aulas)) where numero = 45), '...nem na grade da aula');
reset role;
select pg_temp.falha($$insert into public.participacoes (aula_id, usuario_id, pulseira_id)
  select (select b from t_aulas), (select id from public.usuarios where nome = 'Daniela Reis Exemplo'),
         (select id from t_pulseiras where numero = 45)$$,
  'arquivada', 'banco recusa vincular pulseira arquivada');

-- --------------------------------------- TV e vínculo pela equipe (D26)
create temp table t_rec on commit drop as select id from public.receptores
  where academia_id = '00000000-0000-0000-0000-00000000a001' limit 1;
grant select on t_rec to authenticated;
create temp table t_al on commit drop as select nome, id from public.usuarios
  where academia_id = '00000000-0000-0000-0000-00000000a001';
grant select on t_al to authenticated;
create function pg_temp.al(n text) returns uuid language sql as $$ select id from t_al where nome = n $$;
create function pg_temp.pu(n int) returns uuid language sql as $$ select id from t_pulseiras where numero = n $$;
-- Tira de B quem o seed tiver colocado, para partir do zero.
delete from public.participacoes where aula_id = (select b from t_aulas);

set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003'); -- professora
select pg_temp.ok((select pulseira_id from public.equipe_vincular((select b from t_aulas), pg_temp.al('Carla Souza Exemplo'), pg_temp.pu(43)))
  = pg_temp.pu(43), 'professora vincula Carla à aula agendada B com a 43');
select pg_temp.falha($$select public.equipe_vincular((select b from t_aulas), pg_temp.al('Daniela Reis Exemplo'), pg_temp.pu(43))$$,
  'já está com Carla', 'mesma pulseira não vai para duas alunas');
select pg_temp.falha($$select public.equipe_vincular((select b from t_aulas), pg_temp.al('Daniela Reis Exemplo'), pg_temp.pu(49))$$,
  'manutenção', 'pulseira em manutenção recusada');
select pg_temp.falha($$select public.equipe_vincular((select b from t_aulas), pg_temp.al('Daniela Reis Exemplo'), pg_temp.pu(45))$$,
  'não encontrada', 'pulseira arquivada recusada');
reset role;
update public.usuarios set treina = false where nome in ('Professora Exemplo', 'Carla Souza Exemplo');
select pg_temp.ok((select treina from public.usuarios where nome = 'Carla Souza Exemplo'), 'aluna sempre faz aula');
set local role authenticated;
select pg_temp.falha($$select public.equipe_vincular((select b from t_aulas), pg_temp.al('Professora Exemplo'), pg_temp.pu(44))$$,
  'aluna não encontrada', 'da equipe, quem não faz aula não entra');
reset role;
update public.usuarios set treina = true where nome = 'Professora Exemplo';
set local role authenticated;
select pg_temp.ok((select count(*) from public.equipe_vincular((select b from t_aulas), pg_temp.al('Professora Exemplo'), pg_temp.pu(44))) = 1,
  'professora que faz aula entra com pulseira');
select pg_temp.ok((select count(*) = 1 from public.gestao_termos(pg_temp.al('Professora Exemplo'))), 'professora que treina também responde ao termo');
select pg_temp.ok(public.equipe_desvincular((select b from t_aulas), pg_temp.al('Professora Exemplo')), 'e sai da aula');
select public.equipe_vincular((select b from t_aulas), pg_temp.al('Carla Souza Exemplo'), pg_temp.pu(44));
select pg_temp.ok((select count(*) = 1 and min(pulseira_id::text) = pg_temp.pu(44)::text from public.participacoes
  where aula_id = (select b from t_aulas) and usuario_id = pg_temp.al('Carla Souza Exemplo')), 'vincular de novo troca a pulseira');
select pg_temp.ok((select count(*) from public.equipe_vincular((select a from t_aulas), pg_temp.al('Daniela Reis Exemplo'), pg_temp.pu(47))
  where aula_status = 'em_andamento') = 1, 'aluna atrasada entra na aula em andamento');
select pg_temp.ok(public.equipe_desvincular((select a from t_aulas), pg_temp.al('Daniela Reis Exemplo')), 'professora tira aluna sem batimentos');
reset role;
insert into public.leituras_fc (participacao_id, ts, bpm)
select id, now(), 120 from public.participacoes where aula_id = (select a from t_aulas) order by vinculada_em limit 1;
-- Os testes rodam numa transação (now() fixo): A "começou" há 30 min.
update public.aulas set iniciada_em = now() - interval '30 minutes' where id = (select a from t_aulas);
create temp table t_comleitura on commit drop as select usuario_id as id from public.participacoes
  where id = (select participacao_id from public.leituras_fc limit 1);
grant select on t_comleitura to authenticated;
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003');
select pg_temp.falha($$select public.equipe_desvincular((select a from t_aulas), (select id from t_comleitura))$$,
  'já tem batimentos', 'não tira aluna que já tem batimentos');

-- Dados da aula para a TV.
select pg_temp.ok((select (j -> 'tipo' ->> 'zona_alvo')::int between 1 and 5
                     and jsonb_array_length(j -> 'participantes') = (select count(*) from public.participacoes where aula_id = (select a from t_aulas))
                     and (j -> 'participantes' -> 0 ->> 'pulseira_numero') is not null
                   from (select public.tv_aula((select a from t_aulas)) j) x), 'tv_aula traz tipo e participantes com pulseira');

-- Sinal de vida.
select pg_temp.ok(public.tv_sinal((select id from t_rec), '0.3.0', '[{"ble_id":"c4:8a:1f:00:00:50","bateria":77},{"ble_id":"00:00:00:00:00:00","bateria":5}]') = 1,
  'tv_sinal atualiza só pulseira cadastrada');
select pg_temp.ok((select bateria = 77 and ultimo_sinal > now() - interval '1 minute' from public.pulseiras where numero = 50)
  and (select online and versao_app = '0.3.0' from public.receptores where id = (select id from t_rec)), '...bateria, último sinal e receptor online');

-- Fim da aula com resultados e horário da TV.
create temp table t_res on commit drop as
select jsonb_agg(jsonb_build_object('participacao_id', id, 'pontos', 10 + k, 'calorias', 200.44,
         'min_zona', '{"1":1,"2":2,"3":3,"4":30,"5":1}'::jsonb, 'min_alvo', 30, 'min_ativos', 36)) as j
from (select id, row_number() over () as k from public.participacoes where aula_id = (select a from t_aulas)) x;
select pg_temp.ok((select status = 'finalizada' and finalizada_em < now() - interval '50 seconds'
                     from public.tv_finalizar_aula((select a from t_aulas), now() - interval '1 minute', (select j from t_res))),
  'TV finaliza com o horário em que a professora tocou');
select pg_temp.ok((select bool_and(calorias = 200.4 and min_alvo = 30 and posicao is not null) and min(posicao) = 1
                   from public.participacoes where aula_id = (select a from t_aulas)), 'resultados gravados e posições calculadas');
select pg_temp.ok((select status from public.tv_finalizar_aula((select a from t_aulas), now(), (select j from t_res))) = 'finalizada',
  'finalizar de novo (fila offline) não dá erro');
select pg_temp.falha($$select public.equipe_vincular((select a from t_aulas), pg_temp.al('Daniela Reis Exemplo'), pg_temp.pu(48))$$,
  'já terminou', 'não vincula em aula finalizada');

-- Início com horário da TV.
select pg_temp.falha($$select public.tv_iniciar_aula((select b from t_aulas), now() - interval '8 days')$$,
  'horário inválido', 'recusa horário de mais de 7 dias atrás');
select pg_temp.ok((select status = 'em_andamento' and iniciada_em < now() - interval '50 seconds'
                     from public.tv_iniciar_aula((select b from t_aulas), now() - interval '1 minute')), 'TV inicia B com o horário do toque');
select pg_temp.ok((select status from public.tv_iniciar_aula((select b from t_aulas), now())) = 'em_andamento',
  'iniciar de novo (fila offline) não dá erro');

-- ------------------------------ D30: retomar ou recomeçar aula finalizada
select pg_temp.falha($$select public.tv_reabrir_aula((select a from t_aulas))$$,
  'outra aula está em andamento', 'não reabre A com B em andamento na sala');
select public.tv_finalizar_aula((select b from t_aulas), now(), '[]');
select pg_temp.falha($$select public.tv_reabrir_aula('00000000-0000-0000-0000-00000000a0a2')$$,
  'não foi iniciada', 'não reabre aula agendada');
select pg_temp.ok((select status = 'em_andamento' and finalizada_em is null and iniciada_em = now() - interval '30 minutes'
                     from public.tv_reabrir_aula((select a from t_aulas))), 'retomar: A volta a andar com o início original');
select pg_temp.ok((select bool_and(pontos >= 10 and posicao is null) from public.participacoes where aula_id = (select a from t_aulas))
  and (select count(*) from public.leituras_fc l join public.participacoes x on x.id = l.participacao_id where x.aula_id = (select a from t_aulas)) = 1,
  '...mantém pontos e batimentos e limpa as posições');
select pg_temp.ok((select (j -> 'participantes' -> 0 ->> 'pontos')::numeric >= 10 and (j -> 'participantes' -> 0 -> 'min_zona' ->> '4')::numeric = 30
                   from (select public.tv_aula((select a from t_aulas)) j) x), 'tv_aula traz os totais para a TV continuar');
select pg_temp.ok((select status from public.tv_reabrir_aula((select a from t_aulas))) = 'em_andamento', 'reabrir de novo não dá erro');
select public.tv_finalizar_aula((select a from t_aulas), now(), (select j from t_res));
select pg_temp.ok((select iniciada_em = now() and status = 'em_andamento' from public.tv_reabrir_aula((select a from t_aulas), true)),
  'recomeçar: cronômetro do zero');
select pg_temp.ok((select bool_and(pontos = 0 and calorias = 0 and min_alvo = 0 and (min_zona ->> '4')::numeric = 0)
                   from public.participacoes where aula_id = (select a from t_aulas))
  and (select count(*) from public.leituras_fc l join public.participacoes x on x.id = l.participacao_id where x.aula_id = (select a from t_aulas)) = 0,
  '...zera os totais e apaga os batimentos');
select public.tv_finalizar_aula((select a from t_aulas), now(), '[]');
reset role;
update public.aulas set inicio_previsto = now() - interval '2 hours' where id = (select a from t_aulas);
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003');
select pg_temp.falha($$select public.tv_reabrir_aula((select a from t_aulas))$$, 'já acabou', 'fora do horário previsto não reabre');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000001'); -- aluna
select pg_temp.falha($$select public.tv_reabrir_aula((select b from t_aulas))$$, 'aula não encontrada', 'aluna não reabre aula');

select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000001'); -- aluna
select pg_temp.falha($$select public.equipe_vincular((select b from t_aulas), pg_temp.al('Daniela Reis Exemplo'), pg_temp.pu(48))$$,
  'aula não encontrada', 'aluna não usa o vínculo da equipe');
select pg_temp.falha($$select public.tv_aula((select b from t_aulas))$$, 'aula não encontrada', 'aluna não lê os dados da TV');
reset role;

-- -------------------------------------------- D29: versões do app da TV
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000005'); -- admin
insert into public.versoes_tv (academia_id, version_code, versao, caminho, tamanho_bytes, sha256, notas)
values ('00000000-0000-0000-0000-00000000a001', 8, '0.4.0', '00000000-0000-0000-0000-00000000a001/8-0.4.0.apk', 11000000, repeat('a', 64), 'teste');
select pg_temp.ok((select publicada_por from public.versoes_tv where version_code = 8) is not null, 'admin publica versão (com autor)');
select pg_temp.falha($$insert into public.versoes_tv (academia_id, version_code, versao, caminho, tamanho_bytes, sha256)
  values ('00000000-0000-0000-0000-00000000a001', 8, '0.4.1', 'x', 1, repeat('b', 64))$$, 'versoes_tv_academia_id_version_code_key', 'não repete o número da versão');
select pg_temp.falha($$insert into public.versoes_tv (academia_id, version_code, versao, caminho, tamanho_bytes, sha256)
  values ('00000000-0000-0000-0000-00000000a001', 9, 'versão nova', 'x', 1, repeat('b', 64))$$, 'versoes_tv_versao_check', 'versão no formato 1.2.3');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003'); -- coach (a TV)
select pg_temp.ok((select max(version_code) from public.versoes_tv) = 8, 'a TV (coach) lê a última versão');
select pg_temp.falha($$insert into public.versoes_tv (academia_id, version_code, versao, caminho, tamanho_bytes, sha256)
  values ('00000000-0000-0000-0000-00000000a001', 10, '0.5.0', 'x', 1, repeat('c', 64))$$, 'row-level security', 'coach não publica versão');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000001'); -- aluna
select pg_temp.ok((select count(*) from public.versoes_tv) = 0, 'aluna não vê versões da TV');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000004'); -- outra academia
select pg_temp.ok((select count(*) from public.versoes_tv) = 0, 'outra academia não vê versões da SlimFit');
reset role;

-- -------------------------------------------- D34: app da aluna
-- Ana e Bruna numa aula finalizada com totais conhecidos.
create temp table t_d34 on commit drop as select (select b from t_aulas) as aula;
grant select on t_d34 to authenticated;
delete from public.participacoes where aula_id = (select aula from t_d34);
insert into public.participacoes (aula_id, usuario_id, pulseira_id, pontos, calorias, min_alvo, min_ativos, posicao)
values ((select aula from t_d34), pg_temp.al('Ana Paula Exemplo'), pg_temp.pu(40), 20, 310.5, 25, 40, 2),
       ((select aula from t_d34), pg_temp.al('Bruna Lima Exemplo'), pg_temp.pu(41), 30, 350, 30, 45, 1);
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000001'); -- Ana
select pg_temp.ok((select pontos = 20 and calorias = 310.5 and posicao = 2 and turma = 2 and pulseira = 40 and tipo is not null
                   from public.aluna_aulas((select aula from t_d34))), 'resumo: a aluna vê os próprios totais, posição e tamanho da turma');
select pg_temp.ok((select count(*) from public.aluna_aulas() where pontos = 30) = 0, '...e nunca os números da colega');
select pg_temp.ok((select r.inicio = a.inicio_previsto from public.aluna_aulas((select aula from t_d34)) r
                   join public.aulas a on a.id = r.aula_id), 'resumo mostra o horário da turma (início previsto, D41)');
select pg_temp.ok((select count(*) from public.aluna_aulas()) >= 1
  and (select bool_and(true) from public.aluna_aulas(null, 1)) and (select count(*) from public.aluna_aulas(null, 1)) = 1,
  'histórico respeita o limite');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003'); -- coach não tem participação
select pg_temp.ok((select count(*) from public.aluna_aulas()) = 0, 'quem não participou não recebe nada');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000004'); -- outra academia
select pg_temp.ok((select count(*) from public.aluna_aulas((select aula from t_d34))) = 0, 'outra academia não lê a aula');
reset role;

-- -------------------------------------------- D38: verso do card na TV
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003'); -- coach (a TV)
select pg_temp.ok((select (e ->> 'aulas_mes')::int >= 1 and e ? 'recorde_pontos' and e ? 'pulseira_modelo'
                   from jsonb_array_elements(public.tv_aula((select aula from t_d34)) -> 'participantes') e
                   where (e ->> 'pulseira_numero')::int = 40), 'tv_aula manda aulas no mês, recorde e modelo para o verso do card');
reset role;

-- -------------------------------------------- D39: aula avulsa pela TV
insert into public.salas (academia_id, nome) values
  ('00000000-0000-0000-0000-00000000a001', 'Sala avulsa'), ('00000000-0000-0000-0000-00000000a001', 'Sala com grade');
create temp table t_d39 on commit drop as select
  (select id from public.salas where nome = 'Sala avulsa') as sala,
  (select id from public.salas where nome = 'Sala com grade') as sala2,
  (select id from public.tipos_aula where academia_id = '00000000-0000-0000-0000-00000000a001' order by nome limit 1) as tipo;
grant select on t_d39 to authenticated;
-- Na outra sala há uma aula da grade daqui a 30 min.
insert into public.aulas (academia_id, grade_id, sala_id, tipo_aula_id, data, inicio_previsto, duracao_min)
select '00000000-0000-0000-0000-00000000a001', (select id from public.grades limit 1), sala2, tipo, current_date + 1000,
       now() + interval '30 minutes', 50 from t_d39;
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003'); -- coach (a TV)
select pg_temp.ok((select grade_id is null and status = 'agendada' and duracao_min = 45
                     and inicio_previsto <= now() and inicio_previsto > now() - interval '1 minute'
                   from public.tv_criar_aula_avulsa((select sala from t_d39), (select tipo from t_d39), 45)),
  'a TV cria a aula avulsa começando agora, sem horário da grade');
select pg_temp.ok((select estado = 'aberta' from public.aula_da_vez((select sala from t_d39))),
  'a avulsa vira a aula da vez da sala (vinculação aberta)');
select pg_temp.ok((select (public.tv_aula(aula_id) ->> 'avulsa')::boolean from public.aula_da_vez((select sala from t_d39))),
  'tv_aula diz que é avulsa (e funciona sem grade)');
select pg_temp.falha($$select public.tv_criar_aula_avulsa((select sala from t_d39), (select tipo from t_d39), 45)$$,
  'já tem aula marcada', 'não cria outra avulsa por cima');
select pg_temp.falha($$select public.tv_criar_aula_avulsa((select sala2 from t_d39), (select tipo from t_d39), 50)$$,
  'já tem aula marcada às', 'não cria avulsa que cruza com aula da grade');
select pg_temp.ok((select count(*) = 1 from public.tv_criar_aula_avulsa((select sala2 from t_d39), (select tipo from t_d39), 20)),
  '...mas cabe uma avulsa curta que termina antes');
select pg_temp.falha($$select public.tv_criar_aula_avulsa((select sala2 from t_d39), (select tipo from t_d39), 5)$$,
  'duração inválida', 'duração fora de 10–240 min');
select pg_temp.ok((select count(*) = 1 from public.equipe_vincular(
    (select aula_id from public.aula_da_vez((select sala from t_d39))), pg_temp.al('Ana Paula Exemplo'), pg_temp.pu(42))),
  'a professora vincula aluna na avulsa (sem limite de vagas da grade)');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000001'); -- aluna
select pg_temp.falha($$select public.tv_criar_aula_avulsa((select sala from t_d39), (select tipo from t_d39), 45)$$,
  'sala não encontrada', 'aluna não cria aula avulsa');
select pg_temp.ok((select avulsa from public.aluna_aulas() where aula_id = (select aula_id from public.aula_da_vez((select sala from t_d39)))),
  'no app da aluna a aula aparece marcada como avulsa');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000004'); -- outra academia
select pg_temp.falha($$select public.tv_criar_aula_avulsa((select sala from t_d39), (select tipo from t_d39), 45)$$,
  'sala não encontrada', 'outra academia não cria aula na sala da SlimFit');
reset role;

-- -------------------------------------------- D40: histórico de uso da pulseira
insert into public.leituras_fc (participacao_id, ts, bpm)
select id, now() - interval '5 minutes', 120 from public.participacoes
 where aula_id = (select aula from t_d34) and pulseira_id = pg_temp.pu(41);
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003'); -- coach
select pg_temp.ok((select nome = 'Bruna Lima Exemplo' and batimentos = 1 and ultimo_batimento = now() - interval '5 minutes'
                     and tipo is not null and sala is not null
                   from public.pulseira_historico(pg_temp.pu(41)) where aula_id = (select aula from t_d34)),
  'histórico da pulseira: quem usou, turma, sala e último batimento');
select pg_temp.ok((select count(*) from public.pulseira_historico(pg_temp.pu(41), 1)) = 1, 'histórico respeita o limite');
select pg_temp.ok((select r.ultimo_batimento is not distinct from (select h.ultimo_batimento from public.pulseira_historico(pg_temp.pu(41), 1) h)
                   from public.pulseiras_resumo r where r.numero = 41),
  'lista de pulseiras mostra o último batimento da última aluna');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000001'); -- aluna
select pg_temp.ok((select count(*) from public.pulseira_historico(pg_temp.pu(41))) = 0, 'aluna não vê o histórico da pulseira');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000004'); -- outra academia
select pg_temp.ok((select count(*) from public.pulseira_historico(pg_temp.pu(41))) = 0, 'outra academia não vê o histórico');
reset role;

-- -------------------------------------------- D42: ranking da academia na gestão
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003'); -- coach
select pg_temp.ok((select count(*) from public.gestao_ranking('pontos', 'sempre')) > 0, 'ranking da academia tem alunas');
select pg_temp.ok((select r.usuario_id = (select pa.usuario_id from public.participacoes pa join public.aulas a on a.id = pa.aula_id
                                            where a.status = 'finalizada' group by pa.usuario_id order by sum(pa.pontos) desc limit 1)
                   from public.gestao_ranking('pontos', 'sempre') r where r.posicao = 1 limit 1),
  'ranking por pontos: 1ª é quem somou mais pontos em aulas finalizadas');
select pg_temp.ok((select bool_and(r.valor = (select count(*) from public.participacoes pa join public.aulas a on a.id = pa.aula_id
                                               where a.status = 'finalizada' and pa.usuario_id = r.usuario_id and app.fez_aula(pa)))
                   from public.gestao_ranking('aulas', 'sempre') r),
  'ranking por aulas conta só as aulas finalizadas em que ela teve batimentos');
select pg_temp.ok((select coalesce(sum(valor), 0) from public.gestao_ranking('calorias', 'semana', 50))
                  <= (select coalesce(sum(valor), 0) from public.gestao_ranking('calorias', 'sempre', 50)),
  'ranking da semana não soma mais que o de sempre');
select pg_temp.falha($$select * from public.gestao_ranking('peso', 'mes')$$, 'métrica inválida', 'ranking recusa métrica desconhecida');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000001'); -- aluna
select pg_temp.ok((select count(*) from public.gestao_ranking('pontos', 'sempre')) = 0, 'aluna não vê o ranking da gestão');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000004'); -- outra academia
select pg_temp.ok((select count(*) from public.gestao_ranking('pontos', 'sempre')) = 0, 'outra academia não vê o ranking');
reset role;

-- -------------------------------------------- D47: perfil da aluna na gestão
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003'); -- coach
select pg_temp.ok((select bool_and(x.pontos = r.valor and x.posicao = r.posicao)
                     from public.gestao_ranking('pontos', 'sempre', 50) r, public.gestao_resumo_aluna(r.usuario_id, 'sempre') x),
  'resumo da aluna bate com o ranking: mesmos pontos e mesma posição');
select pg_temp.ok((select bool_and(x.aulas = r.valor) from public.gestao_ranking('aulas', 'mes', 50) r, public.gestao_resumo_aluna(r.usuario_id, 'mes') x),
  'resumo do mês conta as mesmas aulas do ranking');
select pg_temp.ok((select count(*) = 1 and bool_and(x.aulas = 0 and x.posicao is null)
                     from (select id from public.usuarios u where perfil = 'aluna'
                            and not exists (select 1 from public.participacoes p where p.usuario_id = u.id) limit 1) u,
                          public.gestao_resumo_aluna(u.id, 'sempre') x), 'quem nunca treinou aparece zerada e sem posição');
select pg_temp.falha($$select * from public.gestao_resumo_aluna(gen_random_uuid(), 'ano')$$, 'período inválido', 'resumo recusa período desconhecido');
create temp table t_perfil on commit drop as select usuario_id from public.gestao_ranking('pontos', 'sempre') limit 1;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000001'); -- aluna
select pg_temp.ok((select count(*) = 0 from t_perfil t, public.gestao_resumo_aluna(t.usuario_id, 'sempre')), 'aluna não lê o resumo da gestão');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000004'); -- outra academia
select pg_temp.ok((select count(*) = 0 from t_perfil t, public.gestao_resumo_aluna(t.usuario_id, 'sempre')), 'outra academia não lê o resumo');
reset role;

-- -------------------------------------------- servidor (service_role) liga o login ao cadastro
-- Com nascimento, o gatilho chama app.fc_max_tanaka: era aí que o servidor batia em "permission denied for schema app".
update public.usuarios set nascimento = '1990-05-10' where nome = 'Bruna Lima Exemplo';
discard plans; -- sem plano em cache: o gatilho é preparado de novo com as permissões do servidor
set local role service_role;
update public.usuarios set auth_user_id = 'aaaaaaaa-0000-0000-0000-000000000002' where nome = 'Bruna Lima Exemplo';
select pg_temp.ok((select auth_user_id = 'aaaaaaaa-0000-0000-0000-000000000002' from public.usuarios where nome = 'Bruna Lima Exemplo'),
  'service_role liga o login ao cadastro (gatilhos do schema app)');
reset role;

-- -------------------------------------------- termo de consentimento (D45)
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000001'); -- Ana
select pg_temp.ok(public.meu_termo() ->> 'situacao' = 'sem_termo', 'sem termo publicado, nada muda para a aluna');
select pg_temp.falha($$select public.aceitar_termo(1)$$, 'o termo mudou', 'não dá para aceitar o que não existe');
select pg_temp.falha($$select public.admin_publicar_termo('r', 't')$$, 'só o admin', 'aluna não publica termo');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003'); -- professora
select pg_temp.falha($$select public.admin_publicar_termo('r', 't')$$, 'só o admin', 'professora não publica termo');
reset role;
insert into auth.users (id, email) values ('aaaaaaaa-0000-0000-0000-000000000009', 'dono@exemplo.test');
insert into public.usuarios (academia_id, auth_user_id, perfil, nome)
values ('00000000-0000-0000-0000-00000000a001', 'aaaaaaaa-0000-0000-0000-000000000009', 'admin', 'Dono Exemplo');
create temp table t_termo on commit drop as select
  (select id from public.usuarios where nome = 'Ana Paula Exemplo') as ana,
  (select id from public.usuarios where nome = 'Bruna Lima Exemplo') as bruna,
  gen_random_uuid() as aula, gen_random_uuid() as aula2;
grant select on t_termo to authenticated;
update public.usuarios set nascimento = '1990-05-10', peso_kg = 60 where nome = 'Ana Paula Exemplo';
-- Duas aulas avulsas bem no futuro, sem interferir nas outras.
insert into public.aulas (id, academia_id, sala_id, tipo_aula_id, data, inicio_previsto, duracao_min)
select x.id, s.academia_id, s.id, (select id from public.tipos_aula where academia_id = s.academia_id limit 1),
       current_date + 400 + x.n, now() + make_interval(days => 400 + x.n), 50
  from public.salas s, (select aula as id, 0 as n from t_termo union all select aula2, 1 from t_termo) x
 where s.id = '00000000-0000-0000-0000-0000000005a1';

set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000009'); -- admin
select pg_temp.falha($$select public.admin_exigir_termo(true)$$, 'publique o termo antes', 'bloqueio exige termo publicado');
select pg_temp.falha($$select public.admin_publicar_termo('r', 'Controladora: [PREENCHER nome]')$$, 'PREENCHER', 'rascunho incompleto não é publicado');
select pg_temp.ok(public.admin_publicar_termo('Resumo', 'Texto um') = 1, 'admin publica a versão 1');
select pg_temp.falha($$insert into public.termos (academia_id, versao, resumo, texto) values ('00000000-0000-0000-0000-00000000a001', 9, 'a', 'b')$$,
  'permission denied', 'ninguém grava termo direto na tabela');
select pg_temp.ok((select situacao = 'pendente' from public.gestao_termos((select ana from t_termo))), 'com termo publicado, Ana fica pendente');
select pg_temp.ok((public.equipe_vincular((select aula from t_termo), (select ana from t_termo), (select id from t_pulseiras where numero = 40))).id is not null,
  'bloqueio desligado: pendente ainda recebe pulseira');
select public.equipe_desvincular((select aula from t_termo), (select ana from t_termo));
select public.admin_exigir_termo(true);
select pg_temp.falha($$select public.equipe_vincular((select aula from t_termo), (select ana from t_termo), (select id from t_pulseiras where numero = 40))$$,
  'Ana ainda não aceitou o termo', 'bloqueio ligado: gestão e TV não vinculam pendente');

select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000001'); -- Ana
select pg_temp.falha($$select public.aceitar_termo(2)$$, 'o termo mudou', 'aceite vale só para a versão lida');
select public.aceitar_termo(1);
select public.aceitar_termo(1);
select pg_temp.ok((select count(*) = 1 from public.consentimentos), 'toque duplo grava um aceite só, e ela só vê os dela');
select pg_temp.ok(public.meu_termo() ->> 'situacao' = 'aceito', 'Ana aceitou pelo app');
select pg_temp.falha($$update public.consentimentos set acao = 'revogado'$$, 'permission denied', 'aluna não edita o histórico');
select pg_temp.falha($$select public.equipe_registrar_termo((select ana from t_termo), true)$$, 'aluna não encontrada', 'aluna não registra papel');
select pg_temp.ok((select count(*) = 0 from public.gestao_termos()), 'aluna não vê a situação das outras');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000002'); -- Bruna
select pg_temp.ok((select count(*) = 0 from public.consentimentos), 'uma aluna não vê o aceite da outra');

select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003'); -- professora
select pg_temp.ok((public.equipe_vincular((select aula from t_termo), (select ana from t_termo), (select id from t_pulseiras where numero = 40))).id is not null,
  'quem aceitou recebe pulseira com o bloqueio ligado');
select pg_temp.falha($$select public.admin_exigir_termo(false)$$, 'só o admin', 'professora não muda o bloqueio');

-- Menor de idade: só papel, com responsável.
reset role;
update public.usuarios set nascimento = current_date - interval '17 years' where id = (select bruna from t_termo);
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000002');
select pg_temp.falha($$select public.aceitar_termo(1)$$, 'menor de 18', 'menor não aceita pelo app');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003');
select pg_temp.falha($$select public.equipe_registrar_termo((select bruna from t_termo), true, ' ')$$, 'responsável', 'papel de menor exige o responsável');
select public.equipe_registrar_termo((select bruna from t_termo), true, 'Mãe Exemplo');
select pg_temp.ok((select situacao = 'aceito' and origem = 'papel' and responsavel = 'Mãe Exemplo' and registrado_por = 'Professora Exemplo'
  from public.gestao_termos((select bruna from t_termo))), 'papel registrado com responsável e quem registrou');

-- Revogar tira das aulas futuras, bloqueia sempre e para de guardar batimentos.
reset role;
insert into public.participacoes (aula_id, usuario_id, pulseira_id)
select aula2, ana, (select id from t_pulseiras where numero = 40) from t_termo;
update public.aulas set status = 'finalizada', iniciada_em = now(), finalizada_em = now() where id = (select aula2 from t_termo);
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000001');
select public.revogar_termo();
select pg_temp.ok(public.meu_termo() ->> 'situacao' = 'revogado', 'Ana revogou');
reset role;
select pg_temp.ok(not exists (select 1 from public.participacoes x, t_termo t where x.aula_id = t.aula and x.usuario_id = t.ana), 'revogar tira da aula que ainda não começou');
select pg_temp.ok(exists (select 1 from public.participacoes x, t_termo t where x.aula_id = t.aula2 and x.usuario_id = t.ana), '...e mantém as aulas já feitas');
insert into public.leituras_fc (participacao_id, ts, bpm)
select x.id, clock_timestamp() + d, 120 from public.participacoes x, t_termo t, (values (interval '1 minute'), (interval '-1 hour')) v(d)
 where x.aula_id = t.aula2 and x.usuario_id = t.ana;
select pg_temp.ok((select count(*) = 1 from public.leituras_fc l join public.participacoes x on x.id = l.participacao_id join t_termo t on x.aula_id = t.aula2 and x.usuario_id = t.ana),
  'batimento depois da revogação não é guardado; o anterior sim');
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000009');
select public.admin_exigir_termo(false);
select pg_temp.falha($$select public.equipe_vincular((select aula from t_termo), (select ana from t_termo), (select id from t_pulseiras where numero = 41))$$,
  'não autoriza', 'revogado bloqueia mesmo com o bloqueio desligado');
select pg_temp.falha($$select public.admin_apagar_dados((select ana from t_termo))$$, 'não há pedido', 'sem pedido, nada é apagado');

-- Exclusão a pedido.
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000001');
select public.pedir_exclusao_dados();
select public.pedir_exclusao_dados();
select pg_temp.ok((select count(*) = 1 from public.consentimentos where acao = 'exclusao_pedida'), 'pedido de exclusão registrado uma vez');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003');
select pg_temp.falha($$select public.admin_apagar_dados((select ana from t_termo))$$, 'não encontrada', 'professora não apaga dados');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000004');
select pg_temp.falha($$select public.admin_apagar_dados((select ana from t_termo))$$, 'não encontrada', 'admin de outra academia não apaga dados');
select pg_temp.ok((select count(*) = 0 from public.termos), 'outra academia não vê o termo');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000009');
select public.admin_apagar_dados((select ana from t_termo));
select pg_temp.ok((select exclusao_pedida_em is null from public.gestao_termos((select ana from t_termo))), 'pedido atendido');
reset role;
select pg_temp.ok(not exists (select 1 from public.participacoes where usuario_id = (select ana from t_termo))
  and (select peso_kg is null and nome = 'Ana Paula Exemplo' from public.usuarios where id = (select ana from t_termo)), 'aulas e medidas apagadas; cadastro fica');

-- Versão nova pede novo aceite; histórico não muda nem para o servidor.
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000009');
select pg_temp.ok(public.admin_publicar_termo('Resumo 2', 'Texto dois') = 2, 'versão 2 publicada');
select pg_temp.ok((select situacao = 'pendente' from public.gestao_termos((select bruna from t_termo))), 'versão nova pede novo aceite');
reset role;
select pg_temp.falha($$delete from public.consentimentos$$, 'não pode ser alterado', 'histórico não é apagado');
select pg_temp.falha($$update public.termos set texto = 'x'$$, 'não pode ser alterado', 'termo publicado não muda');
delete from public.usuarios where nome = 'Dono Exemplo';
select pg_temp.ok((select count(*) = 2 from public.termos where publicado_por is null), 'excluir quem publicou não perde o termo');

-- -------------------------------------------- isolamento entre academias
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000004');
select pg_temp.ok((select count(*) from public.usuarios) = 1, 'admin de outra academia só vê a própria academia');
select pg_temp.ok((select count(*) from public.pulseiras) = 0, '...e nenhuma pulseira da SlimFit');
select pg_temp.ok((select count(*) from public.aulas) = 0, '...nem aulas');

-- Tela inicial da aluna numa consulta (D49): igual às funções separadas, e só com o que é dela.
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000001');
select pg_temp.ok((select j->'aula'->>'id' is not distinct from v.aula_id::text and j->>'estado' is not distinct from v.estado
    and j->'proxima'->>'id' is not distinct from v.proxima_id::text
    from public.aluna_inicio() j left join public.aula_da_vez((select id from public.salas order by criado_em limit 1)) v on true), 'início traz a aula da vez');
select pg_temp.ok((select j->'termo' = public.meu_termo() - 'texto' - 'resumo' from public.aluna_inicio() j), 'início traz o termo sem o texto');
select pg_temp.ok((select j->'ultima'->>'aula_id' is not distinct from (select aula_id::text from public.aluna_aulas(null, 1)) from public.aluna_inicio() j), 'início traz a última aula dela');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000004');
select pg_temp.ok((select j->>'sala' is null and j->>'aula' is null from public.aluna_inicio() j), 'início de outra academia vem vazio');

-- ------------------------------------------- perfil pela aluna (D51)
reset role;
select id as ana_id, academia_id as ana_ac from public.usuarios where auth_user_id = 'aaaaaaaa-0000-0000-0000-000000000001' \gset
update public.usuarios set nascimento = '1990-05-01', sexo = 'F' where id = :'ana_id';
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000001');
select public.aluna_salvar_perfil('  Ana   Paula Nova ', 165, 61.5, '2015-01-01', 'M');
select pg_temp.ok((select nome = 'Ana Paula Nova' and altura_cm = 165 and peso_kg = 61.5 from public.usuarios where id = :'ana_id'), 'aluna muda nome, altura e peso');
select pg_temp.ok((select nascimento = '1990-05-01' and sexo = 'F' from public.usuarios where id = :'ana_id'), 'nascimento e sexo já preenchidos não mudam pelo app');
select pg_temp.falha($$select public.aluna_salvar_perfil('A', 165, 60)$$, 'informe o seu nome', 'nome curto não passa');
select pg_temp.falha($$select public.aluna_salvar_perfil('Ana Paula', 20, 60)$$, 'altura_cm', 'altura absurda não passa');
update public.usuarios set peso_kg = 99, perfil = 'admin' where id = :'ana_id';
select pg_temp.ok((select peso_kg = 61.5 and perfil = 'aluna' from public.usuarios where id = :'ana_id'), 'escrita direta no cadastro continua fechada');
select public.aluna_trocar_foto(:'ana_ac' || '/' || :'ana_id' || '-123.jpg');
select pg_temp.ok((select foto_url is not null from public.usuarios where id = :'ana_id'), 'aluna troca a própria foto');
select pg_temp.falha(format($$select public.aluna_trocar_foto(%L)$$, :'ana_ac' || '/' || gen_random_uuid() || '-1.jpg'), 'foto inválida', 'não aponta para a foto de outra');
select pg_temp.falha(format($$select public.aluna_trocar_foto(%L)$$, :'ana_ac' || '/' || :'ana_id' || '-1.jpg/../x'), 'foto inválida', 'caminho estranho não passa');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003');
reset role;
update public.usuarios set treina = false where nome = 'Professora Exemplo';
set local role authenticated;
select pg_temp.falha($$select public.aluna_salvar_perfil('Prof', 165, 60)$$, 'só a aluna', 'equipe que não treina não usa a edição da aluna');
reset role;
update public.usuarios set treina = true where nome = 'Professora Exemplo';
set local role authenticated;
do $$ declare n text := (select nome from public.usuarios where id = app.usuario_atual_id()); begin
  perform public.aluna_salvar_perfil(n, 165, 60, '1990-01-01');
end $$;
select pg_temp.ok((select peso_kg = 60 and perfil = 'coach' from public.usuarios where id = app.usuario_atual_id()), 'professora que treina edita os próprios dados, sem mudar de perfil');

-- Dados que faltam (D54).
reset role;
update public.usuarios set peso_kg = null, sexo = null where id = :'ana_id';
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000001');
select pg_temp.ok(public.aluna_inicio()->'faltam' = '["peso", "sexo"]', 'a tela inicial diz o que falta');
select public.aluna_salvar_perfil('Ana Paula Nova', 165, 61.5, null, 'F');
select pg_temp.ok(public.aluna_inicio()->'faltam' = '[]', 'preenchido, nada falta');

-- ------------------------------------------------ entrar com Google (D52)
reset role;
insert into auth.users (id, email, email_confirmed_at) values
  ('cccccccc-0000-0000-0000-000000000001', 'igual@x.test', now()), ('cccccccc-0000-0000-0000-000000000002', 'nova@x.test', now()),
  ('cccccccc-0000-0000-0000-000000000003', 'equipe@x.test', now()), ('cccccccc-0000-0000-0000-000000000004', 'semgoogle@x.test', now()),
  ('cccccccc-0000-0000-0000-000000000005', 'antiga@x.test', now()), ('cccccccc-0000-0000-0000-000000000006', 'chata@x.test', now());
insert into auth.identities (user_id, provider, identity_data)
  select id, case when email like 'semgoogle%' then 'email' else 'google' end, jsonb_build_object('email', email) from auth.users where id::text like 'cccccccc%';
insert into public.usuarios (academia_id, perfil, nome, email) values
  (:'ana_ac', 'aluna', 'Igual Exemplo', 'igual@x.test'), (:'ana_ac', 'coach', 'Equipe Exemplo', 'equipe@x.test'),
  (:'ana_ac', 'aluna', 'Sem Google Exemplo', 'semgoogle@x.test');
insert into public.usuarios (academia_id, perfil, nome, email, peso_kg) values (:'ana_ac', 'aluna', 'Antiga Exemplo', null, 70);
set local role authenticated;
select pg_temp.como('cccccccc-0000-0000-0000-000000000001');
select pg_temp.ok(public.entrar_com_google() = 'ok', 'e-mail igual ao do cadastro entra direto');
select pg_temp.ok((select nome = 'Igual Exemplo' from public.usuarios where auth_user_id = 'cccccccc-0000-0000-0000-000000000001'), '...ligada ao cadastro certo');
select pg_temp.como('cccccccc-0000-0000-0000-000000000003');
select pg_temp.ok(public.entrar_com_google() = 'recepcao', 'equipe não ganha acesso pelo Google sozinha');
select pg_temp.ok((select count(*) = 0 from public.usuarios), '...e continua sem ver nada');
select pg_temp.como('cccccccc-0000-0000-0000-000000000004');
select pg_temp.ok(public.entrar_com_google() = 'recepcao', 'e-mail igual sem o Google não liga ao cadastro');
select pg_temp.como('cccccccc-0000-0000-0000-000000000002');
select pg_temp.ok(public.entrar_com_google() = 'sem_cadastro', 'sem cadastro, pode pedir');
select pg_temp.falha($$select public.pedir_acesso('Nova Exemplo', null)$$, 'nascimento', 'pedido exige nascimento');
select public.pedir_acesso('Nova Exemplo', '1995-03-02', 'F', 170, 65);
select public.pedir_acesso('Nova Exemplo', '1995-03-02', 'F', 170, 65);
select pg_temp.ok(public.entrar_com_google() = 'pendente', 'pedido fica pendente');
select pg_temp.ok((select count(*) = 0 from public.pedidos_acesso) and (select count(*) = 0 from public.aulas), 'pendente não vê pedidos nem aulas');
select pg_temp.falha($$insert into public.pedidos_acesso (academia_id, auth_user_id, email, nome) values (gen_random_uuid(), gen_random_uuid(), 'x', 'xx')$$, 'permission denied', 'pedido só pela função');
select pg_temp.falha($$select public.equipe_aprovar_pedido(gen_random_uuid())$$, 'não encontrado', 'quem pede não aprova');
select pg_temp.como('cccccccc-0000-0000-0000-000000000005');
select public.pedir_acesso('Antiga Exemplo', '1980-01-01', 'F', 160, 99);
select pg_temp.como('cccccccc-0000-0000-0000-000000000006');
select public.pedir_acesso('Chata Exemplo', '1980-01-01', 'F', 160, 99);
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000001');
select pg_temp.ok((select count(*) = 0 from public.pedidos_acesso), 'aluna não vê pedidos');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000004');
select pg_temp.ok((select count(*) = 0 from public.pedidos_acesso), 'outra academia não vê pedidos');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003');
select pg_temp.ok((select count(*) = 3 from public.pedidos_acesso), 'professora vê os pedidos, sem repetição');
select public.equipe_aprovar_pedido((select id from public.pedidos_acesso where email = 'nova@x.test'));
select pg_temp.ok((select perfil = 'aluna' and ativo and altura_cm = 170 and auth_user_id = 'cccccccc-0000-0000-0000-000000000002' from public.usuarios where email = 'nova@x.test'), 'aprovar cria a aluna já com acesso');
select pg_temp.falha($$select public.equipe_aprovar_pedido((select id from public.pedidos_acesso where email = 'antiga@x.test'), (select id from public.usuarios where email = 'nova@x.test'))$$, 'já tem acesso', 'não toma o cadastro de quem já tem login');
select pg_temp.falha($$select public.equipe_aprovar_pedido((select id from public.pedidos_acesso where email = 'antiga@x.test'), (select id from public.usuarios where email = 'equipe@x.test'))$$, 'não encontrada', 'não liga pedido a cadastro da equipe');
select public.equipe_aprovar_pedido((select id from public.pedidos_acesso where email = 'antiga@x.test'), (select id from public.usuarios where nome = 'Antiga Exemplo'));
select pg_temp.ok((select peso_kg = 70 and altura_cm = 160 and email = 'antiga@x.test' from public.usuarios where nome = 'Antiga Exemplo'), 'ligar a cadastro existente só completa o que falta');
select public.equipe_recusar_pedido((select id from public.pedidos_acesso where email = 'chata@x.test'));
select pg_temp.ok((select count(*) = 1 and bool_and(peso_kg is null and nascimento is null) from public.pedidos_acesso), 'recusar apaga os dados do pedido');
select pg_temp.como('cccccccc-0000-0000-0000-000000000006');
select public.pedir_acesso('Chata Exemplo', '1980-01-01');
select pg_temp.ok(public.entrar_com_google() = 'recusado', 'recusada não volta para a fila');
select pg_temp.como('cccccccc-0000-0000-0000-000000000002');
select pg_temp.ok(public.entrar_com_google() = 'ok', 'aprovada entra');
select pg_temp.ok((select j->'semana'->>'aulas' = '0' from public.aluna_inicio() j), 'semana zerada para quem não treinou');

-- ------------------------------------------------ ranking da aula (D57)
reset role;
create temp table t_rank on commit drop as select gen_random_uuid() as aula, gen_random_uuid() as ana, gen_random_uuid() as bia, gen_random_uuid() as cris, gen_random_uuid() as fora;
grant select on t_rank to authenticated;
insert into auth.users (id, email) select ana, 'r1@x.test' from t_rank union all select fora, 'r2@x.test' from t_rank;
insert into public.usuarios (id, academia_id, auth_user_id, perfil, nome, email, nascimento, foto_url)
  select ana, :'ana_ac'::uuid, ana, 'aluna'::public.perfil, 'Rita Exemplo', 'r1@x.test', '1990-01-01'::date, null from t_rank union all
  select bia, :'ana_ac'::uuid, null, 'aluna', 'Bia Maria Souza', 'bia-privado@x.test', '1990-01-01', 'x/bia.jpg' from t_rank union all
  select cris, :'ana_ac'::uuid, null, 'aluna', 'Cris Segredo', null, '1990-01-01', 'x/cris.jpg' from t_rank union all
  select fora, :'ana_ac'::uuid, fora, 'aluna', 'Fora Da Aula', 'r2@x.test', '1990-01-01', null from t_rank;
insert into public.aulas (id, academia_id, sala_id, tipo_aula_id, data, inicio_previsto, duracao_min, status, iniciada_em, finalizada_em)
  select r.aula, a.academia_id, a.sala_id, a.tipo_aula_id, current_date - 3, now() - interval '3 days', 50, 'finalizada', now() - interval '3 days', now() - interval '3 days' + interval '49 minutes'
    from t_rank r, public.aulas a where a.id = (select a from t_aulas);
set session_replication_role = replica;
insert into public.participacoes (academia_id, aula_id, usuario_id, pulseira_id, aula_status, pontos, calorias, min_ativos, posicao)
  select :'ana_ac', r.aula, x.u, (select id from public.pulseiras where academia_id = :'ana_ac' order by numero limit 1 offset x.n), 'finalizada', x.pts, x.kcal, 30, x.n
    from t_rank r cross join lateral (values (r.bia, 1, 90, 300), (r.ana, 2, 80, 400), (r.cris, 3, 70, 350)) x(u, n, pts, kcal);
insert into public.leituras_fc (academia_id, participacao_id, ts, bpm)
  select p.academia_id, p.id, now() - interval '3 days' + d.s * interval '1 second', d.bpm from public.participacoes p, t_rank r,
    (values (-20, 99), (0, 100), (5, 110), (10, 150), (3600, 200)) d(s, bpm) where p.aula_id = r.aula and p.usuario_id in (r.ana, r.bia);
insert into public.consentimentos (academia_id, usuario_id, acao, origem) select :'ana_ac', cris, 'revogado', 'equipe' from t_rank;
set session_replication_role = origin;
set local role authenticated;
select pg_temp.como((select ana from t_rank));
select pg_temp.ok((select j->'curva' = '[[0,110],[10,150]]' and j->>'media' = '120' and j->>'segundos' = '2940' from public.aluna_aula_detalhe((select aula from t_rank)) j), 'curva só dela, dentro da aula');
select pg_temp.ok((select j->'ranking' @> '[{"nome":"Bia S.","foto":"x/bia.jpg","pontos":90,"calorias":300,"pos_pontos":1,"pos_calorias":3,"eu":false},{"nome":"Rita E.","eu":true,"pos_pontos":2,"pos_calorias":1}]'
  and jsonb_array_length(j->'ranking') = 3 from public.aluna_aula_detalhe((select aula from t_rank)) j), 'ranking da turma por pontos e calorias');
select pg_temp.ok((select j->'ranking'->2 = '{"eu":false,"nome":null,"foto":null,"pontos":null,"calorias":null,"pos_pontos":3,"pos_calorias":2}' from public.aluna_aula_detalhe((select aula from t_rank)) j), 'quem retirou a autorização não é identificada');
select pg_temp.ok((select j::text !~ 'Souza|privado|1990|Segredo' from public.aluna_aula_detalhe((select aula from t_rank)) j), 'nada do cadastro das colegas');
select pg_temp.ok((select count(*) = 1 from public.participacoes where aula_id = (select aula from t_rank)), '...e a tabela continua fechada para ela');
select pg_temp.ok((select jsonb_array_length(j->'ultimas') = 1 and j->'ultimas'->0->>'turma' = '3' from public.aluna_inicio() j), 'início traz as últimas aulas terminadas');
select pg_temp.como((select fora from t_rank));
select pg_temp.ok(public.aluna_aula_detalhe((select aula from t_rank)) is null, 'quem não fez a aula não vê o ranking');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000004');
select pg_temp.ok(public.aluna_aula_detalhe((select aula from t_rank)) is null, 'outra academia também não');

-- ------------------------------------------------ exclusão automática (D55)
reset role;
insert into public.usuarios (academia_id, perfil, nome, email, peso_kg) values
  (:'ana_ac', 'aluna', 'Saiu Sem Termo', 'saiu1@x.test', 60), (:'ana_ac', 'aluna', 'Saiu Com Termo', 'saiu2@x.test', 60),
  (:'ana_ac', 'aluna', 'Saiu Ontem', 'saiu3@x.test', 60), (:'ana_ac', 'aluna', 'Em Aula Exemplo', 'saiu4@x.test', 60);
insert into auth.users (id, email) values ('cccccccc-0000-0000-0000-000000000007', 'saiu2@x.test');
update public.usuarios set auth_user_id = 'cccccccc-0000-0000-0000-000000000007' where nome = 'Saiu Com Termo';
insert into public.consentimentos (academia_id, usuario_id, termo_id, acao, origem)
  select :'ana_ac', u.id, (select id from public.termos where academia_id = :'ana_ac' limit 1), 'aceito', 'app' from public.usuarios u where u.nome = 'Saiu Com Termo';
set session_replication_role = replica; -- participações prontas, sem as regras de vinculação
insert into public.participacoes (academia_id, aula_id, usuario_id, pulseira_id, aula_status)
  select :'ana_ac', (select a from t_aulas), u.id, p.id, case when u.nome like 'Em Aula%' then 'em_andamento' else 'finalizada' end::public.status_aula
    from (select id, nome, row_number() over (order by nome) n from public.usuarios where nome like 'Saiu%Termo' or nome like 'Em Aula%') u
    join (select id, row_number() over (order by numero desc) n from public.pulseiras where academia_id = :'ana_ac'
            and id not in (select pulseira_id from public.participacoes where aula_id = (select a from t_aulas))) p using (n);
insert into public.leituras_fc (academia_id, participacao_id, ts, bpm)
  select academia_id, id, now(), 120 from public.participacoes where usuario_id = (select id from public.usuarios where nome = 'Saiu Com Termo');
set session_replication_role = origin;
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003');
select pg_temp.ok((select bool_and(inativa_desde is null) from public.usuarios where ativo), 'cadastro ativo não conta prazo');
update public.usuarios set ativo = false, inativa_desde = '2020-01-01' where nome like 'Saiu %' or nome like 'Em Aula%';
select pg_temp.ok((select bool_and(inativa_desde = now()) from public.usuarios where nome like 'Saiu %'), 'desativar começa a contar, e a data não se edita');
update public.usuarios set ativo = true where nome = 'Saiu Ontem';
select pg_temp.ok((select inativa_desde is null from public.usuarios where nome = 'Saiu Ontem'), 'reativar cancela');
update public.usuarios set ativo = false where nome = 'Saiu Ontem';
select pg_temp.falha($$select public.admin_apagar_aluna((select id from public.usuarios where nome = 'Saiu Ontem'))$$, 'não encontrada', 'professora não apaga antes do prazo');
select pg_temp.falha($$select public.servico_exclusoes()$$, 'permission denied', 'rotina só pelo servidor');
select pg_temp.falha($$select count(*) from public.exclusoes_restos$$, 'permission denied', 'restos só pelo servidor');
reset role;
set local role service_role;
select pg_temp.ok(public.servico_exclusoes() = '{"apagadas": 0, "falhas": 0, "pedidos": 0}', 'antes do prazo, nada é apagado');
reset role;
alter table public.usuarios disable trigger usuarios_marcar_inativa;
update public.usuarios set inativa_desde = now() - interval '30 days' where nome in ('Saiu Sem Termo', 'Saiu Com Termo', 'Em Aula Exemplo');
update public.usuarios set inativa_desde = now() - interval '29 days 23 hours' where nome = 'Saiu Ontem';
alter table public.usuarios enable trigger usuarios_marcar_inativa;
update public.pedidos_acesso set recusado_em = now() - interval '31 days' where recusado_em is not null;
create temp table t_antes on commit drop as select count(*) n from public.usuarios;
set local role service_role;
select pg_temp.ok(public.servico_exclusoes() = '{"apagadas": 2, "falhas": 1, "pedidos": 1}', 'no prazo, apaga as duas; quem está em aula espera');
select pg_temp.ok((select count(*) = 3 and count(auth_user_id) = 2 and count(usuario_id) = 2 from public.exclusoes_restos), 'fotos e logins na lista do servidor');
reset role;
select pg_temp.ok((select count(*) = (select n - 2 from t_antes) from public.usuarios), 'só os dois cadastros sumiram');
select pg_temp.ok(not exists (select 1 from public.usuarios where nome = 'Saiu Sem Termo'), 'sem termo aceito, some por completo');
select pg_temp.ok(not exists (select 1 from public.usuarios where nome = 'Saiu Com Termo')
  and not exists (select 1 from public.consentimentos c where not exists (select 1 from public.usuarios u where u.id = c.usuario_id))
  and not exists (select 1 from public.leituras_fc l where l.bpm = 120 and l.ts = now()), 'com termo aceito também: nome, termo e batimentos');
select pg_temp.ok((select count(*) = 1 from public.usuarios where nome = 'Saiu Ontem' and email is not null), '29 dias ainda não apaga');
set local role service_role;
select pg_temp.ok(public.servico_exclusoes() = '{"apagadas": 0, "falhas": 1, "pedidos": 0}', 'rodar de novo não repete');
reset role;
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000005');
select pg_temp.falha($$select public.admin_apagar_aluna((select id from public.usuarios where auth_user_id = 'aaaaaaaa-0000-0000-0000-000000000001'))$$, 'inativo', 'aluna ativa não é apagada');
select pg_temp.falha($$select public.admin_apagar_aluna((select id from public.usuarios where auth_user_id = 'aaaaaaaa-0000-0000-0000-000000000003'))$$, 'inativo', 'equipe não é apagada');
select public.admin_apagar_aluna((select id from public.usuarios where nome = 'Saiu Ontem'));
select pg_temp.ok(not exists (select 1 from public.usuarios where nome = 'Saiu Ontem'), 'admin apaga antes do prazo');

-- Link de acesso com confirmação (D61).
reset role;
update public.usuarios set email = 'link@exemplo.test', nascimento = '1990-05-10', celular = '62988887777', ativo = true where nome = 'Bruna Lima Exemplo';
select pg_temp.falha($$update public.usuarios set celular = '(62) 98888' where nome = 'Bruna Lima Exemplo'$$, 'celular', 'celular só com DDD e dígitos');
set local role service_role;
insert into public.links_acesso (usuario_id, codigo_hash) select id, 'h1' from public.usuarios where nome = 'Bruna Lima Exemplo';
select pg_temp.ok(public.servico_conferir_link('h1') = '{"situacao": "valido"}', 'abrir a página não gasta tentativa nem diz de quem é');
select pg_temp.ok(public.servico_conferir_link('outro') = '{"situacao": "invalido"}', 'código desconhecido');
select pg_temp.ok(public.servico_conferir_link('h1', '1990-05-10', '0000') = '{"situacao": "errado", "restam": 4}', 'só o nascimento certo não entra');
select pg_temp.ok(public.servico_conferir_link('h1', '1990-05-11', '7777') = '{"situacao": "errado", "restam": 3}', 'só o celular certo não entra');
select pg_temp.ok(public.servico_conferir_link('h1', '1990-05-10', null) = '{"situacao": "errado", "restam": 2}', 'faltando um dado, não entra');
select pg_temp.ok(public.servico_conferir_link('h1', '1990-05-10', '7777') ->> 'email' = 'link@exemplo.test', 'com os dois certos, entra');
select public.servico_conferir_link('h1', '1990-05-11', '7777');
select pg_temp.ok(public.servico_conferir_link('h1', '1990-05-11', '7777') = '{"situacao": "bloqueado"}', 'quinto erro bloqueia');
select pg_temp.ok(public.servico_conferir_link('h1', '1990-05-10', '7777') = '{"situacao": "bloqueado"}', 'bloqueado, nem com os dados certos');
update public.links_acesso set codigo_hash = 'h2', erros = 0 where codigo_hash = 'h1';
select pg_temp.ok(public.servico_conferir_link('h1') = '{"situacao": "invalido"}' and public.servico_conferir_link('h2') = '{"situacao": "valido"}', 'link novo cancela o anterior');
update public.links_acesso set expira_em = now() where codigo_hash = 'h2';
select pg_temp.ok(public.servico_conferir_link('h2', '1990-05-10', '7777') = '{"situacao": "invalido"}', 'vencido não entra');
reset role;
update public.links_acesso set expira_em = now() + interval '1 hour' where codigo_hash = 'h2';
update public.usuarios set celular = null where nome = 'Bruna Lima Exemplo';
set local role service_role;
select pg_temp.ok(public.servico_conferir_link('h2', '1990-05-10', '7777') ->> 'situacao' = 'errado', 'sem celular no cadastro, não entra');
reset role;
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000005');
select pg_temp.falha('select * from public.links_acesso', 'permission denied', 'nem o admin lê os links');
select pg_temp.falha($$select public.servico_conferir_link('h2')$$, 'permission denied', 'só o servidor confere');

-- --------------------------------------- TV espelho (D64)
reset role;
create temp table t_esp on commit drop as select '00000000-0000-0000-0000-0000000e5001'::uuid as id;
grant select on t_esp to authenticated;
insert into public.receptores (id, academia_id, sala_id, tipo, nome, modo)
  select (select id from t_esp), academia_id, sala_id, 'ble', 'TV espelho', 'espelho' from public.receptores where id = (select id from t_rec);
select pg_temp.falha($$insert into public.receptores (academia_id, sala_id, tipo, nome)
  select academia_id, sala_id, 'ble', 'Outra principal' from public.receptores where id = (select id from t_rec)$$,
  'receptores_uma_principal', 'uma TV principal por sala');
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000005');
select pg_temp.ok(not public.tv_espelho_publicar((select id from t_rec), '{"v":1}'), 'sem espelho ligada, avisa que não há');
select pg_temp.ok(public.tv_espelho_ler((select id from t_esp)) is null, '...e não guarda o retrato');
select public.tv_sinal((select id from t_esp), '0.11.0');
select pg_temp.ok(public.tv_espelho_publicar((select id from t_rec), '{"v":1}'), 'espelho ligada: publica');
select pg_temp.ok(public.tv_espelho_publicar((select id from t_rec), '{"v":2}'), '...e o seguinte substitui');
select pg_temp.ok((select (j ->> 'idade_ms')::int >= 0 and j -> 'dados' = '{"v":2}' from (select public.tv_espelho_ler((select id from t_esp)) j) x),
  'espelho lê o retrato mais recente');
select pg_temp.falha($$select public.tv_espelho_publicar((select id from t_esp), '{"v":3}')$$, 'só a TV principal', 'espelho não publica');
select pg_temp.falha('select * from public.espelhos', 'permission denied', 'ninguém lê a tabela direto');
reset role;
update public.espelhos set atualizado_em = now() - interval '11 minutes';
set local role authenticated;
select pg_temp.ok(public.tv_espelho_ler((select id from t_esp)) is null, 'retrato velho não aparece');
reset role;
select pg_temp.ok((select count(*) from public.espelhos) = 0, '...e é apagado');
set local role authenticated;
select public.tv_espelho_publicar((select id from t_rec), '{"v":4}');
select pg_temp.ok(public.tv_espelho_publicar((select id from t_rec)), 'fim da aula: publica vazio');
select pg_temp.ok(public.tv_espelho_ler((select id from t_esp)) is null, '...e o retrato some');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000001');
select pg_temp.falha($$select public.tv_espelho_ler((select id from t_esp))$$, 'receptor não encontrado', 'aluna não lê o retrato');
select pg_temp.falha($$select public.tv_espelho_publicar((select id from t_rec), '{"v":5}')$$, 'receptor não encontrado', 'aluna não publica');

-- --------------------------------------- sensor próprio (D66)
reset role;
create temp table t_livre on commit drop as select a.id from public.aulas a
  where a.academia_id = '00000000-0000-0000-0000-00000000a001' and a.status = 'agendada' and a.inicio_previsto > now() + interval '3 days'
    and not exists (select 1 from public.participacoes x where x.aula_id = a.id) order by a.inicio_previsto limit 1;
grant select on t_livre to authenticated;
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000005'); -- TV
select public.tv_sinal((select id from t_rec), '0.12.0', '[{"ble_id":"c4:8a:1f:00:00:50","nome":"HW9","rssi":-50},
  {"ble_id":"a0:9e:1a:8b:2a:1c","nome":"Polar H10 8B2A1C","rssi":-61},{"ble_id":"a0:9e:1a:8b:2a:1d","nome":"HRM","rssi":-70},{"ble_id":"a0:9e:1a:8b:2a:1e"}]');
select pg_temp.falha('select * from public.sensores_vistos', 'permission denied', 'ninguém lê os sensores vistos direto');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000001'); -- Ana
select pg_temp.ok((select j -> 'meu' = 'null' and (j ->> 'tv_ligada')::boolean and jsonb_array_length(j -> 'perto') = 2
    and j -> 'perto' -> 0 ->> 'nome' = 'Polar H10 8B2A1C' and j -> 'perto' -> 0 ->> 'fim' = '2A1C' from (select public.aluna_sensor() j) x),
  'Ana vê os sensores com nome que ninguém cadastrou, o mais perto primeiro');
create temp table t_perto on commit drop as select x ->> 'nome' as nome, (x ->> 'id')::uuid as id from jsonb_array_elements(public.aluna_sensor() -> 'perto') x;
select pg_temp.ok(public.aluna_escolher_sensor((select id from t_perto where nome like 'Polar%')) = 100, 'o primeiro sensor próprio é o 100');
select pg_temp.falha($$select public.aluna_escolher_sensor((select id from t_perto where nome like 'Polar%'))$$, 'não está mais ouvindo', 'sensor escolhido sai da lista');
select pg_temp.ok((select j -> 'meu' ->> 'numero' = '100' and jsonb_array_length(j -> 'perto') = 1 from (select public.aluna_sensor() j) x), 'aparece como o dela');
select pg_temp.ok((select propria and estado = 'livre' from public.pulseiras_da_aula((select id from t_livre)) where numero = 100), 'entra na grade dela');
select pg_temp.ok((select numero = 100 from public.pulseiras where dona_id is not null), 'Ana lê o próprio');
select pg_temp.falha($$select public.equipe_dar_sensor(app.usuario_atual_id(), 'A0:9E:1A:8B:2A:1D')$$, 'não encontrada', 'aluna não usa a função da equipe');
select pg_temp.falha($$select app.dar_sensor(app.usuario_atual_id(), 'A0:9E:1A:8B:2A:1D', 'x')$$, 'permission denied', '...nem a interna');

select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000002'); -- Bruna
select pg_temp.ok(not exists (select 1 from public.pulseiras where numero = 100)
  and not exists (select 1 from public.pulseiras_da_aula((select id from t_livre)) where numero = 100), 'Bruna não vê o sensor da Ana');
select pg_temp.ok(public.aluna_escolher_sensor((select id from t_perto where nome = 'HRM')) = 101, 'Bruna fica com o 101');

select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003'); -- professora
select pg_temp.falha($$select public.equipe_vincular((select id from t_livre), pg_temp.al('Bruna Lima Exemplo'), (select id from public.pulseiras where numero = 100))$$,
  'é de outra aluna', 'ninguém entra na aula com o sensor de outra');
select public.equipe_registrar_termo(pg_temp.al('Ana Paula Exemplo'), true, 'papel');
select pg_temp.ok((select count(*) from public.equipe_vincular((select id from t_livre), pg_temp.al('Ana Paula Exemplo'), (select id from public.pulseiras where numero = 100))) = 1,
  'Ana entra na aula com o dela');
select pg_temp.falha($$select public.equipe_dar_sensor(pg_temp.al('Carla Souza Exemplo'), 'A0:9E:1A:8B:2A:1C')$$, 'já é o número 100', 'sensor de uma não vai para outra');
select pg_temp.ok(public.equipe_dar_sensor(pg_temp.al('Ana Paula Exemplo'), 'a0:9e:1a:8b:2a:99', 'H10') = 100, 'trocar de sensor mantém o número');
select pg_temp.ok((select ble_id = 'A0:9E:1A:8B:2A:99' and dona_nome like 'Ana%' from public.pulseiras_resumo where numero = 100), 'gestão vê de quem é');

select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000001');
select pg_temp.falha('select public.aluna_tirar_sensor()', 'está numa aula', 'não tira com aula marcada');
reset role;
update public.aulas set status = 'finalizada', iniciada_em = now(), finalizada_em = now() where id = (select id from t_livre);
set local role authenticated;
select pg_temp.ok(public.aluna_tirar_sensor(), 'depois da aula tira');
select pg_temp.ok((select public.aluna_sensor() -> 'meu') = 'null', '...e fica sem sensor');
select pg_temp.ok(not exists (select 1 from public.pulseiras_da_aula((select b from t_aulas)) where propria), '...e fora da grade');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003');
select pg_temp.ok(public.equipe_dar_sensor(pg_temp.al('Ana Paula Exemplo'), 'A0:9E:1A:8B:2A:1C') = 100, 'com histórico, o número continua dela');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000002');
select pg_temp.ok(public.aluna_tirar_sensor(), 'Bruna tira');
reset role;
select pg_temp.ok(not exists (select 1 from public.pulseiras where numero = 101), 'sem histórico, o número some');
update public.aulas set status = 'finalizada', finalizada_em = now() where status = 'em_andamento';
update public.usuarios set ativo = false where id = pg_temp.al('Ana Paula Exemplo');
select app.apagar_aluna(pg_temp.al('Ana Paula Exemplo'), null);
select pg_temp.ok(not exists (select 1 from public.pulseiras where numero = 100), 'dados apagados: o sensor vai junto');
set local role authenticated;

-- ------------------------------------------------------------ TV sem internet (D72) e sinal (D73)
reset role;
create temp table t_off on commit drop as select gen_random_uuid() as aula, gen_random_uuid() as p1, gen_random_uuid() as p2,
  (select id from public.salas limit 1) as sala, (select id from public.tipos_aula limit 1) as tipo, now() - interval '30 hours' as inicio;
grant select on t_off to authenticated;
create or replace function pg_temp.pul(n integer) returns uuid language sql security definer as $$ select id from public.pulseiras where numero = n and arquivada_em is null $$;
update public.pulseiras set status = 'ativa' where numero in (43, 44, 46);
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000005'); -- TV
select pg_temp.ok((select jsonb_array_length(c -> 'alunas') > 0 and jsonb_array_length(c -> 'pulseiras') > 0 and jsonb_array_length(c -> 'tipos') > 0
    and c -> 'alunas' -> 0 ? 'liberada' from (select public.tv_copia((select sala from t_off)) c) x), 'a TV leva alunas, pulseiras e tipos');
select public.tv_criar_aula_avulsa(sala, tipo, 50, aula, inicio) from t_off;
select pg_temp.ok((select count(*) from (select public.tv_criar_aula_avulsa(sala, tipo, 50, aula, inicio) from t_off) x) = 1
  and (select count(*) from public.aulas where id = (select aula from t_off)) = 1, 'avulsa feita ontem sem internet entra uma vez só');
select public.equipe_registrar_termo(pg_temp.al('Bruna Lima Exemplo'), true, 'papel');
select public.equipe_registrar_termo(pg_temp.al('Carla Souza Exemplo'), true, 'papel');
-- Bruna tinha reservado a 44 pelo celular e a Carla a 43; na sala, a Bruna usou a 43.
reset role;
insert into public.participacoes (academia_id, aula_id, usuario_id, pulseira_id)
  select a.academia_id, a.id, x.u, x.p from public.aulas a, (values (pg_temp.al('Bruna Lima Exemplo'), pg_temp.pul(44)), (pg_temp.al('Carla Souza Exemplo'), pg_temp.pul(43))) x(u, p)
   where a.id = (select aula from t_off);
set local role authenticated;
select pg_temp.ok(public.tv_vincular(p1, aula, pg_temp.al('Bruna Lima Exemplo'), pg_temp.pul(43)) = p1, 'a participação assume o id da TV') from t_off;
select pg_temp.ok((select count(*) = 1 and min(x.id::text) = (select p1::text from t_off) from public.participacoes x where aula_id = (select aula from t_off)), '...e a reserva da Carla sai');
select public.tv_vincular(p1, aula, pg_temp.al('Bruna Lima Exemplo'), pg_temp.pul(43)) from t_off;
select public.tv_iniciar_aula(aula, inicio) from t_off;
insert into public.leituras_fc (participacao_id, ts, bpm) select p1, inicio + interval '5 seconds', 130 from t_off;
select pg_temp.falha($$select public.tv_vincular(p2, aula, pg_temp.al('Carla Souza Exemplo'), pg_temp.pul(43)) from t_off$$, 'já está com outra', 'quem já treinou com a pulseira não sai');
select public.tv_vincular(p2, aula, pg_temp.al('Carla Souza Exemplo'), pg_temp.pul(44)) from t_off;
select public.tv_vincular(gen_random_uuid(), aula, pg_temp.al('Bruna Lima Exemplo'), pg_temp.pul(46)) from t_off;
select pg_temp.ok((select count(*) = 1 from public.leituras_fc l join public.participacoes x on x.id = l.participacao_id
    where x.aula_id = (select aula from t_off) and x.usuario_id = pg_temp.al('Bruna Lima Exemplo')), 'mudou o id: os batimentos vão junto');
select public.tv_finalizar_aula(aula, inicio + interval '50 minutes', jsonb_build_array(jsonb_build_object('participacao_id', p2, 'pontos', 10, 'calorias', 100,
  'min_alvo', 5, 'min_ativos', 20, 'sinal', '{"com":2700,"sem":300,"est":60,"quedas":4,"rssi":-81}'::jsonb))) from t_off;
select pg_temp.ok((select status = 'finalizada' and finalizada_em < now() - interval '28 hours' from public.aulas where id = (select aula from t_off)), 'o horário é o da sala, não o do envio');
select pg_temp.ok((select com_s = 2700 and sem_s = 300 and quedas = 4 and rssi = -81 from public.gestao_sinal_pulseiras(30) where pulseira_id = pg_temp.pul(44)), 'sinal da pulseira 44');
select pg_temp.falha($$select public.tv_vincular(gen_random_uuid(), aula, pg_temp.al('Carla Souza Exemplo'), pg_temp.pul(46)) from t_off$$, 'já terminou', 'depois do fim não muda');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000002'); -- Bruna
select pg_temp.falha($$select public.tv_copia((select sala from t_off))$$, 'não encontrada', 'aluna não leva a cópia');
select pg_temp.falha($$select public.tv_vincular(gen_random_uuid(), aula, pg_temp.al('Bruna Lima Exemplo'), pg_temp.pul(46)) from t_off$$, 'não encontrada', 'aluna não usa o vínculo da TV');
select pg_temp.ok((select count(*) from public.gestao_sinal_pulseiras(30)) = 0, 'aluna não vê o sinal das pulseiras');

-- ------------------------------------------------------------ rodada de testes (D74 a D77)
-- Permissões da professora pela API.
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003'); -- professora
select pg_temp.falha($$update public.pulseiras set numero = 77 where id = pg_temp.pul(43)$$, 'só o admin muda', 'professora não renumera pulseira');
select pg_temp.falha($$update public.pulseiras set arquivada_em = now() where id = pg_temp.pul(43)$$, 'só o admin muda', '...nem arquiva');
update public.pulseiras set ble_id = 'A0:9E:1A:00:00:43' where id = pg_temp.pul(43);
select pg_temp.ok((select ble_id = 'A0:9E:1A:00:00:43' from public.pulseiras where id = pg_temp.pul(43)), 'a TV continua gravando o sensor');
select pg_temp.falha($$delete from public.participacoes where aula_id = (select aula from t_off)$$, 'só o admin apaga', 'professora não apaga participação de aula finalizada');
update public.usuarios set email = 'invasora@exemplo.test' where perfil = 'admin';
select pg_temp.ok(not exists (select 1 from public.usuarios where email = 'invasora@exemplo.test'), 'professora não muda o admin (sem erro: a gestão precisa conferir)');

-- Fim da aula: nada se perde.
reset role;
update public.aulas set status = 'finalizada', finalizada_em = greatest(now(), iniciada_em) where status = 'em_andamento';
create temp table t_fim on commit drop as select gen_random_uuid() as velha, gen_random_uuid() as nova, gen_random_uuid() as p1, gen_random_uuid() as p2,
  (select sala from t_off) as sala, (select tipo from t_off) as tipo;
grant select on t_fim to authenticated;
insert into public.aulas (id, academia_id, sala_id, tipo_aula_id, data, inicio_previsto, duracao_min, status, iniciada_em)
  select velha, '00000000-0000-0000-0000-00000000a001', sala, tipo, (now() - interval '20 hours')::date, now() - interval '20 hours', 50, 'em_andamento', now() - interval '20 hours' from t_fim;
set local role authenticated;
select pg_temp.ok(app.horario_da_tv(now() + interval '40 minutes') = now(), 'relógio da TV adiantado: vale a hora do banco');
select public.tv_criar_aula_avulsa(sala, tipo, 50, nova, now() - interval '2 minutes') from t_fim;
select public.tv_vincular(p1, nova, pg_temp.al('Bruna Lima Exemplo'), pg_temp.pul(43)) from t_fim;
select public.tv_vincular(p2, nova, pg_temp.al('Carla Souza Exemplo'), pg_temp.pul(44)) from t_fim;
select pg_temp.ok((select status = 'em_andamento' from public.tv_iniciar_aula((select nova from t_fim), now())), 'a aula esquecida de ontem não impede a de hoje');
select pg_temp.ok((select status = 'finalizada' and finalizada_em < now() - interval '19 hours' from public.aulas where id = (select velha from t_fim)), '...ela fecha no fim previsto');
-- Início que não chegou, e Bruna que refez o vínculo pelo celular (outro id).
reset role;
update public.aulas set status = 'agendada', iniciada_em = null where id = (select nova from t_fim);
delete from public.participacoes where id = (select p1 from t_fim);
insert into public.participacoes (academia_id, aula_id, usuario_id, pulseira_id)
  select '00000000-0000-0000-0000-00000000a001', nova, pg_temp.al('Bruna Lima Exemplo'), pg_temp.pul(46) from t_fim;
set local role authenticated;
select pg_temp.ok((select status = 'finalizada' and iniciada_em is not null from public.tv_finalizar_aula((select nova from t_fim), now(), (select jsonb_build_array(
    jsonb_build_object('participacao_id', p1, 'usuario_id', pg_temp.al('Bruna Lima Exemplo'), 'pontos', 30, 'calorias', 200, 'min_zona', null, 'min_alvo', 5, 'min_ativos', 20),
    jsonb_build_object('participacao_id', p2, 'usuario_id', pg_temp.al('Carla Souza Exemplo'), 'pontos', 0, 'calorias', 0, 'min_alvo', 0, 'min_ativos', 0)) from t_fim))), 'finaliza mesmo sem o início');
select pg_temp.ok((select pontos = 30 from public.participacoes where aula_id = (select nova from t_fim) and usuario_id = pg_temp.al('Bruna Lima Exemplo')),
  'o resultado vai para a aluna, mesmo com outro id de participação');

-- Presença: Carla estava na lista e não teve batimentos.
select pg_temp.ok((select app.fez_aula(x) from public.participacoes x where x.aula_id = (select nova from t_fim) and usuario_id = pg_temp.al('Bruna Lima Exemplo'))
  and not (select app.fez_aula(x) from public.participacoes x where x.id = (select p2 from t_fim)), 'sem batimentos não conta como aula feita');
select pg_temp.ok((select valor from public.gestao_ranking('aulas', 'sempre', 50) where usuario_id = pg_temp.al('Carla Souza Exemplo'))
  is not distinct from (select nullif(count(*), 0)::numeric from public.participacoes x where x.usuario_id = pg_temp.al('Carla Souza Exemplo') and x.aula_status = 'finalizada' and app.fez_aula(x)),
  '...nem no ranking de aulas');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000002'); -- Bruna
select pg_temp.ok((select turma = 1 and posicao = 1 from public.aluna_aulas((select nova from t_fim))), '...nem no tamanho da turma');
select pg_temp.ok(jsonb_array_length(public.aluna_aula_detalhe((select nova from t_fim)) -> 'ranking') = 1, '...nem no ranking da turma');

-- Termo retirado no meio da aula.
reset role;
create temp table t_meio on commit drop as select gen_random_uuid() as aula, gen_random_uuid() as p1;
grant select on t_meio to authenticated;
update public.usuarios set nascimento = '1990-01-01' where id = pg_temp.al('Bruna Lima Exemplo');
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000005');
select public.tv_criar_aula_avulsa(sala, tipo, 50, aula, now() - interval '1 minute') from t_fim, t_meio;
select public.tv_vincular(p1, aula, pg_temp.al('Bruna Lima Exemplo'), pg_temp.pul(43)) from t_meio;
select public.tv_iniciar_aula(aula, now()) from t_meio;
select public.equipe_registrar_termo(pg_temp.al('Bruna Lima Exemplo'), false);
select pg_temp.falha($$select public.tv_vincular(p1, aula, pg_temp.al('Bruna Lima Exemplo'), pg_temp.pul(46)) from t_meio$$, 'termo revogado', 'retirou no meio: não troca de pulseira');
select public.tv_finalizar_aula(aula, now(), jsonb_build_array(jsonb_build_object('participacao_id', p1, 'pontos', 150, 'calorias', 400, 'min_alvo', 5, 'min_ativos', 50))) from t_meio;
select pg_temp.ok((select pontos = 0 and calorias = 0 from public.participacoes where id = (select p1 from t_meio)), '...e os totais não são gravados');

-- Pedido de exclusão, nova autorização e menor de idade.
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000002'); -- Bruna
select public.pedir_exclusao_dados();
select public.aceitar_termo((select max(versao) from public.termos));
reset role;
select pg_temp.ok(app.exclusao_pendente(pg_temp.al('Bruna Lima Exemplo')) is null, 'autorizar de novo desfaz o pedido de exclusão');
select pg_temp.ok(app.termo_situacao(pg_temp.al('Bruna Lima Exemplo')) = 'aceito', 'maior de idade: aceite pelo app vale');
update public.usuarios set nascimento = (now() - interval '15 years')::date where id = pg_temp.al('Bruna Lima Exemplo');
select pg_temp.ok(app.termo_situacao(pg_temp.al('Bruna Lima Exemplo')) = 'pendente', 'menor que aceitou antes de informar o nascimento: não vale');
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000005');
select public.equipe_registrar_termo(pg_temp.al('Bruna Lima Exemplo'), true, 'Responsável Exemplo');
reset role;
select pg_temp.ok(app.termo_situacao(pg_temp.al('Bruna Lima Exemplo')) = 'aceito', '...com o papel do responsável, vale');
select pg_temp.ok(not app.nascimento_valido((now() - interval '7 months')::date) and app.nascimento_valido('1990-05-10'), 'nascimento com o ano atual é recusado');
set local role authenticated;
select public.equipe_dar_sensor(pg_temp.al('Bruna Lima Exemplo'), 'A0:9E:1A:00:00:77');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000002');
select public.pedir_exclusao_dados();
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000005');
select public.admin_apagar_dados(pg_temp.al('Bruna Lima Exemplo'));
select pg_temp.ok(not exists (select 1 from public.pulseiras where dona_id = pg_temp.al('Bruna Lima Exemplo')), 'exclusão a pedido leva o sensor próprio');

-- Horário salvo muda as aulas no lugar.
reset role;
create temp table t_gr on commit drop as select gen_random_uuid() as id, gen_random_uuid() as hoje, gen_random_uuid() as com_aluna, gen_random_uuid() as amanha,
  (now() at time zone 'America/Sao_Paulo')::date as d;
grant select on t_gr to authenticated;
insert into public.grades (id, academia_id, tipo_aula_id, sala_id, dias_semana, hora_inicio, duracao_min, vagas)
  select t_gr.id, '00000000-0000-0000-0000-00000000a001', tipo, sala, '{0,1,2,3,4,5,6}', '00:00', 50, 9 from t_gr, t_fim;
insert into public.aulas (id, academia_id, grade_id, sala_id, tipo_aula_id, data, inicio_previsto, duracao_min)
  select x.id, '00000000-0000-0000-0000-00000000a001', t_gr.id, sala, tipo, x.dia, (x.dia + time '00:00') at time zone 'America/Sao_Paulo', 50
    from t_gr, t_fim, lateral (values (hoje, d), (amanha, d + 1), (com_aluna, d + 2)) x(id, dia);
insert into public.participacoes (academia_id, aula_id, usuario_id, pulseira_id)
  select '00000000-0000-0000-0000-00000000a001', com_aluna, pg_temp.al('Carla Souza Exemplo'), pg_temp.pul(44) from t_gr;
update public.grades set hora_inicio = '23:59' where id = (select id from t_gr);
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003');
select pg_temp.falha($$select public.gestao_aplicar_horario((select id from t_gr))$$, 'não encontrado', 'professora não aplica horário');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000005');
select public.gestao_aplicar_horario((select id from t_gr));
select pg_temp.ok((select bool_and((inicio_previsto at time zone 'America/Sao_Paulo')::time = '23:59') and count(*) = 2 from public.aulas where id in (select hoje from t_gr union select amanha from t_gr)),
  'a de hoje que não aconteceu e a de amanhã mudam, com o mesmo id');
select pg_temp.ok((select (inicio_previsto at time zone 'America/Sao_Paulo')::time = '00:00' from public.aulas where id = (select com_aluna from t_gr)), '...a que tem aluna fica');
update public.grades set ativa = false where id = (select id from t_gr);
select public.gestao_aplicar_horario((select id from t_gr));
select pg_temp.ok((select count(*) = 1 from public.aulas where grade_id = (select id from t_gr) and inicio_previsto > now()), 'desativado: só fica a que tem aluna');

-- Pulseira excluída não fica reservada.
select pg_temp.ok(exists (select 1 from public.participacoes where pulseira_id = pg_temp.pul(44) and aula_status = 'agendada'), 'a 44 está reservada');
create temp table t_44 on commit drop as select pg_temp.pul(44) as id;
select * from public.excluir_pulseiras(array[(select id from t_44)]);
select pg_temp.ok(not exists (select 1 from public.participacoes where pulseira_id = (select id from t_44) and aula_status = 'agendada')
  and (select arquivada_em is not null from public.pulseiras where id = (select id from t_44)), 'arquivada: a reserva sai, o histórico fica');

-- Segunda rodada (D78 a D81).
reset role;
update public.aulas set status = 'finalizada', finalizada_em = greatest(now(), iniciada_em) where status = 'em_andamento';
delete from public.aulas where status = 'agendada';
create temp table t_r2 on commit drop as select gen_random_uuid() as velha, gen_random_uuid() as nova, gen_random_uuid() as p1, gen_random_uuid() as p2, gen_random_uuid() as p3,
  (select sala from t_off) as sala, (select tipo from t_off) as tipo;
grant select on t_r2 to authenticated;
update public.usuarios set auth_user_id = null where auth_user_id = 'aaaaaaaa-0000-0000-0000-000000000002';
update public.usuarios set auth_user_id = 'aaaaaaaa-0000-0000-0000-000000000002' where id = pg_temp.al('Helena Dias Exemplo');
insert into public.aulas (id, academia_id, sala_id, tipo_aula_id, data, inicio_previsto, duracao_min, status, iniciada_em)
  select velha, '00000000-0000-0000-0000-00000000a001', sala, tipo, (now() - interval '20 hours')::date, now() - interval '20 hours', 50, 'em_andamento', now() - interval '20 hours' from t_r2;
insert into public.participacoes (id, academia_id, aula_id, usuario_id, pulseira_id)
  select p1, '00000000-0000-0000-0000-00000000a001', velha, pg_temp.al('Gabriela Melo Exemplo'), pg_temp.pul(43) from t_r2;
insert into public.aulas (id, academia_id, sala_id, tipo_aula_id, data, inicio_previsto, duracao_min)
  select nova, '00000000-0000-0000-0000-00000000a001', sala, tipo, now()::date, now() + interval '5 minutes', 50 from t_r2;

-- Aula esquecida aberta.
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000002'); -- Helena
select pg_temp.ok((select aula_id = (select nova from t_r2) and estado = 'aberta' from public.aula_da_vez((select sala from t_r2))), 'esquecida aberta desde ontem: a da vez é a de hoje');
select pg_temp.ok((select aula_id = (select velha from t_r2) from public.aula_da_vez((select sala from t_r2), now() - interval '19 hours')), '...até 1 h depois do fim ela ainda vale (aula que passou do horário)');
select pg_temp.ok((select estado = 'livre' from public.pulseiras_da_aula((select nova from t_r2)) where numero = 43), '...a pulseira presa nela aparece livre');
select pg_temp.ok((select pulseira_id = pg_temp.pul(43) from public.vincular_pulseira((select nova from t_r2), pg_temp.pul(43))), '...e a aluna de hoje pega essa pulseira');
select pg_temp.ok((select status = 'finalizada' and finalizada_em < now() - interval '19 hours' from public.aulas where id = (select velha from t_r2)), '...a esquecida fecha no fim previsto');

-- Aluna vinculada sem internet numa aula que a gestão já encerrou.
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003'); -- professora
select public.tv_vincular(p2, velha, pg_temp.al('Karina Lopes Exemplo'), pg_temp.pul(47)) from t_r2;
select public.tv_finalizar_aula(velha, now(), jsonb_build_array(
  jsonb_build_object('participacao_id', p1, 'pontos', 20, 'calorias', 100, 'min_alvo', 1, 'min_ativos', 10),
  jsonb_build_object('participacao_id', p2, 'pontos', 90, 'calorias', 300, 'min_alvo', 5, 'min_ativos', 40))) from t_r2;
select pg_temp.ok((select pontos = 90 and posicao = 1 and aula_status = 'finalizada' from public.participacoes where id = (select p2 from t_r2)), 'encerrada antes de a fila chegar: a aluna entra com os pontos');
select public.tv_finalizar_aula(velha, now(), jsonb_build_array(jsonb_build_object('participacao_id', p2, 'pontos', 30, 'calorias', 90, 'min_alvo', 1, 'min_ativos', 12))) from t_r2;
select pg_temp.ok((select pontos = 90 and calorias = 300 from public.participacoes where id = (select p2 from t_r2)), '...e o fim atrasado de uma TV que parou no meio não diminui o resultado');

-- Aula finalizada não volta por fora das telas.
select pg_temp.falha($$update public.aulas set status = 'agendada' where id = (select velha from t_r2)$$, 'só o admin', 'professora não reabre aula finalizada pela API');
select pg_temp.falha($$update public.participacoes set aula_status = 'agendada' where id = (select p2 from t_r2)$$, 'só o admin', '...nem muda a participação');
select pg_temp.falha($$update public.participacoes set aula_id = (select nova from t_r2) where id = (select p2 from t_r2)$$, 'só o admin', '...nem leva para outra aula');

-- Termo de menor sem o nome do responsável.
reset role;
update public.usuarios set nascimento = null where id = pg_temp.al('Karina Lopes Exemplo');
set local role authenticated;
select public.equipe_registrar_termo(pg_temp.al('Karina Lopes Exemplo'), true);
reset role;
select pg_temp.ok(app.termo_situacao(pg_temp.al('Karina Lopes Exemplo')) = 'aceito', 'papel sem nascimento informado: aceito');
update public.usuarios set nascimento = (now() - interval '15 years')::date where id = pg_temp.al('Karina Lopes Exemplo');
select pg_temp.ok(app.termo_situacao(pg_temp.al('Karina Lopes Exemplo')) = 'pendente', '...descobriu-se menor: falta o responsável');
insert into public.consentimentos (academia_id, usuario_id, termo_id, acao, origem, criado_em)
  select '00000000-0000-0000-0000-00000000a001', pg_temp.al('Gabriela Melo Exemplo'), (select id from public.termos where academia_id = '00000000-0000-0000-0000-00000000a001' order by versao desc limit 1), 'aceito', 'app', now() - interval '2 days';
update public.usuarios set nascimento = (now() - interval '18 years' - interval '1 day')::date where id = pg_temp.al('Gabriela Melo Exemplo');
select pg_temp.ok(app.termo_situacao(pg_temp.al('Gabriela Melo Exemplo')) = 'pendente', 'fez 18 anos ontem e aceitou antes: precisa aceitar de novo');
insert into public.consentimentos (academia_id, usuario_id, termo_id, acao, origem)
  select academia_id, usuario_id, termo_id, acao, origem from public.consentimentos where usuario_id = pg_temp.al('Gabriela Melo Exemplo') order by id desc limit 1;
select pg_temp.ok(app.termo_situacao(pg_temp.al('Gabriela Melo Exemplo')) = 'aceito', '...aceitou já com 18: vale');

-- Cancelar aulas.
create temp table t_can on commit drop as select g.id as grade, (now() at time zone 'America/Sao_Paulo')::date + 1 as d from t_gr g;
grant select on t_can to authenticated;
update public.grades set ativa = false where id <> (select grade from t_can);
update public.grades set ativa = true, hora_inicio = '10:00' where id = (select grade from t_can);
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000005');
select public.gerar_aulas('00000000-0000-0000-0000-00000000a001', d, d + 2) from t_can;
select public.equipe_vincular((select id from public.aulas where data = d and grade_id = grade), pg_temp.al('Helena Dias Exemplo'), pg_temp.pul(46)) from t_can;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003');
select pg_temp.falha($$select public.gestao_cancelar_aulas(array(select id from public.aulas where data = (select d from t_can)))$$, 'nenhuma aula', 'professora não cancela aula');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000004');
select pg_temp.falha($$select public.gestao_cancelar_aulas(array(select a.id from public.aulas a))$$, 'nenhuma aula', 'outra academia não cancela');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000005');
select pg_temp.ok(public.gestao_cancelar_aulas(array(select id from public.aulas where data = (select d from t_can) and grade_id is not null)) = 1, 'admin cancela a aula do feriado');
select pg_temp.ok((select status = 'cancelada' and not exists (select 1 from public.participacoes x where x.aula_id = a.id) from public.aulas a, t_can where a.data = d and a.grade_id = grade), '...e as reservas saem');
select pg_temp.ok(public.gerar_aulas('00000000-0000-0000-0000-00000000a001', d, d + 2) = 0, '...gerar aulas não a recria') from t_can;
select pg_temp.ok((select a.data = d + 1 from t_can, public.aula_da_vez((select sala from t_r2), (d + time '09:50') at time zone 'America/Sao_Paulo') v join public.aulas a on a.id = v.aula_id), '...e a da vez é a do dia seguinte');
select pg_temp.falha($$select public.equipe_vincular((select a.id from public.aulas a, t_can where a.data = d and a.grade_id = grade), pg_temp.al('Helena Dias Exemplo'), pg_temp.pul(46))$$, 'cancelada', '...ninguém entra nela');
update public.grades set hora_inicio = '11:00' where id = (select grade from t_can);
select public.gestao_restaurar_aula((select a.id from public.aulas a, t_can where a.data = d and a.grade_id = grade));
select pg_temp.ok((select status = 'agendada' and (inicio_previsto at time zone 'America/Sao_Paulo')::time = '11:00' from public.aulas a, t_can where a.data = d and a.grade_id = grade), 'restaurar devolve a aula no horário atual da grade');
select public.gestao_cancelar_aulas(array(select a.id from public.aulas a, t_can where a.data = d and a.grade_id = grade));
select pg_temp.ok((select status = 'em_andamento' from public.tv_iniciar_aula((select a.id from public.aulas a, t_can where a.data = d and a.grade_id = grade))), 'cancelada com a TV sem internet, mas a aula aconteceu: vale a aula');

-- ------------------------------------------------------------ TV 0.14.0: limite de bpm e histórico (D83 a D86)
reset role;
create temp table t_lim on commit drop as select pg_temp.al('Bruna Lima Exemplo') as bruna, pg_temp.al('Carla Souza Exemplo') as carla,
  (select id from public.usuarios where nome = 'Professora Exemplo') as prof, (select id from public.salas limit 1) as sala, (select id from public.tipos_aula limit 1) as tipo;
grant select on t_lim to authenticated;
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003'); -- professora
insert into public.limites_bpm (usuario_id, bpm) select bruna, 140 from t_lim;
insert into public.limites_bpm (usuario_id, bpm) select bruna, 130 from t_lim on conflict (usuario_id) do update set bpm = excluded.bpm;
select pg_temp.ok((select bpm = 130 and academia_id = '00000000-0000-0000-0000-00000000a001' and registrado_por = prof from public.limites_bpm, t_lim where usuario_id = bruna), 'professora anota e corrige o limite da aluna');
select pg_temp.falha($$insert into public.limites_bpm (usuario_id, bpm) select prof, 130 from t_lim$$, 'row-level security', '...mas não o da equipe');
select pg_temp.falha($$insert into public.limites_bpm (usuario_id, bpm) select carla, 40 from t_lim$$, 'limites_bpm_bpm_check', '...nem um valor impossível');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000002'); -- Bruna
select pg_temp.ok((select count(*) from public.limites_bpm) = 0, 'aluna não vê limite nenhum');
select pg_temp.falha($$insert into public.limites_bpm (usuario_id, bpm) select bruna, 200 from t_lim$$, '', '...nem anota o próprio');
select pg_temp.ok((select count(*) from public.tv_quem_costuma_vir((select sala from t_lim))) = 0, '...nem lê os dados da lista da TV');
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000004'); -- outra academia
select pg_temp.ok((select count(*) from public.limites_bpm) = 0, 'outra academia não vê o limite');
reset role;
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003');
select public.equipe_registrar_termo((select bruna from t_lim), true, 'papel');
reset role;
-- Cinco aulas da Bruna, uma por semana, às 7h: 10, 20, 30, 40 e 50 pontos (a mais nova vale 10).
delete from public.participacoes where usuario_id = (select bruna from t_lim);
create temp table t_hist on commit drop as select n, gen_random_uuid() as aula, ((date_trunc('week', now() at time zone 'America/Sao_Paulo') - n * interval '7 days') + interval '7 hours') at time zone 'America/Sao_Paulo' as quando from generate_series(1, 5) n;
insert into public.aulas (id, academia_id, sala_id, tipo_aula_id, data, inicio_previsto, duracao_min, status, iniciada_em, finalizada_em)
  select aula, '00000000-0000-0000-0000-00000000a001', sala, tipo, quando::date, quando, 50, 'finalizada', quando, quando + interval '50 minutes' from t_hist, t_lim;
insert into public.participacoes (aula_id, usuario_id, pulseira_id, pontos, calorias, min_ativos)
  select aula, bruna, pg_temp.pul(43), n * 10, 100, 30 from t_hist, t_lim where n <> 4;
create temp table t_hoje on commit drop as select gen_random_uuid() as aula;
grant select on t_hoje, t_hist to authenticated;
insert into public.aulas (id, academia_id, sala_id, tipo_aula_id, data, inicio_previsto, duracao_min)
  select aula, '00000000-0000-0000-0000-00000000a001', sala, tipo, current_date + 2, now() + interval '2 days', 50 from t_hoje, t_lim;
insert into public.participacoes (aula_id, usuario_id, pulseira_id) select aula, bruna, pg_temp.pul(43) from t_hoje, t_lim;
set local role authenticated;
select pg_temp.como('aaaaaaaa-0000-0000-0000-000000000003');
create temp table t_p on commit drop as select public.tv_aula(aula) -> 'participantes' -> 0 as p from t_hoje;
select pg_temp.ok((select (p ->> 'fc_limite')::int = 130 from t_p), 'a TV recebe o limite');
select pg_temp.ok((select (p -> 'historico' ->> 'media')::numeric = 27.5 and (p -> 'historico' ->> 'melhor_mes')::numeric is not distinct from (select max(n * 10)::numeric from t_hist where n <> 4 and date_trunc('month', quando at time zone 'America/Sao_Paulo') = date_trunc('month', now() at time zone 'America/Sao_Paulo')) and (p -> 'historico' ->> 'aulas')::int = 4 from t_p), '...a média das aulas do mesmo tipo e a melhor do mês');
select pg_temp.ok((select (p -> 'historico' ->> 'semanas')::int = 3 from t_p), '...e as semanas seguidas até a passada (a quarta falhou)');
select pg_temp.ok((select (horarios ->> '07:00')::int >= 3 from public.tv_quem_costuma_vir((select sala from t_lim)) where usuario_id = (select bruna from t_lim)), 'quem costuma vir às 7h');
select pg_temp.ok((select (e ->> 'fc_limite')::int = 130 and e -> 'horarios' ? '07:00' from jsonb_array_elements(public.tv_copia((select sala from t_lim)) -> 'alunas') e where e ->> 'id' = (select bruna::text from t_lim)), '...e vai na cópia sem internet');
delete from public.limites_bpm where usuario_id = (select bruna from t_lim);
select pg_temp.ok((select count(*) from public.limites_bpm) = 0, 'professora tira o limite');
reset role;
insert into public.limites_bpm (usuario_id, bpm) select carla, 120 from t_lim;
update public.usuarios set ativo = false where id = (select carla from t_lim);
select app.apagar_aluna(carla, null) from t_lim;
select pg_temp.ok((select count(*) from public.limites_bpm) = 0, 'apagar a aluna apaga o limite');

-- Sem login, nada.
set local role authenticated;
select pg_temp.como('00000000-0000-0000-0000-000000000000');
select pg_temp.ok((select count(*) from public.aulas) = 0, 'sem cadastro, nenhuma aula visível');
reset role;

rollback;
