import { PGlite } from '@electric-sql/pglite'
import { readFileSync } from 'node:fs'
import assert from 'node:assert/strict'
const db = new PGlite()
await db.exec(`create role anon; create role authenticated; create schema private; create schema auth;
create function auth.uid() returns int language sql as $$select current_setting('test.uid')::int$$;
create table private.message_goal(telegram_user_id bigint,progress integer,ticket uuid);
insert into private.message_goal values(102,1100,gen_random_uuid());
create table profile_links(telegram_user_id bigint primary key,auth_user_id int);
create table badge_admins(telegram_user_id bigint);
create table quest_definitions(id text primary key,title text,description text,event_type text,
  target_count int,reward_type text,reward_value text,reward_label text,enabled boolean);
create table quest_progress(auth_user_id int,quest_id text,progress int,updated_at timestamptz,completed_at timestamptz);
create table user_quest_rewards(auth_user_id int,quest_id text,reward_type text,reward_value text);
create function public_edge_snapshot() returns jsonb language sql as $$select '{}'::jsonb$$;
create function edge_backup_export() returns jsonb language sql as $$select '{"counts":{},"tables":{}}'::jsonb$$;
insert into profile_links values(101,1),(102,2); insert into badge_admins values(101);
insert into quest_progress values(2,'nick_iris',49);
insert into user_quest_rewards values(2,'unrelated','fx','nick:iris');
set test.uid='2';`)
await db.exec(readFileSync(new URL('../appearance.sql',import.meta.url),'utf8'))
const query=async sql=>(await db.query('select '+sql+' as data')).rows[0].data
const rpc=args=>query('appearance_control('+args+')')
await db.exec(`insert into quest_progress values(2,'nick_neon',50,now(),now());
  update quest_progress set progress=50,completed_at=now(),updated_at=now() where quest_id='nick_neon';
  insert into quest_progress values(2,'nick_aurora',13,now()-interval '1 day',null);
  update quest_progress set progress=50,updated_at=now() where quest_id='nick_aurora';`)
assert.equal(await query("(select progress from quest_progress where quest_id='nick_neon')"),1)
assert.equal(await query("(select completed_at is null from quest_progress where quest_id='nick_neon')"),true)
assert.equal(await query("(select completed_at is not null from quest_progress where quest_id='nick_aurora')"),true)
await db.exec('set role authenticated')
const initial=await rpc("'inventory'")
assert.deepEqual(['iris','ocean','sunset'].map(id=>initial.designs[id].target),[50,100,500])
assert.equal(initial.designs.iris.progress,49)
assert.equal(initial.designs.iris.owned,false)
assert.deepEqual(Object.keys(initial.designs).sort(),['aurora','iris','neon','ocean','silver','sunset'])
assert.deepEqual((await query('public_edge_snapshot()')).appearance,{})
for (const id of ['iris','unknown','#00000','#zzzzzz','#00ff0000','blue','']) {
  await assert.rejects(rpc(`'equip','${id}'`))
}
await db.exec("set test.uid='3'")
await assert.rejects(rpc("'inventory'"))
await db.exec("set test.uid='1'")
await assert.rejects(rpc("'grant','silver'"))
await assert.rejects(rpc("'equip','silver'"))
await db.exec("set test.uid='2'")
for (const color of ['#000000','#ffffff','#ab32Fd']) {
  assert.equal((await rpc(`'equip','${color}'`)).active.s,color.toUpperCase())
}
const layout=Array(5).fill([0,1000,1600])
await rpc(`'layout',null,'${JSON.stringify(layout)}'`)
for(const bad of [[],[0,1001,600],[0,10,599],[null,1,800],['1',0,1000],[0,12,1601]]) {
  await assert.rejects(rpc(`'layout',null,'${JSON.stringify(Array(5).fill(bad))}'`))
}
assert.deepEqual((await query('public_edge_snapshot()')).appearance,{'102':{s:'#AB32FD',p:layout}})
await db.exec(`reset role;
  insert into user_quest_rewards select 2,id,reward_type,reward_value from quest_definitions;
  set role authenticated;`)
for (const id of Object.keys(initial.designs)) {
  const result=await rpc(`'equip','${id}'`)
  assert.equal(result.designs[id].owned,true)
  assert.deepEqual(result.active,{s:id,p:layout})
}
await db.exec("set test.uid='1'")
await assert.rejects(rpc("'equip','iris'"))
await db.exec("set test.uid='2'")
await assert.rejects(query('edge_backup_export()'))
await db.exec('set role anon')
const backup=await query('edge_backup_export()')
assert.equal(backup.counts.appearance,1)
assert.deepEqual(backup.tables.message_goal,[{telegram_user_id:102,progress:1100}])
assert.equal((await query('public_edge_snapshot()')).message_goal,undefined)
await assert.rejects(rpc("'inventory'"))
await db.exec('set role authenticated')
assert.deepEqual((await rpc("'equip'")).active,{p:layout})
await rpc("'layout'")
assert.deepEqual((await query('public_edge_snapshot()')).appearance,{})
await db.close()
console.log('SQL ok')
