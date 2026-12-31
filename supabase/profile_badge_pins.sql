create table private.badge_showcases (
 user_id uuid primary key references public.profiles(id) on delete cascade,
 hidden boolean not null default false
);
create table private.badge_pins (
 user_id uuid references private.badge_showcases(user_id) on delete cascade,
 slot smallint check (slot between 1 and 5),
 badge_id bigint not null,
 primary key(user_id,slot), unique(user_id,badge_id),
 foreign key(user_id,badge_id) references public.user_badges(user_id,badge_id) on delete cascade
);
alter table private.badge_showcases enable row level security;
alter table private.badge_pins enable row level security;
revoke all on private.badge_showcases,private.badge_pins from public,anon,authenticated;

create function public.profile_badge_pins(p_telegram_id bigint) returns jsonb
language sql stable security definer set search_path='' as $$
 select coalesce(jsonb_agg(jsonb_build_object(
   'id',b.id,'name',b.name,'display_name',b.display_name,'description',b.description,
   'icon_url',b.icon_url,'icon_emoji',b.icon_emoji,'model_url',b.model_url,
   'model_sha256',b.model_sha256,'model_version',b.model_version
 ) order by p.slot),'[]'::jsonb)
 from public.profile_links l join private.badge_showcases s on s.user_id=l.auth_user_id
 join private.badge_pins p using(user_id)
 join public.badges b on b.id=p.badge_id
 where l.telegram_user_id=p_telegram_id and not s.hidden;
$$;
revoke all on function public.profile_badge_pins(bigint) from public;
grant execute on function public.profile_badge_pins(bigint) to anon,authenticated;

create function public.my_badge_pins(p_account bigint,p_action text,p_badge_id bigint default null)
returns jsonb language plpgsql security definer set search_path='' as $$
declare u uuid := auth.uid(); free_slot int;
begin
 perform 1 from public.profile_links where auth_user_id=u and telegram_user_id=p_account for share;
 if not found then raise insufficient_privilege; end if;
 if p_action <> 'read' then
   insert into private.badge_showcases(user_id) values(u) on conflict do nothing;
   perform 1 from private.badge_showcases where user_id=u for update;
   case p_action
   when 'hide','show' then
     update private.badge_showcases set hidden=(p_action='hide') where user_id=u;
   when 'unpin' then
     delete from private.badge_pins where user_id=u and badge_id=p_badge_id;
   when 'pin' then
     if not exists(select from private.badge_pins where user_id=u and badge_id=p_badge_id) then
       select min(i) into free_slot from generate_series(1,5) i
       where not exists(select from private.badge_pins where user_id=u and slot=i);
       if free_slot is null then raise exception 'pin limit'; end if;
       insert into private.badge_pins values(u,free_slot,p_badge_id);
     end if;
   else raise invalid_parameter_value;
   end case;
 end if;
 return jsonb_build_object('hidden',coalesce((select hidden from private.badge_showcases where user_id=u),false),
 'ids',array(select badge_id from private.badge_pins where user_id=u order by slot));
end $$;
revoke all on function public.my_badge_pins(bigint,text,bigint) from public,anon;
grant execute on function public.my_badge_pins(bigint,text,bigint) to authenticated;
