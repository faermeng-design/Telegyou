-- Per-owner pilot, intentionally outside quest_definitions and the public Edge snapshot.
create table private.message_goal (
    telegram_user_id bigint primary key,
    title text not null,
    description text not null,
    target integer not null check(target = 1000000),
    progress integer not null default 0 check(progress between 0 and target),
    last_credit timestamptz,
    ticket uuid not null default gen_random_uuid(),
    completed_at timestamptz
);
alter table private.message_goal enable row level security;
revoke all on private.message_goal from public, anon, authenticated;
do $$
declare owner_id bigint;
begin
    select a.telegram_user_id into strict owner_id
    from public.badge_admins a join public.profile_links l using (telegram_user_id)
    join public.user_badges u on u.user_id=l.auth_user_id
    join public.badges b on b.id=u.badge_id and b.name='owner';
    insert into private.message_goal(telegram_user_id,title,description,target)
    values(owner_id,'1 миллион сообщений','Отправить в общем 1 млн сообщений.',1000000);
end $$;

-- A null ticket reads state. Only one writer can consume a ticket across all devices.
create function public.personal_goal(p_ticket uuid default null)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare
    caller uuid := auth.uid();
    g private.message_goal%rowtype;
    stamp timestamptz;
    granted boolean := false;
    reward_id bigint;
begin
    select m.* into g from private.message_goal m
    join public.profile_links l using(telegram_user_id)
    join public.badge_admins a using(telegram_user_id)
    where l.auth_user_id=caller
    for update of m;
    if not found then return '{}'::jsonb; end if;
    stamp := clock_timestamp();
    if p_ticket = g.ticket and g.progress < g.target
       and (g.last_credit is null or stamp >= g.last_credit + interval '1 second') then
        update private.message_goal set progress=progress+1,last_credit=stamp,
          ticket=gen_random_uuid(),
          completed_at=case when progress+1=target then stamp end
        where telegram_user_id=g.telegram_user_id returning * into g;
        if g.completed_at is not null then
            insert into public.badges(name,display_name,description,icon_emoji,icon_url,model_url,model_version,model_sha256)
            values('million_messages','1M','За 1 миллион отправленных сообщений','💬',
                'https://telegyou-edge.faermeng.workers.dev/static/badges/million_messages.png',
                'https://telegyou-edge.faermeng.workers.dev/static/badges/models/million_messages_v1.glb',
                'v1','54ce40253063aa7a947c760d3558bf74853ffa2d95520300addef9fb89a50b9c')
            on conflict(name) do nothing;
            select id into strict reward_id from public.badges where name='million_messages';
            insert into public.user_badges(user_id,badge_id) values(caller,reward_id)
            on conflict(user_id,badge_id) do nothing;
            granted := true;
        end if;
    end if;
    return jsonb_build_object('title',g.title,'description',g.description,'progress',g.progress,
      'target',g.target,'ticket',g.ticket,'granted',granted,'account',g.telegram_user_id::text);
end $$;
revoke all on function public.personal_goal(uuid) from public,anon,authenticated;
grant execute on function public.personal_goal(uuid) to authenticated;
