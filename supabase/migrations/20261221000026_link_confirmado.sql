-- Link de acesso com confirmação (D61): quem abre o link diz o nascimento e o fim do celular antes de entrar.
alter table public.usuarios add column celular text check (celular ~ '^[1-9][0-9]{9,10}$');
comment on column public.usuarios.celular is 'DDD e número, só dígitos. Confirma o link de acesso e abre a conversa certa no WhatsApp.';

-- Um link por pessoa: gerar outro cancela o anterior. Guarda só o resumo do código, nunca o código. Só o servidor lê.
create table public.links_acesso (
  usuario_id uuid primary key references public.usuarios (id) on delete cascade,
  codigo_hash text not null unique,
  erros smallint not null default 0,
  criado_em timestamptz not null default now(),
  expira_em timestamptz not null default now() + interval '24 hours'
);
comment on table public.links_acesso is 'Links de acesso à espera de confirmação (D61); a linha some quando o link é usado.';
alter table public.links_acesso enable row level security;
revoke all on public.links_acesso from anon, authenticated;
grant select, insert, update, delete on public.links_acesso to service_role;

-- Sem nascimento e celular, só diz se o link ainda vale. Com eles, confere e conta os erros; no quinto, o link é bloqueado.
create function public.servico_conferir_link(p_hash text, p_nascimento date default null, p_final text default null)
returns jsonb language plpgsql volatile security definer set search_path = '' as $$
declare
  l public.links_acesso;
  u public.usuarios;
begin
  select * into l from public.links_acesso where codigo_hash = p_hash for update;
  select * into u from public.usuarios where id = l.usuario_id;
  if l.usuario_id is null or l.expira_em <= now() or not u.ativo or u.email is null then
    return '{"situacao": "invalido"}';
  end if;
  if l.erros >= 5 then
    return '{"situacao": "bloqueado"}';
  end if;
  if p_nascimento is null and p_final is null then
    return '{"situacao": "valido"}';
  end if;
  if coalesce(u.nascimento = p_nascimento and right(u.celular, 4) = p_final, false) then
    return jsonb_build_object('situacao', 'ok', 'usuario_id', u.id, 'email', u.email);
  end if;
  update public.links_acesso set erros = erros + 1 where usuario_id = l.usuario_id;
  return case when l.erros >= 4 then '{"situacao": "bloqueado"}'::jsonb
              else jsonb_build_object('situacao', 'errado', 'restam', 4 - l.erros) end;
end $$;
revoke execute on function public.servico_conferir_link from public, anon, authenticated;
grant execute on function public.servico_conferir_link to service_role;
