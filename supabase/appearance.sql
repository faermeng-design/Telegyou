-- Apply once after the deployed edge/vault RPCs. A null layout uses Telegram's native header.
begin;
insert into public.quest_definitions
  (id,title,description,event_type,target_count,reward_type,reward_value,reward_label,enabled)
values
  ('nick_iris','Первый штрих','Отправьте 50 личных сообщений.','message_sent',50,'fx','nick:iris','Ирис',true),
  ('nick_ocean','Входящая волна','Получите 100 личных сообщений.','message_received',100,'fx','nick:ocean','Глубина',true),
  ('nick_sunset','До заката','Отправьте и получите в сумме 500 личных сообщений.','message_activity',500,'fx','nick:sunset','Закат',true),
  ('nick_neon','Огни города','Откройте Telegyou в 5 разных дней.','app_open',5,'fx','nick:neon','Неон',true),
  ('nick_aurora','За полярным кругом','Откройте Telegyou в 14 разных дней.','app_open',14,'fx','nick:aurora','Северное сияние',true),
  ('nick_silver','Серебряная тысяча','Отправьте и получите в сумме 1 000 личных сообщений.','message_activity',1000,'fx','nick:silver','Платина',true);

-- The batch RPC accepts counts up to 50. For login quests count at most one
-- day per UTC date. Pairing copies historical rows with their original timestamps.
create function private.nick_login_progress() returns trigger
language plpgsql set search_path='' as $$
declare goal int;
begin
  if tg_op='INSERT' then
    new.progress := 1;
  else
    if (old.updated_at at time zone 'UTC')::date >= (now() at time zone 'UTC')::date then
      return null;
    end if;
    new.progress := old.progress+1;
  end if;
  select target_count into strict goal from public.quest_definitions where id=new.quest_id;
  new.completed_at := case when new.progress>=goal then now() end;
  return new;
end $$;
create trigger nick_login_progress before insert or update on public.quest_progress
  for each row when (new.quest_id in ('nick_neon','nick_aurora') and new.updated_at=now())
  execute function private.nick_login_progress();

create table private.appearance (
  uid bigint primary key references public.profile_links(telegram_user_id) on delete cascade,
  style text check (style ~ '^#[0-9A-F]{6}$' or style in ('iris','ocean','aurora','neon','silver','sunset')),
  layout jsonb
);
revoke all on private.appearance from public, anon, authenticated;

-- Keep the two editors independent across devices. Only quest receipts unlock presets.
create function public.appearance_control(
  op text, style_id text default null, placement jsonb default null
) returns jsonb language plpgsql security definer set search_path = '' as $$
declare
  me bigint;
  item jsonb;
begin
  select telegram_user_id into strict me from public.profile_links where auth_user_id = auth.uid();
  if op = 'equip' then
    if style_id is not null and style_id !~ '^#[0-9A-Fa-f]{6}$' and not exists (
      select 1 from public.user_quest_rewards r
      where r.auth_user_id = auth.uid() and r.reward_type = 'fx'
        and r.quest_id = 'nick_' || style_id and r.reward_value = 'nick:' || style_id
    ) then raise insufficient_privilege; end if;
    insert into private.appearance as a(uid,style)
      values (me,case when left(style_id,1)='#' then upper(style_id) else style_id end)
      on conflict(uid) do update set style=excluded.style where a.style is distinct from excluded.style;
  elsif op = 'layout' then
    if placement is not null then
      if jsonb_array_length(placement) <> 5 then raise exception 'expected five elements'; end if;
      for item in select value from jsonb_array_elements(placement) loop
        -- Integer thousandths of available width, height and base size.
        if jsonb_array_length(item) <> 3 or item::text !~ '^\[[0-9]{1,4}, [0-9]{1,4}, [0-9]{1,4}\]$'
          or (item->>0)::int > 1000 or (item->>1)::int > 1000
          or (item->>2)::int not between 600 and 1600 then
          raise exception 'invalid placement';
        end if;
      end loop;
    end if;
    insert into private.appearance as a(uid,layout) values (me,placement)
      on conflict(uid) do update set layout=excluded.layout where a.layout is distinct from excluded.layout;
  elsif op is distinct from 'inventory' then
    raise exception 'invalid operation';
  end if;
  return jsonb_build_object('uid',me,'designs',(
    select jsonb_object_agg(substr(d.reward_value,6),jsonb_build_object(
      'title',d.title,'description',d.description,'progress',coalesce(p.progress,0),
      'target',d.target_count,'owned',r.quest_id is not null))
    from public.quest_definitions d
    left join public.quest_progress p on p.quest_id=d.id and p.auth_user_id=auth.uid()
    left join public.user_quest_rewards r on r.quest_id=d.id and r.auth_user_id=auth.uid()
      and r.reward_type=d.reward_type and r.reward_value=d.reward_value
    where d.reward_type='fx' and d.reward_value like 'nick:%' and d.id='nick_' || substr(d.reward_value,6)
      and (d.enabled or r.quest_id is not null)),
     'active',(select jsonb_strip_nulls(jsonb_build_object('s',style,'p',layout))
       from private.appearance where uid=me));
end $$;
revoke all on function public.appearance_control from public,anon;
grant execute on function public.appearance_control to authenticated;

alter function public.public_edge_snapshot() rename to snapshot_before_appearance;
revoke all on function public.snapshot_before_appearance() from public,anon,authenticated;
create function public.public_edge_snapshot() returns jsonb language sql stable security definer set search_path='' as $$
  select public.snapshot_before_appearance() || jsonb_build_object('appearance',coalesce((
    select jsonb_object_agg(uid,jsonb_strip_nulls(jsonb_build_object('s',style,'p',layout)))
    from private.appearance where style is not null or layout is not null),'{}'::jsonb))
$$;
revoke all on function public.public_edge_snapshot() from public;
grant execute on function public.public_edge_snapshot() to anon,authenticated;

alter function public.edge_backup_export() rename to backup_before_appearance;
revoke all on function public.backup_before_appearance() from public,anon,authenticated;
create function public.edge_backup_export() returns jsonb language plpgsql security definer set search_path='' as $$
declare
  data jsonb := public.backup_before_appearance(); -- retains the private edge token check
  -- Restore the goal with a new ticket. Never export a live one-time credential.
  goals jsonb := coalesce((select jsonb_agg(to_jsonb(g) - 'ticket' order by telegram_user_id)
    from private.message_goal g),'[]');
  looks jsonb := coalesce((select jsonb_agg(a order by uid) from private.appearance a),'[]');
begin
  return data || jsonb_build_object('schema_version',2,
    'tables',(data->'tables') || jsonb_build_object('appearance',looks,'message_goal',goals),
    'counts',(data->'counts') || jsonb_build_object('appearance',jsonb_array_length(looks),'message_goal',jsonb_array_length(goals)));
end $$;
revoke all on function public.edge_backup_export() from public,authenticated;
grant execute on function public.edge_backup_export() to anon;
commit;
