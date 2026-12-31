// Only cache the public signed envelope. Android verifies it before use.
const limit = 64 * 1024;
const headers = { "Cache-Control": "no-store", "X-Content-Type-Options": "nosniff" };
const failure = status => new Response(null, { status, headers });

async function readEnvelope(response) {
  if (Number(response.headers.get("Content-Length")) > limit) {
    await response.body?.cancel();
    return null;
  }
  const reader = response.body.getReader();
  const bytes = new Uint8Array(limit);
  let size = 0;
  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    if (size + value.length > limit) {
      await reader.cancel();
      return null;
    }
    bytes.set(value, size);
    size += value.length;
  }
  const data = JSON.parse(new TextDecoder("utf-8", { fatal: true }).decode(bytes.subarray(0, size)));
  if (typeof data?.signature !== "string" || !data.signature ||
      typeof data.payload !== "string" || !data.payload) return null;
  const envelope = JSON.parse(data.payload);
  if (!Number.isSafeInteger(envelope?.revision) || !Number.isSafeInteger(envelope.expires)
      || envelope.expires <= Date.now()) return null;
  return { signature: data.signature, payload: data.payload };
}

export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    if (request.method !== "GET" || url.pathname !== "/update.json" || url.search)
      return failure(404);
    const key = new Request(url.origin + "/update.json");
    const cached = await caches.default.match(key).catch(() => null);
    if (cached) return cached;
    const upstream = await fetch("https://xoxkwidmrxtyhqnnvzxf.supabase.co/functions/v1/telegyou-updates", {
      redirect: "error",
      signal: AbortSignal.timeout(8000),
      headers: { Accept: "application/json", "User-Agent": "Telegyou-Updates" }
    }).catch(() => null);
    if (upstream?.status !== 200) return failure(503);
    const manifest = await readEnvelope(upstream).catch(() => null);
    if (!manifest) return failure(502);
    const response = Response.json(manifest, {
      headers: { ...headers, "Cache-Control": "public, max-age=60" }
    });
    ctx.waitUntil(caches.default.put(key, response.clone()).catch(() => {}));
    return response;
  }
};
