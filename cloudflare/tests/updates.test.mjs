import test from "node:test";
import assert from "node:assert/strict";
import updates from "../src/updates.mjs";
import edge from "../src/worker.mjs";

test("only cache valid public envelopes and reuse the cached response", async t => {
  let hit;
  const response = {signature:"test",payload:JSON.stringify({revision:5,expires:Date.now()+60000,release:null})};
  const endpoint = new Request("https://example.org/update.json",{headers:{Authorization:"private"}});
  globalThis.caches = {default:{
    match:async () => hit?.clone(),
    put:async (_, value) => {hit=value;}
  }};
  t.after(()=>{delete globalThis.caches;});
  const ctx={waitUntil(){}};
  let body;
  const mock = t.mock.method(globalThis,"fetch",async (_,options)=>{
    assert.equal(options.redirect,"error");
    assert.equal(new Headers(options.headers).has("Authorization"),false);
    return Response.json(body);
  });
  for (body of [null,{}, {...response, payload:"{}"}, {...response, signature:"x".repeat(65537)}]) {
    const res=await updates.fetch(endpoint,{},ctx);
    assert.equal(res.status,502);
    assert.equal(res.headers.get("Cache-Control"),"no-store");
    assert.equal(hit,undefined);
  }
  body={...response,publicKey:"ignored"};
  for(let i=0;i<2;i++) assert.deepEqual(await (await updates.fetch(endpoint,{},ctx)).json(),response);
  assert.equal(mock.mock.callCount(),5);
});

test("private administrative responses cannot be cached",async()=>{
  const res=await edge.fetch(new Request("https://example.org/v1/admin/backups"),{},{});
  assert.equal(res.status,403);
  assert.equal(res.headers.get("Cache-Control"),"no-store");
  assert.equal(res.headers.get("X-Content-Type-Options"),"nosniff");
});
