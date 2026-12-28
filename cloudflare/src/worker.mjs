// Telegyou Edge Worker: public badge/catalog/stats cache, static & storage CDN proxy,
// profile banner read-cache proxy, and automated off-site Supabase -> D1 backup engine.

const CORS_HEADERS = {
  "X-Content-Type-Options": "nosniff",
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, if-none-match",
  "Access-Control-Allow-Methods": "GET, HEAD, POST, OPTIONS",
};

const SNAPSHOT_CACHE_KEY = "https://telegyou-edge.internal/cache/v1/snapshot";
const STATIC_BADGE_FILES = new Set([
  "developer.png",
  "developer.svg",
  "iconartist.png",
  "iconartist.svg",
  "iconartist2.png",
  "iconartist_anim.webp",
  "mainchannel.png",
  "mainchannel.svg",
  "owner.png",
  "owner.svg",
  "telegyou_notify.png",
  "tester.png",
  "end_2026.png",
  "end_2026.svg",
  "models/end_2026_v1.glb",
  "models/developer_v1.glb",
  "models/official_v1.glb",
  "million_messages.png",
  "models/million_messages_v1.glb",
  "models/owner_v1.glb",
  "models/beta_tester_v4.glb",
]);

function jsonResponse(body, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      ...CORS_HEADERS,
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      ...extraHeaders,
    },
  });
}

async function sha256Hex(text) {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text));
  return Array.from(new Uint8Array(digest), (b) => b.toString(16).padStart(2, "0")).join("");
}

async function timingSafeTokenEqual(provided, expected) {
  if (!provided || !expected) return false;
  const enc = new TextEncoder();
  const [a, b] = await Promise.all([
    crypto.subtle.digest("SHA-256", enc.encode(provided)),
    crypto.subtle.digest("SHA-256", enc.encode(expected)),
  ]);
  return crypto.subtle.timingSafeEqual(a, b);
}

function rewriteAssetUrl(rawUrl, env) {
  if (!rawUrl || typeof rawUrl !== "string") return "";
  const edgeOrigin = (env.EDGE_PUBLIC_ORIGIN || "https://telegyou-edge.faermeng.workers.dev").replace(/\/+$/, "");
  const supaBase = (env.SUPABASE_URL || "").replace(/\/+$/, "");
  const badgePrefix = `${supaBase}/storage/v1/object/public/badge-assets/badges/`;
  if (supaBase && rawUrl.startsWith(badgePrefix)) {
    const file = rawUrl.slice(badgePrefix.length);
    if (STATIC_BADGE_FILES.has(file) || /^models\/[A-Za-z0-9_.-]+\.glb$/.test(file)) {
      return `${edgeOrigin}/static/badges/${file}`;
    }
    return `${edgeOrigin}/assets/badge-assets/badges/${file}`;
  }
  const publicStoragePrefix = `${supaBase}/storage/v1/object/public/`;
  if (supaBase && rawUrl.startsWith(publicStoragePrefix)) {
    return `${edgeOrigin}/assets/${rawUrl.slice(publicStoragePrefix.length)}`;
  }
  return rawUrl;
}

function normalizeSnapshot(raw, env) {
  const edgeOrigin = (env.EDGE_PUBLIC_ORIGIN || "https://telegyou-edge.faermeng.workers.dev").replace(/\/+$/, "");
  const catalog = {};
  if (raw && raw.catalog && typeof raw.catalog === "object") {
    for (const [key, badge] of Object.entries(raw.catalog)) {
      if (!badge || typeof badge !== "object") continue;
      catalog[key] = {
        ...badge,
        icon_url: rewriteAssetUrl(badge.icon_url, env),
        model_url: badge.model_url ? rewriteAssetUrl(badge.model_url, env) : null,
        model_version: badge.model_version || null,
        model_sha256: badge.model_sha256 || null,
      };
    }
  }
  const banners = Array.isArray(raw?.community_banners)
    ? raw.community_banners.map((b) => ({
        banner_path: b.banner_path,
        created_at: b.created_at,
        image_url: `${edgeOrigin}/assets/banners/${b.banner_path}`,
      }))
    : [];
  const quests = Array.isArray(raw?.quests_catalog)
    ? raw.quests_catalog.map((q) => ({
        ...q,
        reward_icon_url: q.reward_icon_url ? rewriteAssetUrl(q.reward_icon_url, env) : null,
      }))
    : [];
  return {
    generated_at: raw?.generated_at || new Date().toISOString(),
    appearance: raw?.appearance || {},
    connected_users: Number(raw?.connected_users) || 0,
    catalog,
    user_badges: raw?.user_badges && typeof raw.user_badges === "object" ? raw.user_badges : {},
    entity_badges: raw?.entity_badges && typeof raw.entity_badges === "object" ? raw.entity_badges : {},
    community_banners: banners,
    quests_catalog: quests,
  };
}

async function fetchSnapshotFromSupabase(env) {
  const supaBase = env.SUPABASE_URL.replace(/\/+$/, "");
  const res = await fetch(`${supaBase}/rest/v1/rpc/public_edge_snapshot`, {
    redirect: "error",
    method: "POST",
    headers: {
      apikey: env.SUPABASE_PUBLISHABLE_KEY,
      Authorization: `Bearer ${env.SUPABASE_PUBLISHABLE_KEY}`,
      "Content-Type": "application/json",
    },
    body: "{}",
    signal: AbortSignal.timeout(8000),
  });
  if (!res.ok) {
    throw new Error(`supabase_snapshot_http_${res.status}`);
  }
  const raw = await res.json();
  return normalizeSnapshot(raw, env);
}

async function getCachedSnapshot(env, ctx, forceRefresh = false) {
  const cache = caches.default;
  const cacheReq = new Request(SNAPSHOT_CACHE_KEY, { method: "GET" });
  if (!forceRefresh) {
    const hit = await cache.match(cacheReq);
    if (hit) {
      const data = await hit.json();
      return {
        data,
        etag: hit.headers.get("ETag") || "",
        cacheStatus: "HIT",
      };
    }
  }

  try {
    const snapshot = await fetchSnapshotFromSupabase(env);
    const bodyText = JSON.stringify(snapshot);
    // generated_at is a freshness hint. It should not invalidate unchanged content.
    const content = JSON.stringify({ ...snapshot, generated_at: undefined });
    const etag = `W/"${(await sha256Hex(content)).slice(0, 16)}"`;
    const cacheResp = new Response(bodyText, {
      status: 200,
      headers: {
        "Content-Type": "application/json; charset=utf-8",
        "Cache-Control": "public, max-age=60, s-maxage=90, stale-while-revalidate=300",
        ETag: etag,
      },
    });
    ctx.waitUntil(cache.put(cacheReq, cacheResp));
    if (env.BACKUP_DB) {
      ctx.waitUntil(
        env.BACKUP_DB.prepare(
          `INSERT INTO mirror_state (key, value_json, updated_at) VALUES ('public_snapshot', ?1, datetime('now'))
           ON CONFLICT(key) DO UPDATE SET value_json = excluded.value_json, updated_at = excluded.updated_at
           WHERE json_remove(mirror_state.value_json, '$.generated_at') <> json_remove(excluded.value_json, '$.generated_at')`,
        )
          .bind(bodyText)
          .run()
          .catch((err) => {
            console.error(JSON.stringify({ message: "d1_snapshot_mirror_failed", error: String(err) }));
          }),
      );
    }
    return { data: snapshot, etag, cacheStatus: forceRefresh ? "REFRESHED" : "MISS" };
  } catch (err) {
    console.error(JSON.stringify({ message: "supabase_snapshot_failed", error: String(err) }));
    if (env.BACKUP_DB) {
      const fallback = await env.BACKUP_DB.prepare("SELECT value_json FROM mirror_state WHERE key = 'public_snapshot'").first();
      if (fallback?.value_json) {
        const parsed = JSON.parse(String(fallback.value_json));
        const etag = `W/"${(await sha256Hex(String(fallback.value_json))).slice(0, 16)}"`;
        return { data: parsed, etag, cacheStatus: "D1-FALLBACK" };
      }
    }
    throw err;
  }
}

// An existing ASSETS deployment may predate a new badge. Only resolve known
// packaged files, from the same immutable source revision as the Android build.
async function packagedBadge(file, ctx) {
  if (!STATIC_BADGE_FILES.has(file)) return null;
  const revision = "71112c50a7afdd4ef96d5cb2b9c7f348783a96a2";
  const key = new Request(`https://telegyou-edge.internal/packaged/${revision}/${file}`);
  const cached = await caches.default.match(key);
  if (cached) return cached;
  const source = `https://raw.githubusercontent.com/faermeng-design/Telegyou/${revision}/cloudflare/public/static/badges/${file}`;
  const res = await fetch(source, { redirect: "error", signal: AbortSignal.timeout(10000) });
  if (res.status !== 200) return null;
  const mime = {png:"image/png", svg:"image/svg+xml", webp:"image/webp", glb:"model/gltf-binary"};
  const result = new Response(res.body, {headers:{
    "Content-Type": mime[file.split(".").pop()],
    "Cache-Control": "public, max-age=86400, s-maxage=604800",
  }});
  ctx.waitUntil(caches.default.put(key, result.clone()));
  return result;
}

async function handleStorageAssetProxy(request, env, ctx, pathname) {
  const rel = pathname.slice("/assets/".length);
  if (!rel || rel.includes("..") || !/^(badge-assets|banners)\/[A-Za-z0-9_./-]+$/.test(rel)) {
    return jsonResponse({ error: "invalid_asset_path" }, 400);
  }
  const cache = caches.default;
  const cacheKey = new Request(`https://telegyou-edge.internal/cache/assets/${rel}`, { method: "GET" });
  const hit = await cache.match(cacheKey);
  if (hit) {
    const headers = new Headers(hit.headers);
    for (const [k, v] of Object.entries(CORS_HEADERS)) headers.set(k, v);
    headers.set("X-Telegyou-Cache", "HIT");
    return new Response(request.method === "HEAD" ? null : hit.body, { status: hit.status, headers });
  }

  const supaBase = env.SUPABASE_URL.replace(/\/+$/, "");
  const upstream = await fetch(`${supaBase}/storage/v1/object/public/${rel}`, {
    redirect: "error",
    method: "GET",
    signal: AbortSignal.timeout(12000),
  });
  if (!upstream.ok) {
    return new Response(null, { status: upstream.status, headers: CORS_HEADERS });
  }
  const isGlb = rel.toLowerCase().endsWith(".glb");
  const isImmutable = rel.startsWith("banners/") || isGlb;
  const cc = isGlb
    ? "public, max-age=31536000, s-maxage=31536000, immutable"
    : isImmutable
      ? "public, max-age=86400, s-maxage=604800, immutable"
      : "public, max-age=3600, s-maxage=86400";
  const headers = new Headers();
  for (const [k, v] of Object.entries(CORS_HEADERS)) headers.set(k, v);
  headers.set(
    "Content-Type",
    isGlb ? "model/gltf-binary" : upstream.headers.get("Content-Type") || "application/octet-stream",
  );
  headers.set("Cache-Control", cc);
  const etag = upstream.headers.get("ETag");
  if (etag) headers.set("ETag", etag);

  const [streamForCache, streamForClient] = upstream.body
    ? upstream.body.tee()
    : [null, null];
  if (streamForCache) {
    const toCache = new Response(streamForCache, { status: 200, headers });
    ctx.waitUntil(cache.put(cacheKey, toCache));
  }
  headers.set("X-Telegyou-Cache", "MISS");
  return new Response(request.method === "HEAD" ? null : streamForClient, { status: 200, headers });
}

async function handleProfileBannerProxy(request, env, ctx, kind, userId) {
  if (!/^\d{1,19}$/.test(userId)) {
    return jsonResponse({ error: "invalid_user_id" }, 400);
  }
  const cache = caches.default;
  const path = `/${kind}/${userId}`;
  const cacheKey = new Request(`https://telegyou-edge.internal/cache/profile-banner${path}`, { method: "GET" });

  if (request.method === "POST") {
    await Promise.all([
      cache.delete(new Request(`https://telegyou-edge.internal/cache/profile-banner/b/${userId}`, { method: "GET" })),
      cache.delete(new Request(`https://telegyou-edge.internal/cache/profile-banner/bv/${userId}`, { method: "GET" })),
    ]);
    return jsonResponse({ invalidated: true, user_id: userId });
  }

  const hit = await cache.match(cacheKey);
  if (hit) {
    const headers = new Headers(hit.headers);
    for (const [k, v] of Object.entries(CORS_HEADERS)) headers.set(k, v);
    headers.set("X-Telegyou-Cache", "HIT");
    return new Response(request.method === "HEAD" ? null : hit.body, { status: hit.status, headers });
  }

  const origin = (env.LEGACY_BANNER_ORIGIN || "https://telegyou-banners.worcoutapptmwww.workers.dev").replace(/\/+$/, "");
  const upstream = await fetch(`${origin}${path}`, {
    redirect: "error",
    method: "GET",
    signal: AbortSignal.timeout(15000),
  });

  if (upstream.status === 404) {
    const notFoundHeaders = new Headers({
      ...CORS_HEADERS,
      "Cache-Control": "public, max-age=120, s-maxage=180",
    });
    ctx.waitUntil(cache.put(cacheKey, new Response("", { status: 404, headers: notFoundHeaders })));
    notFoundHeaders.set("X-Telegyou-Cache", "MISS");
    return new Response("", { status: 404, headers: notFoundHeaders });
  }

  if (!upstream.ok) {
    return new Response("", { status: upstream.status, headers: CORS_HEADERS });
  }

  const headers = new Headers(CORS_HEADERS);
  headers.set("Content-Type", upstream.headers.get("Content-Type") || (kind === "bv" ? "video/mp4" : "image/jpeg"));
  headers.set("Cache-Control", "public, max-age=180, s-maxage=300");
  const hasVideo = upstream.headers.get("X-Telegyou-Has-Video");
  if (hasVideo) headers.set("X-Telegyou-Has-Video", hasVideo);

  const [forCache, forClient] = upstream.body ? upstream.body.tee() : [null, null];
  if (forCache) {
    ctx.waitUntil(cache.put(cacheKey, new Response(forCache, { status: 200, headers })));
  }
  headers.set("X-Telegyou-Cache", "MISS");
  return new Response(request.method === "HEAD" ? null : forClient, { status: 200, headers });
}

async function verifySupabaseAdmin(request, env) {
  const auth = request.headers.get("Authorization") || "";
  if (!auth.startsWith("Bearer ")) return false;
  const supaBase = env.SUPABASE_URL.replace(/\/+$/, "");
  const res = await fetch(`${supaBase}/functions/v1/test-quest`, {
    redirect: "error",
    method: "POST",
    headers: {
      apikey: env.SUPABASE_PUBLISHABLE_KEY,
      Authorization: auth,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ action: "admin_status" }),
    signal: AbortSignal.timeout(8000),
  });
  if (!res.ok) return false;
  const data = await res.json().catch(() => null);
  return data?.is_admin === true;
}

async function exportSupabase(env) {
  if (!env.SUPABASE_EDGE_TOKEN) {
    throw new Error("supabase_edge_token_missing");
  }

  const supaBase = env.SUPABASE_URL.replace(/\/+$/, "");
  const res = await fetch(`${supaBase}/rest/v1/rpc/edge_backup_export`, {
    redirect: "error",
    method: "POST",
    headers: {
      apikey: env.SUPABASE_PUBLISHABLE_KEY,
      Authorization: `Bearer ${env.SUPABASE_PUBLISHABLE_KEY}`,
      "Content-Type": "application/json",
      "X-Telegyou-Edge-Token": env.SUPABASE_EDGE_TOKEN,
    },
    body: "{}",
    signal: AbortSignal.timeout(20000),
  });

  if (!res.ok) {
    const errBody = (await res.text().catch(() => "")).slice(0, 240);
    throw new Error(`edge_backup_export_http_${res.status}:${errBody}`);
  }

  const backup = await res.json();
  const tables = backup?.tables;
  const counts = backup?.counts;
  if (!tables || !counts || !Array.isArray(tables.badges) || tables.badges.length === 0) {
    throw new Error("backup_validation_failed_empty_catalog");
  }

  return backup;
}

async function runOffsiteBackup(env, triggerSource) {
  if (!env.BACKUP_DB) throw new Error("backup_db_binding_missing");
  const backup = await exportSupabase(env);
  const { tables, counts } = backup;
  // Guard against accidental destructive shrink if upstream ever returned truncated tables
  const prevRow = await env.BACKUP_DB.prepare(
    "SELECT id, exported_at, payload_sha256, counts_json FROM backup_snapshots ORDER BY id DESC LIMIT 1",
  ).first();
  if (prevRow?.counts_json) {
    const prevCounts = JSON.parse(String(prevRow.counts_json));
    const prevEnt = Number(prevCounts.telegram_entitlements) || 0;
    const nextEnt = Number(counts.telegram_entitlements) || 0;
    if (prevEnt > 0 && nextEnt === 0) {
      throw new Error("backup_safety_guard_blocked_zero_entitlements");
    }
  }

  const canonicalTablesJson = JSON.stringify(tables);
  const payloadSha = await sha256Hex(canonicalTablesJson);
  const fullPayloadText = JSON.stringify(backup);
  const payloadBytes = new TextEncoder().encode(fullPayloadText).byteLength;
  const exportedAt = String(backup.exported_at || new Date().toISOString());
  const countsText = JSON.stringify(counts);

  // Sync normalized D1 mirror tables so entitlements & quests are queryable per Telegram user
  const statements = [];
  const vaultProfiles = Array.isArray(tables.telegram_profile_vault) ? tables.telegram_profile_vault : [];
  for (const p of vaultProfiles) {
    if (!p?.telegram_user_id) continue;
    statements.push(
      env.BACKUP_DB.prepare(
        `INSERT INTO mirror_telegram_profiles (telegram_user_id, last_auth_user_id, username, active_badge_name, banner_path, updated_at)
         VALUES (?1, ?2, ?3, ?4, ?5, ?6)
         ON CONFLICT(telegram_user_id) DO UPDATE SET
           last_auth_user_id = excluded.last_auth_user_id,
           username = COALESCE(excluded.username, mirror_telegram_profiles.username),
           active_badge_name = excluded.active_badge_name,
           banner_path = COALESCE(excluded.banner_path, mirror_telegram_profiles.banner_path),
           updated_at = excluded.updated_at`,
      ).bind(
        Number(p.telegram_user_id),
        p.last_auth_user_id || null,
        p.username || null,
        p.active_badge_name || null,
        p.banner_path || null,
        p.updated_at || exportedAt,
      ),
    );
  }

  const vaultEntitlements = Array.isArray(tables.telegram_entitlements) ? tables.telegram_entitlements : [];
  for (const e of vaultEntitlements) {
    if (!e?.telegram_user_id || !e?.item_type || !e?.item_key) continue;
    statements.push(
      env.BACKUP_DB.prepare(
        `INSERT INTO mirror_telegram_entitlements
         (telegram_user_id, item_type, item_key, source, label, icon_url, metadata_json, granted_at, revoked_at, updated_at)
         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10)
         ON CONFLICT(telegram_user_id, item_type, item_key) DO UPDATE SET
           source = excluded.source,
           label = COALESCE(excluded.label, mirror_telegram_entitlements.label),
           icon_url = COALESCE(excluded.icon_url, mirror_telegram_entitlements.icon_url),
           metadata_json = excluded.metadata_json,
           revoked_at = excluded.revoked_at,
           updated_at = excluded.updated_at`,
      ).bind(
        Number(e.telegram_user_id),
        String(e.item_type),
        String(e.item_key),
        e.source ? String(e.source) : "system",
        e.label ? String(e.label) : null,
        e.icon_url ? String(e.icon_url) : null,
        JSON.stringify(e.metadata || {}),
        e.granted_at || exportedAt,
        e.revoked_at || null,
        e.updated_at || exportedAt,
      ),
    );
  }

  const vaultQuests = Array.isArray(tables.telegram_quest_vault) ? tables.telegram_quest_vault : [];
  for (const q of vaultQuests) {
    if (!q?.telegram_user_id || !q?.quest_id) continue;
    statements.push(
      env.BACKUP_DB.prepare(
        `INSERT INTO mirror_telegram_quests (telegram_user_id, quest_id, progress, completed_at, updated_at)
         VALUES (?1, ?2, ?3, ?4, ?5)
         ON CONFLICT(telegram_user_id, quest_id) DO UPDATE SET
           progress = MAX(mirror_telegram_quests.progress, excluded.progress),
           completed_at = COALESCE(mirror_telegram_quests.completed_at, excluded.completed_at),
           updated_at = excluded.updated_at`,
      ).bind(
        Number(q.telegram_user_id),
        String(q.quest_id),
        Number(q.progress) || 0,
        q.completed_at || null,
        q.updated_at || exportedAt,
      ),
    );
  }

  // Execute D1 mirror batch in chunks of 50 statements
  for (let i = 0; i < statements.length; i += 50) {
    await env.BACKUP_DB.batch(statements.slice(i, i + 50));
  }

  // Deduplicate identical cron snapshots within the same UTC calendar day
  const sameDay =
    prevRow &&
    String(prevRow.payload_sha256) === payloadSha &&
    String(prevRow.exported_at || "").slice(0, 10) === exportedAt.slice(0, 10);

  let snapshotId = prevRow ? Number(prevRow.id) : 0;
  let storedNewSnapshot = false;

  if (!sameDay || triggerSource === "admin") {
    const ins = await env.BACKUP_DB.prepare(
      `INSERT INTO backup_snapshots (exported_at, trigger_source, payload_sha256, payload_bytes, counts_json, payload_json)
       VALUES (?1, ?2, ?3, ?4, ?5, ?6)`,
    )
      .bind(exportedAt, triggerSource, payloadSha, payloadBytes, countsText, fullPayloadText)
      .run();
    snapshotId = Number(ins.meta?.last_row_id || snapshotId);
    storedNewSnapshot = true;

    // Retention: keep latest 56 snapshots (~14 days @ 6h) PLUS the latest snapshot of each day for 180 days
    await env.BACKUP_DB.prepare(
      `DELETE FROM backup_snapshots
       WHERE id NOT IN (
         SELECT id FROM backup_snapshots ORDER BY id DESC LIMIT 56
       )
       AND id NOT IN (
         SELECT MAX(id) FROM backup_snapshots
         WHERE exported_at >= datetime('now', '-180 days')
         GROUP BY substr(exported_at, 1, 10)
       )`,
    ).run();
  }

  await env.BACKUP_DB.prepare(
    "INSERT INTO mirror_state (key, value_json, updated_at) VALUES ('last_backup_status', ?1, datetime('now')) ON CONFLICT(key) DO UPDATE SET value_json = excluded.value_json, updated_at = excluded.updated_at",
  )
    .bind(
      JSON.stringify({
        snapshot_id: snapshotId,
        exported_at: exportedAt,
        trigger_source: triggerSource,
        stored_new_snapshot: storedNewSnapshot,
        payload_sha256: payloadSha,
        payload_bytes: payloadBytes,
        counts,
        cleanup: backup.cleanup || {},
      }),
    )
    .run();

  const totalRow = await env.BACKUP_DB.prepare("SELECT COUNT(*) AS total FROM backup_snapshots").first();
  console.log(
    JSON.stringify({
      message: "offsite_backup_completed",
      trigger_source: triggerSource,
      snapshot_id: snapshotId,
      stored_new_snapshot: storedNewSnapshot,
      payload_bytes: payloadBytes,
      total_snapshots: Number(totalRow?.total) || 1,
      counts,
    }),
  );

  return {
    ok: true,
    snapshot_id: snapshotId,
    exported_at: exportedAt,
    stored_new_snapshot: storedNewSnapshot,
    payload_sha256: payloadSha,
    payload_bytes: payloadBytes,
    total_snapshots: Number(totalRow?.total) || 1,
    counts,
    cleanup: backup.cleanup || {},
  };
}

export default {
  async fetch(request, env, ctx) {
    if (request.method === "OPTIONS") {
      return new Response("ok", { status: 200, headers: CORS_HEADERS });
    }

    const url = new URL(request.url);
    const pathname = url.pathname;

    try {
      if (pathname === "/" || pathname === "/health") {
        return jsonResponse({ ok: true, service: "telegyou-edge" });
      }

      if (pathname.startsWith("/static/")) {
        if (request.method !== "GET" && request.method !== "HEAD") {
          return jsonResponse({ error: "method_not_allowed" }, 405);
        }
        const isGlb = pathname.toLowerCase().endsWith(".glb");
        {
          let assetResp = env.ASSETS ? await env.ASSETS.fetch(request) : null;
          if ((!assetResp || assetResp.status === 404) && pathname.startsWith("/static/badges/")) {
            assetResp = await packagedBadge(pathname.slice("/static/badges/".length), ctx);
          }
          if (assetResp && assetResp.status !== 404) {
            const headers = new Headers(assetResp.headers);
            for (const [k, v] of Object.entries(CORS_HEADERS)) headers.set(k, v);
            if (isGlb) {
              headers.set("Content-Type", "model/gltf-binary");
              headers.set("Cache-Control", "public, max-age=31536000, s-maxage=31536000, immutable");
            } else {
              headers.set("Cache-Control", "public, max-age=86400, s-maxage=604800");
            }
            return new Response(request.method === "HEAD" ? null : assetResp.body, {
              status: assetResp.status,
              headers,
            });
          }
        }
        if (pathname.startsWith("/static/badges/")) {
          const file = pathname.slice("/static/badges/".length);
          return handleStorageAssetProxy(request, env, ctx, `/assets/badge-assets/badges/${file}`);
        }
      }

      if (pathname.startsWith("/assets/")) {
        if (request.method !== "GET" && request.method !== "HEAD") {
          return jsonResponse({ error: "method_not_allowed" }, 405);
        }
        return await handleStorageAssetProxy(request, env, ctx, pathname);
      }

      const bannerInvalidateMatch = pathname.match(/^\/b\/(\d{1,19})\/invalidate$/);
      if (bannerInvalidateMatch && request.method === "POST") {
        return await handleProfileBannerProxy(request, env, ctx, "b", bannerInvalidateMatch[1]);
      }

      const bannerMatch = pathname.match(/^\/(b|bv)\/(\d{1,19})$/);
      if (bannerMatch && (request.method === "GET" || request.method === "HEAD")) {
        return await handleProfileBannerProxy(request, env, ctx, bannerMatch[1], bannerMatch[2]);
      }

      if ((pathname === "/v1/snapshot" || pathname === "/v1/badges/snapshot") && request.method === "GET") {
        const { data, etag, cacheStatus } = await getCachedSnapshot(env, ctx, false);
        const inm = request.headers.get("If-None-Match");
        if (inm && etag && inm === etag) {
          return new Response(null, {
            status: 304,
            headers: {
              ...CORS_HEADERS,
              ETag: etag,
              "Cache-Control": "public, max-age=60, s-maxage=90, stale-while-revalidate=300",
              "X-Telegyou-Cache": cacheStatus,
            },
          });
        }
        return jsonResponse(data, 200, {
          ETag: etag,
          "Cache-Control": "public, max-age=60, s-maxage=90, stale-while-revalidate=300",
          "X-Telegyou-Cache": cacheStatus,
        });
      }

      if (pathname === "/v1/badges/invalidate" && request.method === "POST") {
        await caches.default.delete(new Request(SNAPSHOT_CACHE_KEY, { method: "GET" }));
        ctx.waitUntil(
          getCachedSnapshot(env, ctx, true).catch((err) => {
            console.error(JSON.stringify({ message: "snapshot_rewarm_failed", error: String(err) }));
          }),
        );
        return jsonResponse({ invalidated: true });
      }

      if (pathname === "/v1/badges/lookup" && request.method === "GET") {
        const { data, cacheStatus } = await getCachedSnapshot(env, ctx, false);
        const uids = (url.searchParams.get("uids") || "")
          .split(",")
          .map((s) => s.trim())
          .filter((s) => /^\d{1,19}$/.test(s))
          .slice(0, 100);
        const entities = (url.searchParams.get("entities") || "")
          .split(",")
          .map((s) => s.trim().replace(/^@+/, "").toLowerCase())
          .filter((s) => /^[a-z0-9_]{4,32}$/.test(s))
          .slice(0, 100);
        const users = {};
        for (const uid of uids) {
          const bName = data.user_badges?.[uid];
          users[uid] = bName && data.catalog?.[bName] ? data.catalog[bName] : null;
        }
        const entOut = {};
        for (const ent of entities) {
          const bName = data.entity_badges?.[ent];
          entOut[ent] = bName && data.catalog?.[bName] ? data.catalog[bName] : null;
        }
        return jsonResponse(
          { users, entities: entOut },
          200,
          { "Cache-Control": "public, max-age=60, s-maxage=90", "X-Telegyou-Cache": cacheStatus },
        );
      }

      const profileMatch = pathname.match(/^\/v1\/badges\/profile\/(\d{1,19})$/);
      if (profileMatch && request.method === "GET") {
        const { data, cacheStatus } = await getCachedSnapshot(env, ctx, false);
        const bName = data.user_badges?.[profileMatch[1]];
        const badge = bName && data.catalog?.[bName] ? data.catalog[bName] : null;
        return jsonResponse(
          { badge },
          200,
          { "Cache-Control": "public, max-age=60, s-maxage=90", "X-Telegyou-Cache": cacheStatus },
        );
      }

      const entityMatch = pathname.match(/^\/v1\/badges\/entity\/([A-Za-z0-9_]{4,32})$/);
      if (entityMatch && request.method === "GET") {
        const { data, cacheStatus } = await getCachedSnapshot(env, ctx, false);
        const key = entityMatch[1].toLowerCase();
        const bName = data.entity_badges?.[key];
        const badge = bName && data.catalog?.[bName] ? data.catalog[bName] : null;
        return jsonResponse(
          { badge },
          200,
          { "Cache-Control": "public, max-age=60, s-maxage=90", "X-Telegyou-Cache": cacheStatus },
        );
      }

      if (pathname === "/v1/stats" && request.method === "GET") {
        const { data, cacheStatus } = await getCachedSnapshot(env, ctx, false);
        return jsonResponse(
          { connected_users: data.connected_users, generated_at: data.generated_at },
          200,
          { "Cache-Control": "public, max-age=60, s-maxage=90", "X-Telegyou-Cache": cacheStatus },
        );
      }

      if (pathname === "/v1/community-banners" && request.method === "GET") {
        const { data, cacheStatus } = await getCachedSnapshot(env, ctx, false);
        return jsonResponse(
          { banners: data.community_banners || [] },
          200,
          { "Cache-Control": "public, max-age=60, s-maxage=90", "X-Telegyou-Cache": cacheStatus },
        );
      }

      if (pathname === "/v1/internal/run-backup" && request.method === "POST") {
        const headerToken = request.headers.get("X-Telegyou-Edge-Token") || "";
        if (!(await timingSafeTokenEqual(headerToken, env.SUPABASE_EDGE_TOKEN || ""))) {
          return jsonResponse({ error: "unauthorized" }, 401);
        }
        const summary = await runOffsiteBackup(env, "manual");
        return jsonResponse(summary);
      }

      if (pathname === "/v1/admin/backup" && request.method === "POST") {
        if (!(await verifySupabaseAdmin(request, env))) {
          return jsonResponse({ error: "admin_required" }, 403);
        }
        const summary = await runOffsiteBackup(env, "admin");
        return jsonResponse(summary);
      }

      if (pathname === "/v1/admin/backups" && request.method === "GET") {
        if (!(await verifySupabaseAdmin(request, env))) {
          return jsonResponse({ error: "admin_required" }, 403);
        }
        const recent = await env.BACKUP_DB.prepare(
          "SELECT id, exported_at, trigger_source, payload_sha256, payload_bytes, counts_json, created_at FROM backup_snapshots ORDER BY id DESC LIMIT 15",
        ).all();
        const totalRow = await env.BACKUP_DB.prepare("SELECT COUNT(*) AS total FROM backup_snapshots").first();
        const entRow = await env.BACKUP_DB.prepare(
          "SELECT COUNT(*) AS active_entitlements FROM mirror_telegram_entitlements WHERE revoked_at IS NULL",
        ).first();
        const profRow = await env.BACKUP_DB.prepare("SELECT COUNT(*) AS profiles FROM mirror_telegram_profiles").first();
        return jsonResponse({
          ok: true,
          total_snapshots: Number(totalRow?.total) || 0,
          mirrored_profiles: Number(profRow?.profiles) || 0,
          mirrored_active_entitlements: Number(entRow?.active_entitlements) || 0,
          recent_snapshots: (recent.results || []).map((r) => ({
            ...r,
            counts: r.counts_json ? JSON.parse(String(r.counts_json)) : {},
            counts_json: undefined,
          })),
        });
      }

      if (pathname === "/v1/admin/backups/mirror" && request.method === "GET") {
        if (!(await verifySupabaseAdmin(request, env))) {
          return jsonResponse({ error: "admin_required" }, 403);
        }
        // One consistent batch. Historical payloads are deliberately excluded.
        const names = ["mirror_state", "mirror_telegram_profiles", "mirror_telegram_entitlements", "mirror_telegram_quests"];
        const queries = names.map(name => env.BACKUP_DB.prepare(`SELECT * FROM ${name}`));
        queries.push(env.BACKUP_DB.prepare(
          "SELECT id, exported_at, trigger_source, payload_sha256, payload_bytes, counts_json, created_at FROM backup_snapshots ORDER BY id"
        ));
        const rows = await env.BACKUP_DB.batch(queries);
        const tables = {}, counts = {};
        for (const [index, key] of [...names, "snapshot_index"].entries()) {
          if (!rows[index]?.success || !Array.isArray(rows[index].results)) throw new Error("mirror_export_failed");
          tables[key] = rows[index].results;
          counts[key] = tables[key].length;
        }
        return jsonResponse({ source: "d1", exported_at: new Date().toISOString(), tables, counts }, 200, {
          "Cache-Control": "private, no-store",
          "Content-Disposition": 'attachment; filename="telegyou-mirror.json"',
        });
      }

      if (pathname === "/v1/admin/backups/supabase" && request.method === "POST") {
        if (!(await verifySupabaseAdmin(request, env))) {
          return jsonResponse({ error: "admin_required" }, 403);
        }
        return jsonResponse(await exportSupabase(env), 200, {
          "Cache-Control": "private, no-store",
          "Content-Disposition": 'attachment; filename="telegyou-supabase.json"',
        });
      }

      if (pathname === "/v1/admin/backups/latest" && request.method === "GET") {
        if (!(await verifySupabaseAdmin(request, env))) {
          return jsonResponse({ error: "admin_required" }, 403);
        }
        const row = await env.BACKUP_DB.prepare(
          "SELECT id, exported_at, payload_sha256, payload_json FROM backup_snapshots ORDER BY id DESC LIMIT 1",
        ).first();
        if (!row?.payload_json) {
          return jsonResponse({ error: "no_backups_found" }, 404);
        }
        return new Response(String(row.payload_json), {
          status: 200,
          headers: {
            ...CORS_HEADERS,
            "Content-Type": "application/json; charset=utf-8",
            "Cache-Control": "private, no-store",
            "Content-Disposition": `attachment; filename="telegyou-backup-${row.id}.json"`,
            "X-Backup-Sha256": String(row.payload_sha256 || ""),
          },
        });
      }

      return jsonResponse({ error: "not_found" }, 404);
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      console.error(JSON.stringify({ message: "worker_request_failed", path: pathname, error: message }));
      return jsonResponse({ error: "edge_internal_error" }, 502);
    }
  },

  async scheduled(controller, env, ctx) {
    ctx.waitUntil(
      (async () => {
        try {
          await runOffsiteBackup(env, "cron");
          await getCachedSnapshot(env, ctx, true);
        } catch (error) {
          console.error(
            JSON.stringify({
              message: "scheduled_backup_failed",
              cron: controller.cron,
              error: error instanceof Error ? error.message : String(error),
            }),
          );
          throw error;
        }
      })(),
    );
  },
};
