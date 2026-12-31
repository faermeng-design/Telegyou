import test from 'node:test';
import assert from 'node:assert/strict';
import worker from '../src/worker.mjs';

const env = {
  SUPABASE_URL: 'https://db.example',
  SUPABASE_PUBLISHABLE_KEY: 'public',
  SUPABASE_EDGE_TOKEN: 'fixture',
};
const ctx = { waitUntil() {} };
const invoke = (path, method, token, bindings = env) => worker.fetch(
  new Request('https://edge.example/v1/' + path, {
    method, headers: token ? { Authorization: 'Bearer ' + token } : {},
  }), bindings, ctx);

test('appearance shares the snapshot and changes its validator only when content changes', async t => {
  globalThis.caches = { default: { match: async () => null, put: async () => {} } };
  t.after(() => { delete globalThis.caches; });
  let s = 'silver', time = 0;
  t.mock.method(globalThis, 'fetch', async () => Response.json({
    generated_at: String(++time), appearance: { 125: { s } }, user_quest_rewards: ['private'],
  }));
  const first = await invoke('snapshot', 'GET');
  const data = await first.json();
  assert.deepEqual(data.appearance, { 125: { s } });
  assert.equal(data.user_quest_rewards, undefined);
  const etag = first.headers.get('etag');
  assert.ok(etag);
  assert.equal((await invoke('snapshot','GET')).headers.get('etag'), etag);
  s = 'ocean';
  assert.notEqual((await invoke('snapshot','GET')).headers.get('etag'), etag);
});

test('both backup routes authorize before export, and never cache user data', async t => {
  const backup = { tables: { badges: [{}], user_quest_rewards: [{uid:42,style:'iris'}] }, counts: { badges:1 } };
  let exports = 0, reads = 0;
  t.mock.method(globalThis,'fetch', async (url, init) => {
    if (url.endsWith('/test-quest')) return Response.json({is_admin:init.headers.Authorization === 'Bearer owner'});
    assert.ok(url.endsWith('/rpc/edge_backup_export'));
    assert.equal(init.headers['X-Telegyou-Edge-Token'],'fixture');
    exports++;
    return Response.json(backup);
  });
  const bindings = { ...env, BACKUP_DB: {prepare() {
    reads++;
    return { first: async () => ({id:1,payload_json:JSON.stringify(backup)}) };
  }}};
  for (const [endpoint,method] of [['latest','GET'],['supabase','POST']]) {
    const path = 'admin/backups/'+endpoint;
    for (const token of [null,'other']) {
      assert.equal((await invoke(path,method,token,bindings)).status,403);
    }
    assert.equal(reads,0);
    assert.equal(exports,0);
    const response = await invoke(path,method,'owner',bindings);
    assert.equal(response.headers.get('cache-control'),'private, no-store');
    assert.deepEqual(await response.json(),backup);
    assert.equal(reads,endpoint==='latest'?1:0);
    assert.equal(exports,endpoint==='supabase'?1:0);
    reads=0;
  }
});

test('D1 export includes all four mirror tables and a lightweight index', async t => {
  t.mock.method(globalThis,'fetch', async (url, init) =>
    Response.json({is_admin:init.headers.Authorization === 'Bearer owner'}));
  let batches = 0;
  const bindings = {...env, BACKUP_DB:{
    prepare: sql => sql,
    batch: async queries => {
      batches++;
      assert.equal(queries.length,5);
      assert.doesNotMatch(queries[4],/payload_json|\*/);
      return queries.map(() => ({success:true, results:[{}]}));
    },
  }};
  const path = 'admin/backups/mirror';
  assert.equal((await invoke(path,'GET','other',bindings)).status,403);
  assert.equal(batches,0);
  const response = await invoke(path,'GET','owner',bindings);
  assert.equal(response.headers.get('cache-control'),'private, no-store');
  assert.deepEqual((await response.json()).counts, {
    mirror_state:1,mirror_telegram_profiles:1,mirror_telegram_entitlements:1,
    mirror_telegram_quests:1,snapshot_index:1,
  });
});

test('missing bundled goal art comes from a pinned revision and is cached', async t => {
  let cached;
  globalThis.caches = {default:{ match:async () => cached?.clone(), put:async (key,v) => {cached=v;} }};
  t.after(() => { delete globalThis.caches; });
  const mock = t.mock.method(globalThis,'fetch', async url => {
    assert.match(url, /^https:\/\/raw\.githubusercontent\.com\/faermeng-design\/Telegyou\/[a-f0-9]{40}\/cloudflare\/public\/static\/badges\/models\/million_messages_v1\.glb$/);
    return new Response('model');
  });
  const bindings={ASSETS:{fetch:async()=>new Response(null,{status:404})}};
  for(let i=0;i<2;i++) {
    const res=await worker.fetch(new Request('https://edge.example/static/badges/models/million_messages_v1.glb'),bindings,ctx);
    assert.equal(res.headers.get('Content-Type'),'model/gltf-binary');
    assert.equal(await res.text(),'model');
  }
  assert.equal(mock.mock.callCount(),1);
});
