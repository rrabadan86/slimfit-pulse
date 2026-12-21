-- Correção: o servidor da gestão (service_role) não tinha acesso ao schema `app`, onde ficam as
-- funções dos gatilhos de `usuarios` (FC máx, atualizado_em, proteção do login). Por isso o
-- "Gerar link de acesso" criava o login no Auth mas não conseguia ligá-lo ao cadastro
-- ("permission denied for schema app" → "Você não tem permissão para esta alteração").
grant usage on schema app to service_role;
grant execute on all functions in schema app to service_role;
