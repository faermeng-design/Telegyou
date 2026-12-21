-- Run in Supabase SQL Editor after creating a project.
-- Public reads, authenticated anonymous-user uploads, no client updates/deletes.
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('community-banners', 'community-banners', true, 5242880, array['image/jpeg'])
on conflict (id) do update set public = excluded.public,
  file_size_limit = excluded.file_size_limit,
  allowed_mime_types = excluded.allowed_mime_types;

create table if not exists public.community_banners (
  id bigint generated always as identity primary key,
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  object_path text not null unique,
  created_at timestamptz not null default now(),
  constraint community_banners_path_matches_user check (split_part(object_path, '/', 1) = user_id::text)
);

alter table public.community_banners enable row level security;
grant select, insert on public.community_banners to anon, authenticated;
grant usage, select on sequence public.community_banners_id_seq to authenticated;

drop policy if exists "community banners are readable" on public.community_banners;
create policy "community banners are readable" on public.community_banners
  for select to anon, authenticated using (true);

drop policy if exists "signed-in users publish their own banner rows" on public.community_banners;
create policy "signed-in users publish their own banner rows" on public.community_banners
  for insert to authenticated with check (
    auth.uid() = user_id and split_part(object_path, '/', 1) = auth.uid()::text
  );

drop policy if exists "users upload banner objects under their id" on storage.objects;
create policy "users upload banner objects under their id" on storage.objects
  for insert to authenticated with check (
    bucket_id = 'community-banners' and (storage.foldername(name))[1] = auth.uid()::text
  );

