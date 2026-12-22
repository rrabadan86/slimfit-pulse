-- Professora também treina (D60): usa pulseira, entra no ranking e tem histórico. Quem decide é `treina`, não o perfil.
alter table public.usuarios add column treina boolean not null default true;
comment on column public.usuarios.treina is 'Faz aula com pulseira. Aluna sempre; equipe, quando marcado no cadastro. O login da TV não.';

-- Quem já existe: professoras fazem aula; admin só se marcar; o login da TV não é uma pessoa.
update public.usuarios set treina = false where perfil = 'admin' or (perfil = 'coach' and nome = 'TV da sala');

create or replace function app.aluna_sempre_treina() returns trigger
language plpgsql set search_path = '' as $$
begin
  new.treina := new.treina or new.perfil = 'aluna';
  return new;
end $$;
create trigger usuarios_aluna_treina before insert or update of treina, perfil on public.usuarios
  for each row execute function app.aluna_sempre_treina();

-- Troca a condição "é aluna" por "faz aula" nas funções abaixo, sem mudar mais nada (permissões inclusive).
-- Continuam só para o perfil aluna: exclusão 30 dias depois de inativar e ligar o Google a um cadastro.
do $$
declare
  f regprocedure;
  antes text;
  depois text;
begin
  foreach f in array array[
    'app.foto_e_minha(text)', 'public.aceitar_termo(integer)', 'public.revogar_termo()', 'public.pedir_exclusao_dados()',
    'public.aluna_salvar_perfil(text,numeric,numeric,date,public.sexo)', 'public.aluna_trocar_foto(text)',
    'public.equipe_registrar_termo(uuid,boolean,text)', 'public.equipe_vincular(uuid,uuid,uuid)', 'public.vincular_pulseira(uuid,uuid)',
    'public.gestao_ranking(text,text,integer)', 'public.gestao_resumo_aluna(uuid,text)', 'public.gestao_termos(uuid)']::regprocedure[]
  loop
    antes := pg_get_functiondef(f);
    depois := regexp_replace(antes, '\m(eu|u)\.perfil <> ''aluna''', 'not \1.treina', 'g');
    depois := regexp_replace(depois, '\mu\.perfil = ''aluna''', 'u.treina', 'g');
    if depois = antes or depois like '%''aluna''%' then
      raise exception 'função % não tem a condição esperada', f;
    end if;
    execute depois;
  end loop;
end $$;
