import { createClient } from "npm:@supabase/supabase-js@2";
const db=createClient(Deno.env.get("SUPABASE_URL")!,Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!,{auth:{persistSession:false}});
const headers={"content-type":"application/json","cache-control":"no-store","access-control-allow-origin":"*"};
const reply=(body:unknown,status=200)=>new Response(JSON.stringify(body),{status,headers});
const identity="https://br-old-surf-bgsj6xs8-telegyou.compute.c-9.eu-central-1.aws.neon.tech/functions/v1/test-quest";
Deno.serve(async req=>{
 try {
  if(req.method==="OPTIONS")return new Response(null,{headers:{...headers,"access-control-allow-headers":"authorization,content-type","access-control-allow-methods":"GET,POST,OPTIONS"}});
  if(req.method==="POST"){
   const authorization=req.headers.get("authorization")||"";
   if(!/^Bearer tg1_[a-f0-9]{64}$/.test(authorization))return reply({error:"unauthorized"},401);
   const verified=await fetch(identity,{method:"POST",headers:{authorization,"content-type":"application/json"},body:JSON.stringify({action:"account_identity"}),signal:AbortSignal.timeout(10000)});
   if(!verified.ok)return reply({error:"unauthorized"},401);
   const user=await verified.json();
   if(user.telegram_user_id!=="8512557198" || user.is_admin!==true)return reply({error:"forbidden"},403);
   const body=await req.json();
   if(typeof body.enabled!=="boolean" || !Number.isSafeInteger(body.revision))return reply({error:"invalid_request"},400);
   const {data,error}=await db.from("telegyou_catalog_control").update({enabled:body.enabled,revision:body.revision+1,changed_at:new Date().toISOString()}).eq("id",1).eq("revision",body.revision).select("enabled,revision").maybeSingle();
   if(error)throw error;
   if(!data)return reply({error:"conflict"},409);
   return reply(data);
  }
  if(req.method!=="GET")return reply({error:"method_not_allowed"},405);
  const {data,error}=await db.from("telegyou_catalog_control").select("enabled,revision").eq("id",1).single();
  if(error)throw error;
  return reply(data);
 }catch{return reply({error:"temporarily_unavailable"},503)}
});
