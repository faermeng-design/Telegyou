import test from "node:test";
import assert from "node:assert/strict";
import worker from "../src/catalog-control.mjs";
test("public catalog control shares cached reads, preserves disabled state and rejects writes",async()=>{
 const original=globalThis.fetch;
 let calls=0,stored;
 globalThis.caches={default:{
  match:async()=>stored?.clone(),
  put:async(key,response)=>{assert.equal(response.headers.get("Cache-Control"),"public,max-age=30");stored=response.clone();}
 }};
 globalThis.fetch=async(url,options)=>{
  calls++;assert.equal(options.redirect,"manual");
  return Response.json({enabled:false,revision:2});
 };
 try {
  const req=new Request("https://telegyou-catalog.faermeng.workers.dev/");
  const responses=await Promise.all([worker.fetch(req),worker.fetch(req)]);
  for(const response of responses) {
   assert.equal(response.headers.get("Cache-Control"),"no-store");
   assert.deepEqual(await response.json(),{enabled:false,revision:2});
  }
  assert.equal(calls,1);
  assert.deepEqual(await (await worker.fetch(req)).json(),{enabled:false,revision:2});
  assert.equal(calls,1);
  assert.equal((await worker.fetch(new Request(req,{method:"POST"}))).status,404);
  stored=undefined;
  globalThis.fetch=async()=>new Response("bad",{status:503});
  assert.equal((await worker.fetch(req)).status,503);
  assert.equal(stored,undefined);
 } finally {globalThis.fetch=original;delete globalThis.caches;}
});
