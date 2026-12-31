-- Telegyou: shared banners and private, server-issued badge inventories.
-- Run in Supabase SQL Editor. The public anon/publishable key is safe in the Android app;
-- all writes to user_badges remain blocked for anon/authenticated users.

create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  username text unique check (char_length(username) between 3 and 24),
  banner_path text,
  active_badge_id bigint,
  created_at timestamptz not null default now(),
  constraint own_banner check (banner_path is null or starts_with(banner_path, id::text || '/'))
);

create table if not exists public.badges (
  id bigint generated always as identity primary key,
  name text not null unique,
  icon_url text not null
);

create table if not exists public.user_badges (
  user_id uuid not null references public.profiles(id) on delete cascade,
  badge_id bigint not null references public.badges(id) on delete cascade,
  obtained_at timestamptz not null default now(),
  primary key (user_id, badge_id)
);

do $$
begin
  if not exists (select 1 from pg_constraint where conname = 'owns_active_badge') then
    alter table public.profiles
      add constraint owns_active_badge
      foreign key (id, active_badge_id)
      references public.user_badges (user_id, badge_id)
      on delete set null (active_badge_id);
  end if;
end $$;

alter table public.profiles enable row level security;
alter table public.badges enable row level security;
alter table public.user_badges enable row level security;

revoke all on public.profiles, public.badges, public.user_badges from anon, authenticated;
grant select on public.profiles, public.badges to anon, authenticated;
grant select on public.user_badges to authenticated;
grant insert (id, banner_path) on public.profiles to authenticated;
grant update (username, banner_path, active_badge_id) on public.profiles to authenticated;
grant all on public.profiles, public.badges, public.user_badges to service_role;

drop policy if exists "profiles are public" on public.profiles;
create policy "profiles are public" on public.profiles for select to anon, authenticated using (true);

drop policy if exists "badges are public" on public.badges;
create policy "badges are public" on public.badges for select to anon, authenticated using (true);

drop policy if exists "inventory is public" on public.user_badges;
drop policy if exists "read own inventory" on public.user_badges;
create policy "read own inventory" on public.user_badges
  for select to authenticated using (user_id = (select auth.uid()));

drop policy if exists "insert own profile" on public.profiles;
create policy "insert own profile" on public.profiles
  for insert to authenticated with check (id = (select auth.uid()));

drop policy if exists "update own profile" on public.profiles;
create policy "update own profile" on public.profiles for update to authenticated
  using (id = (select auth.uid())) with check (id = (select auth.uid()));

create or replace function public.handle_new_user() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  insert into public.profiles (id) values (new.id) on conflict (id) do nothing;
  return new;
end $$;

do $$
begin
  if not exists (select 1 from pg_trigger where tgname = 'on_auth_user_created') then
    create trigger on_auth_user_created after insert on auth.users
      for each row execute function public.handle_new_user();
  end if;
end $$;

insert into public.profiles (id) select id from auth.users on conflict do nothing;

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('banners', 'banners', true, 3145728, array['image/png','image/jpeg','image/webp','image/gif'])
on conflict (id) do update set public = excluded.public,
  file_size_limit = excluded.file_size_limit, allowed_mime_types = excluded.allowed_mime_types;

drop policy if exists "upload own banner" on storage.objects;
create policy "upload own banner" on storage.objects for insert to authenticated
  with check (bucket_id = 'banners' and (storage.foldername(name))[1] = (select auth.uid())::text);

drop policy if exists "list own banner" on storage.objects;
create policy "list own banner" on storage.objects for select to authenticated
  using (bucket_id = 'banners' and (storage.foldername(name))[1] = (select auth.uid())::text);

drop policy if exists "delete own banner" on storage.objects;
create policy "delete own banner" on storage.objects for delete to authenticated
  using (bucket_id = 'banners' and (storage.foldername(name))[1] = (select auth.uid())::text);


-- Equip or remove one of the caller's own badges. RLS and ownership checks remain active.
create or replace function public.equip_badge(p_badge_id bigint)
returns void
language plpgsql
security invoker
set search_path = ''
as $$
begin
  if auth.uid() is null then
    raise exception 'authentication required' using errcode = '42501';
  end if;
  if p_badge_id is not null and not exists (
    select 1 from public.user_badges ub
    where ub.user_id = (select auth.uid()) and ub.badge_id = p_badge_id
  ) then
    raise exception 'badge is not in caller inventory' using errcode = '42501';
  end if;
  update public.profiles
    set active_badge_id = p_badge_id
    where id = (select auth.uid());
  if not found then
    raise exception 'profile not found';
  end if;
end $$;

revoke all on function public.equip_badge(bigint) from public, anon;
grant execute on function public.equip_badge(bigint) to authenticated;

-- No anon/authenticated INSERT, UPDATE, or DELETE policies exist for user_badges.
-- Granting rewards must happen on the trusted server, followed by the unique (user_id, badge_id) constraint.
