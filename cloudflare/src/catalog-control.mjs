// Public read-only catalog switch. Owner writes always go directly to Supabase.
const origin = "https://xoxkwidmrxtyhqnnvzxf.supabase.co/functions/v1/telegyou-catalog-control";
const key = new Request("https://telegyou-catalog.faermeng.workers.dev/");
let pending;
const output = response => new Response(response.body, {status: response.status,
    headers: {"Content-Type":"application/json","Cache-Control":"no-store","X-Content-Type-Options":"nosniff"}});
async function load(cache) {
    const upstream = await fetch(origin, {signal:AbortSignal.timeout(8000),redirect:"manual"});
    if (!upstream.ok || Number(upstream.headers.get("content-length")) > 4096) throw Error("Unavailable");
    const text = await upstream.text();
    if(text.length > 4096)throw Error("Too large");
    const data = JSON.parse(text);
    if(typeof data.enabled!=="boolean" || !Number.isSafeInteger(data.revision))throw Error("Invalid control");
    const stored = new Response(JSON.stringify({enabled:data.enabled,revision:data.revision}),
        {headers:{"Content-Type":"application/json","Cache-Control":"public,max-age=30"}});
    await cache.put(key,stored.clone());
    return stored;
}
export default {
    async fetch(request,env,ctx) {
        if(request.method!=="GET" || new URL(request.url).pathname!=="/")
            return new Response(null,{status:404});
        try {
            const cache=caches.default;
            const hit=await cache.match(key);
            if(hit)return output(hit);
            if(!pending)pending=load(cache).finally(()=>{pending=undefined;});
            return output((await pending).clone());
        } catch {
            return new Response('{"error":"temporarily_unavailable"}',
                {status:503,headers:{"Content-Type":"application/json","Cache-Control":"no-store"}});
        }
    }
};
