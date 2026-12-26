-- Manual grants from the admin Edge Function use service_role directly.
-- Quest completions and pairing restores run as their definer, not service_role.
alter table public.quest_notifications alter column quest_id drop not null;

create function private.notify_inventory_grant() returns trigger
language plpgsql security invoker set search_path = '' as $$
begin
  insert into public.quest_notifications
    (auth_user_id, quest_id, title, reward_type, reward_value, reward_label, reward_icon_url)
  select new.user_id, null, 'Новая награда в инвентаре', 'badge', b.name,
         coalesce(nullif(b.display_name,''), b.name), b.icon_url
  from public.badges b where b.id = new.badge_id;
  return new;
end $$;
revoke all on function private.notify_inventory_grant() from public, anon, authenticated;

create trigger notify_inventory_grant after insert on public.user_badges
for each row when (current_user = 'service_role')
execute function private.notify_inventory_grant();
