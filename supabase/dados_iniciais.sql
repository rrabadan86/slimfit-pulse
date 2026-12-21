-- Dados iniciais do projeto de PRODUÇÃO (sem alunas, sem grade, sem logins).
-- Diferente de seed.sql, que é só para desenvolvimento e tem dados fictícios.
-- A grade de horários e as alunas são cadastradas pela gestão.

insert into public.academias (id, nome, fuso, configuracoes) values
  ('00000000-0000-0000-0000-00000000a001', 'SlimFit', 'America/Sao_Paulo', '{"receptor": "ble", "cor_primaria": "#EC4899"}')
on conflict (id) do nothing;

insert into public.salas (id, academia_id, nome) values
  ('00000000-0000-0000-0000-0000000005a1', '00000000-0000-0000-0000-00000000a001', 'Sala principal')
on conflict (id) do nothing;

-- Zona-alvo confirmada (SlimFit Z4, Circuito Z3); pontos por zona PROVISÓRIOS (D2), editáveis na gestão.
insert into public.tipos_aula (id, academia_id, nome, zona_alvo, pontos_por_zona) values
  ('00000000-0000-0000-0000-0000000071a1', '00000000-0000-0000-0000-00000000a001', 'SlimFit', 4, '{"1":0,"2":1,"3":2,"4":3,"5":4}'),
  ('00000000-0000-0000-0000-0000000071a2', '00000000-0000-0000-0000-00000000a001', 'Circuito', 3, '{"1":0,"2":1,"3":2,"4":3,"5":4}')
on conflict (id) do nothing;

-- Pulseiras da SPEC: HW807 40–49 e HW9 50–52. IDs (ANT+/BLE) são cadastrados na gestão.
insert into public.pulseiras (academia_id, numero, modelo)
select '00000000-0000-0000-0000-00000000a001', n, case when n < 50 then 'Coospo HW807' else 'Coospo HW9' end
from generate_series(40, 52) n
on conflict (academia_id, numero) where arquivada_em is null do nothing;

insert into public.receptores (academia_id, sala_id, tipo, nome)
select '00000000-0000-0000-0000-00000000a001', '00000000-0000-0000-0000-0000000005a1', 'ble', 'TV box da sala'
where not exists (select 1 from public.receptores);
