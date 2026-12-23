-- Aula cancelada, por feriado por exemplo (D81). Sozinha: o Postgres não deixa usar o valor novo na mesma transação.
alter type public.status_aula add value if not exists 'cancelada';
