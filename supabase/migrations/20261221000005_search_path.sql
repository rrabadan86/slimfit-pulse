-- Fixa search_path das funções utilitárias (aviso do linter do Supabase).
-- As funções security definer da vinculação (D12) continuam expostas de propósito.
alter function app.tocar_atualizado_em() set search_path = '';
alter function app.calcular_fc_max() set search_path = '';
alter function app.fc_max_tanaka(date, date) set search_path = '';
alter function app.mapa_zonas_valido(jsonb) set search_path = '';
