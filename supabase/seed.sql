-- Seed de desenvolvimento. TODOS OS DADOS SÃO FICTÍCIOS.
-- Não cria logins nem senhas (D8): veja o README para criar um admin local.

-- IDs fixos para facilitar testes e o .env.example.

insert into public.academias (id, nome, fuso, configuracoes) values
  ('00000000-0000-0000-0000-00000000a001', 'SlimFit Setor Bueno (exemplo)', 'America/Sao_Paulo',
   '{"receptor": "ble", "cor_primaria": "#EC4899"}');

insert into public.salas (id, academia_id, nome) values
  ('00000000-0000-0000-0000-0000000005a1', '00000000-0000-0000-0000-00000000a001', 'Sala principal');

-- Zona-alvo confirmada (SlimFit Z4, Circuito Z3); pontos por zona PROVISÓRIOS (D2).
insert into public.tipos_aula (id, academia_id, nome, zona_alvo, pontos_por_zona) values
  ('00000000-0000-0000-0000-0000000071a1', '00000000-0000-0000-0000-00000000a001', 'SlimFit', 4, '{"1":0,"2":1,"3":2,"4":3,"5":4}'),
  ('00000000-0000-0000-0000-0000000071a2', '00000000-0000-0000-0000-00000000a001', 'Circuito', 3, '{"1":0,"2":1,"3":2,"4":3,"5":4}');

-- Grade semanal (0 = domingo … 6 = sábado). Aulas de 50 min, 9 vagas.
insert into public.grades (academia_id, sala_id, tipo_aula_id, dias_semana, hora_inicio, duracao_min, vagas) values
  ('00000000-0000-0000-0000-00000000a001', '00000000-0000-0000-0000-0000000005a1', '00000000-0000-0000-0000-0000000071a1', '{1,2,3,4,5}', '06:00', 50, 9),
  ('00000000-0000-0000-0000-00000000a001', '00000000-0000-0000-0000-0000000005a1', '00000000-0000-0000-0000-0000000071a1', '{1,2,3,4,5}', '07:00', 50, 9),
  ('00000000-0000-0000-0000-00000000a001', '00000000-0000-0000-0000-0000000005a1', '00000000-0000-0000-0000-0000000071a2', '{1,3,5}',     '08:15', 50, 9),
  ('00000000-0000-0000-0000-00000000a001', '00000000-0000-0000-0000-0000000005a1', '00000000-0000-0000-0000-0000000071a1', '{1,2,3,4,5}', '09:30', 50, 9),
  ('00000000-0000-0000-0000-00000000a001', '00000000-0000-0000-0000-0000000005a1', '00000000-0000-0000-0000-0000000071a1', '{1,2,3,4,5}', '17:30', 50, 9),
  ('00000000-0000-0000-0000-00000000a001', '00000000-0000-0000-0000-0000000005a1', '00000000-0000-0000-0000-0000000071a2', '{2,4}',       '18:30', 50, 9),
  ('00000000-0000-0000-0000-00000000a001', '00000000-0000-0000-0000-0000000005a1', '00000000-0000-0000-0000-0000000071a1', '{1,3,5}',     '18:30', 50, 9),
  ('00000000-0000-0000-0000-00000000a001', '00000000-0000-0000-0000-0000000005a1', '00000000-0000-0000-0000-0000000071a1', '{1,2,3,4,5}', '19:30', 50, 9),
  ('00000000-0000-0000-0000-00000000a001', '00000000-0000-0000-0000-0000000005a1', '00000000-0000-0000-0000-0000000071a2', '{6}',         '09:00', 50, 9);

-- 10 pulseiras Coospo HW807, números 40–49. IDs ANT+ fictícios.
insert into public.pulseiras (academia_id, numero, modelo, ant_id, status, bateria)
select '00000000-0000-0000-0000-00000000a001', n, 'Coospo HW807', 10000 + n, 'ativa', 100 - (n - 40) * 6
from generate_series(40, 49) n;

-- 3 pulseiras Coospo HW9 de reserva, números 50–52 (Bluetooth; ble_id cadastrado na gestão).
insert into public.pulseiras (academia_id, numero, modelo, status)
select '00000000-0000-0000-0000-00000000a001', n, 'Coospo HW9', 'ativa'
from generate_series(50, 52) n;

insert into public.receptores (academia_id, sala_id, tipo, nome, versao_app) values
  ('00000000-0000-0000-0000-00000000a001', '00000000-0000-0000-0000-0000000005a1', 'ble', 'TV box da sala', '0.1.0');

-- Equipe (sem login; ligar a auth.users conforme o README).
insert into public.usuarios (academia_id, perfil, nome, nascimento, sexo) values
  ('00000000-0000-0000-0000-00000000a001', 'coach', 'Professora Exemplo', '1992-03-10', 'F');

-- 12 alunas fictícias.
insert into public.usuarios (academia_id, perfil, nome, nascimento, sexo, peso_kg, altura_cm, fc_max_manual, evo_id) values
  ('00000000-0000-0000-0000-00000000a001', 'aluna', 'Ana Paula Exemplo',   '1988-04-12', 'F', 68.0, 165, null, 'EVO-TESTE-001'),
  ('00000000-0000-0000-0000-00000000a001', 'aluna', 'Bruna Lima Exemplo',  '1995-09-03', 'F', 61.5, 162, null, 'EVO-TESTE-002'),
  ('00000000-0000-0000-0000-00000000a001', 'aluna', 'Carla Souza Exemplo', '1979-01-27', 'F', 74.2, 168, 182,  'EVO-TESTE-003'),
  ('00000000-0000-0000-0000-00000000a001', 'aluna', 'Daniela Reis Exemplo','1990-11-15', 'F', 58.0, 158, null, 'EVO-TESTE-004'),
  ('00000000-0000-0000-0000-00000000a001', 'aluna', 'Fernanda Alves Exemplo','1985-06-30','F', 80.5, 170, null, 'EVO-TESTE-005'),
  ('00000000-0000-0000-0000-00000000a001', 'aluna', 'Gabriela Melo Exemplo','2000-02-18', 'F', 55.3, 160, null, 'EVO-TESTE-006'),
  ('00000000-0000-0000-0000-00000000a001', 'aluna', 'Helena Dias Exemplo', '1972-08-08', 'F', 66.7, 163, null, 'EVO-TESTE-007'),
  ('00000000-0000-0000-0000-00000000a001', 'aluna', 'Isabela Rocha Exemplo','1998-12-01', 'F', 63.0, 167, null, 'EVO-TESTE-008'),
  ('00000000-0000-0000-0000-00000000a001', 'aluna', 'Juliana Prado Exemplo','1983-05-22', 'F', 71.8, 164, null, 'EVO-TESTE-009'),
  ('00000000-0000-0000-0000-00000000a001', 'aluna', 'Karina Lopes Exemplo','1993-07-14', 'F', 59.9, 159, null, 'EVO-TESTE-010'),
  ('00000000-0000-0000-0000-00000000a001', 'aluna', 'Larissa Nunes Exemplo','1987-10-05', 'F', 77.4, 171, null, 'EVO-TESTE-011'),
  ('00000000-0000-0000-0000-00000000a001', 'aluna', 'Mariana Costa Exemplo','1991-03-29', 'F', 64.1, 166, null, 'EVO-TESTE-012');

-- PAR-Q apto para todas, válido por 1 ano.
insert into public.parq (usuario_id, data, resultado, validade)
select id, current_date - 30, 'apto', current_date + 335
from public.usuarios where academia_id = '00000000-0000-0000-0000-00000000a001' and perfil = 'aluna';

-- Meta semanal (3x por semana; no futuro virá do contrato no PainelSF).
insert into public.metas (usuario_id, tipo, periodo_inicio, regras, origem)
select id, 'aulas_semana', date_trunc('month', current_date)::date, '{"alvo": 3}', 'manual'
from public.usuarios where academia_id = '00000000-0000-0000-0000-00000000a001' and perfil = 'aluna';

-- Aulas de uma semana atrás até duas semanas à frente.
select public.gerar_aulas('00000000-0000-0000-0000-00000000a001', current_date - 7, current_date + 14);

-- Uma aula finalizada ontem (ou no último dia útil) com 9 participações agregadas,
-- para o histórico e o pódio terem dados.
do $$
declare
  a public.aulas;
  r record;
  i int := 0;
begin
  select * into a from public.aulas
   where academia_id = '00000000-0000-0000-0000-00000000a001'
     and inicio_previsto < now() - interval '1 day'
   order by inicio_previsto desc limit 1;
  if a.id is null then return; end if;

  update public.aulas
     set status = 'finalizada', iniciada_em = a.inicio_previsto + interval '2 minutes',
         finalizada_em = a.inicio_previsto + interval '52 minutes'
   where id = a.id;

  for r in
    select u.id as usuario_id, p.id as pulseira_id, row_number() over (order by u.nome) as k
    from (select id, nome, row_number() over (order by nome) rn
            from public.usuarios where academia_id = a.academia_id and perfil = 'aluna' order by nome limit 9) u
    join (select id, row_number() over (order by numero) rn from public.pulseiras where academia_id = a.academia_id) p
      on p.rn = u.rn
  loop
    i := i + 1;
    insert into public.participacoes (aula_id, usuario_id, pulseira_id, vinculada_em,
                                      pontos, calorias, min_zona, min_alvo, min_ativos, posicao)
    values (a.id, r.usuario_id, r.pulseira_id, a.inicio_previsto - interval '10 minutes',
            110 - i * 7, 420 - i * 18,
            jsonb_build_object('1', 3, '2', 6 + i, '3', 14, '4', 22 - i, '5', 3),
            22 - i, 45 - i, i);
  end loop;
end $$;
