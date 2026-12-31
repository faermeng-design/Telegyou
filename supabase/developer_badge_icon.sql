-- The original Telegyou plane with a gear is served as PNG.
update public.badges
set icon_url = 'https://telegyou-edge.faermeng.workers.dev/static/badges/developer.png?v=6'
where name = 'developer' and split_part(icon_url, '?', 1) like '%/badges/developer.svg';
