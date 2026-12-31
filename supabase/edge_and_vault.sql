-- Telegyou: Permanent Telegram-ID entitlement vault, FK indexes, batch quest RPC,
-- public edge snapshot RPC, and token-authenticated off-site backup export RPC.
-- Companion to supabase/community_banners.sql. Do NOT commit raw secret tokens here;
-- store only the SHA-256 digest of SUPABASE_EDGE_TOKEN in private.service_tokens.

revoke execute on function public.handle_new_user() from public, anon, authenticated;

create index if not exists idx_badge_entities_badge_id on public.badge_entities (badge_id);
create index if not exists idx_community_banners_user_id on public.community_banners (user_id);
create index if not exists idx_legacy_telegram_badges_badge_name on public.legacy_telegram_badges (badge_name);
create index if not exists idx_profiles_owns_active_badge on public.profiles (id, active_badge_id);
create index if not exists idx_profiles_active_badge_only on public.profiles (active_badge_id) where active_badge_id is not null;
create index if not exists idx_quest_notifications_quest_id on public.quest_notifications (quest_id);
create index if not exists idx_quest_progress_quest_id on public.quest_progress (quest_id);
create index if not exists idx_user_badges_badge_id on public.user_badges (badge_id);
create index if not exists idx_user_quest_rewards_quest_id on public.user_quest_rewards (quest_id);
create index if not exists idx_profile_links_auth_user_id on public.profile_links (auth_user_id);
create index if not exists idx_quest_event_receipts_created_at on public.quest_event_receipts (created_at);

create schema if not exists private;
revoke all on schema private from public, anon, authenticated;
grant usage on schema private to service_role;

create table if not exists private.service_tokens (
  name text primary key,
  token_sha256 text not null,
  updated_at timestamptz not null default now()
);
revoke all on all tables in schema private from public, anon, authenticated;
grant all on all tables in schema private to service_role;

-- Permanent Telegram-ID vault tables (no ON DELETE CASCADE to auth.users or quest_definitions)
create table if not exists public.telegram_profile_vault (
  telegram_user_id bigint primary key check (telegram_user_id > 0),
  last_auth_user_id uuid,
  username text,
  active_badge_name text,
  banner_path text,
  updated_at timestamptz not null default now()
);

create table if not exists public.telegram_entitlements (
  telegram_user_id bigint not null check (telegram_user_id > 0),
  item_type text not null check (pg_catalog.char_length(item_type) between 1 and 48),
  item_key text not null check (pg_catalog.char_length(item_key) between 1 and 128),
  source text not null default 'system',
  label text,
  icon_url text,
  metadata jsonb not null default '{}'::jsonb,
  granted_at timestamptz not null default now(),
  revoked_at timestamptz,
  updated_at timestamptz not null default now(),
  primary key (telegram_user_id, item_type, item_key)
);

create index if not exists idx_telegram_entitlements_active
  on public.telegram_entitlements (telegram_user_id)
  where revoked_at is null;

create table if not exists public.telegram_quest_vault (
  telegram_user_id bigint not null check (telegram_user_id > 0),
  quest_id text not null check (pg_catalog.char_length(quest_id) between 1 and 64),
  progress integer not null default 0,
  completed_at timestamptz,
  updated_at timestamptz not null default now(),
  primary key (telegram_user_id, quest_id)
);

alter table public.telegram_profile_vault enable row level security;
alter table public.telegram_entitlements enable row level security;
alter table public.telegram_quest_vault enable row level security;
