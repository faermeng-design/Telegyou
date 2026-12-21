-- Run in Supabase SQL Editor after applying Telegyou-server/schema.sql.
-- Enables profile banner upserts for each signed-in anonymous Supabase user.
grant insert (id, banner_path) on public.profiles to authenticated;

drop policy if exists "insert own profile" on public.profiles;
create policy "insert own profile" on public.profiles
  for insert to authenticated
  with check (id = (select auth.uid()));

-- Public profiles expose the equipped badge id; keep the full inventory private.
drop policy if exists "inventory is public" on public.user_badges;
drop policy if exists "read own inventory" on public.user_badges;
create policy "read own inventory" on public.user_badges
  for select to authenticated
  using (user_id = (select auth.uid()));
