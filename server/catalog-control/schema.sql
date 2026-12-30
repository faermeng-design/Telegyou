create table if not exists public.telegyou_catalog_control (
 id integer primary key check (id=1),
 enabled boolean not null default true,
 revision integer not null default 0,
 changed_at timestamptz not null default now()
);
alter table public.telegyou_catalog_control enable row level security;
revoke all on public.telegyou_catalog_control from anon, authenticated;
insert into public.telegyou_catalog_control(id) values(1) on conflict do nothing;
grant select, update on public.telegyou_catalog_control to service_role;
