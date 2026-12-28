package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.SystemClock;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BadgeManager;
import org.telegram.messenger.FileLog;

/**
 * Cloudflare Edge read-cache & D1 backup client for Telegyou.
 * Offloads public badge lookups, server stats, and asset downloads from Supabase Free quotas.
 */
public final class TelegyouEdgeClient {
    private static final String PREFS = "telegyou_edge_cache";
    private static final String USER_AGENT = "Telegyou/4.1.0 (Android)";
    private static final long SNAPSHOT_TTL_MS = 120 * 60_000L;
    private static final long DAY_MS = 86_400_000L;
    private static int failures;
    private static volatile long quotaUntilElapsed;
    private static long manualAfterElapsed;
    private static volatile boolean invalidationQueued;

    // Cloudflare counts even 304 responses. Keep freshness across process restarts.
    static long remaining(long deadline,long now,long maximum) {
        long delay=deadline-now;
        return delay>0 && delay<=maximum ? delay : 0L;
    }

    static long backoff(int failures,boolean daily,long utcMillis) {
        if (daily) return DAY_MS-(utcMillis % DAY_MS);
        return Math.min(1800000L,120_000L << Math.min(failures,4));
    }

    private static SharedPreferences cachePrefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
    }

    public static boolean quotaPaused() {
        ensureDiskLoaded();
        return SystemClock.elapsedRealtime()<quotaUntilElapsed;
    }

    public static void pauseOnLimit(HttpURLConnection c,int code) {
        if (code!=429) return;
        boolean daily=false;
        try {
            String error=readStream(c,64*1024);
            daily=error.contains("1027") || error.contains("exceeded its free usage limit");
        } catch (Exception ignored) {}
        long wall=System.currentTimeMillis();
        long delay=(daily ? backoff(0,true,wall) : SNAPSHOT_TTL_MS)
                + java.util.concurrent.ThreadLocalRandom.current().nextInt(120_000);
        quotaUntilElapsed=SystemClock.elapsedRealtime()+delay;
        cachePrefs().edit().putLong("quota_until",wall+delay).apply();
    }
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();

    private static final Object LOCK = new Object();
    private static volatile JSONObject cachedSnapshot;
    private static volatile String cachedEtag = "";
    private static volatile long freshUntilElapsed;
    private static volatile long retryAfterElapsed = 0L;
    private static volatile boolean diskLoaded = false;
    private static boolean fetchInFlight = false;
    private static boolean forcePending;
    private static final List<TelegyouTestQuest.Callback> waiters = new ArrayList<>();

    private TelegyouEdgeClient() {}

    public static String edgeBaseUrl() {
        String raw = TelegyouBannerConfig.EDGE_URL == null ? "" : TelegyouBannerConfig.EDGE_URL.trim();
        return raw.replaceAll("/+$", "");
    }

    private static final String STATIC_BADGES = "https://telegyou-static.pages.dev/static/badges/";
    private static final java.util.Set<String> PAGE_FILES = new java.util.HashSet<>(java.util.Arrays.asList(
            "developer.png",
            "developer.svg",
            "end_2026.png",
            "end_2026.svg",
            "iconartist.png",
            "iconartist.svg",
            "iconartist2.png",
            "iconartist_anim.webp",
            "mainchannel.png",
            "mainchannel.svg",
            "million_messages.png",
            "models/beta_tester_v4.glb",
            "models/developer_v1.glb",
            "models/end_2026_v1.glb",
            "models/million_messages_v1.glb",
            "models/official_v1.glb",
            "models/owner_v1.glb",
            "owner.png",
            "owner.svg",
            "telegyou_notify.png",
            "tester.png"));

    public static String rewriteAssetUrl(String url) {
        if (url == null || url.isEmpty()) return "";
        String edge = edgeBaseUrl();
        String supa = TelegyouBannerConfig.PROJECT_URL == null ? "" : TelegyouBannerConfig.PROJECT_URL.trim().replaceAll("/+$", "");
        if (edge.isEmpty() || supa.isEmpty()) return url;
        String badgePrefix = supa + "/storage/v1/object/public/badge-assets/badges/";
        // Older snapshots reference a generic wrench instead of the developer plane.
        String asset = url.split("[?#]", 2)[0];
        if (asset.equals(edge + "/static/badges/developer.svg") || asset.equals(badgePrefix + "developer.svg")) {
            return STATIC_BADGES + "developer.png?v=6";
        }
        String edgePrefix = edge + "/static/badges/";
        String file = asset.startsWith(edgePrefix) ? asset.substring(edgePrefix.length())
                : asset.startsWith(badgePrefix) ? asset.substring(badgePrefix.length()) : "";
        if (PAGE_FILES.contains(file)) return STATIC_BADGES + file + url.substring(asset.length());
        if (url.startsWith(badgePrefix)) {
            return edge + "/static/badges/" + url.substring(badgePrefix.length());
        }
        String storagePrefix = supa + "/storage/v1/object/public/";
        if (url.startsWith(storagePrefix)) {
            return edge + "/assets/" + url.substring(storagePrefix.length());
        }
        return url;
    }

    public static String bannerImageUrl(String bannerPath) {
        if (bannerPath == null || bannerPath.isEmpty()) return "";
        String edge = edgeBaseUrl();
        if (!edge.isEmpty()) {
            return edge + "/assets/banners/" + Uri.encode(bannerPath, "/");
        }
        String supa = TelegyouBannerConfig.PROJECT_URL.trim().replaceAll("/+$", "");
        return supa + "/storage/v1/object/public/" + TelegyouBannerConfig.BUCKET + "/" + Uri.encode(bannerPath, "/");
    }

    private static void ensureDiskLoaded() {
        if (diskLoaded) return;
        synchronized (LOCK) {
            if (diskLoaded) return;
            try {
                Context c = ApplicationLoader.applicationContext;
                if (c == null) return;
                SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                long wall=System.currentTimeMillis(), elapsed=SystemClock.elapsedRealtime();
                quotaUntilElapsed=elapsed+remaining(p.getLong("quota_until",0),wall,DAY_MS+120_000L);
                retryAfterElapsed=elapsed+remaining(p.getLong("retry_until",0),wall,SNAPSHOT_TTL_MS);
                String raw = p.getString("snapshot_json", "");
                cachedEtag = p.getString("snapshot_etag", "");
                if (!raw.isEmpty()) {
                    JSONObject parsed = new JSONObject(raw);
                    cachedSnapshot = parsed;
                    AndroidUtilities.runOnUIThread(() -> TelegyouNick.update(parsed.optJSONObject("appearance")));
                    long fresh=remaining(p.getLong("valid_until",0),wall,SNAPSHOT_TTL_MS);
                    if (fresh>0 && parsed.optJSONObject("catalog")!=null && parsed.optJSONObject("user_badges")!=null) {
                        freshUntilElapsed=elapsed+fresh;
                        EXEC.execute(() -> { if (cachedSnapshot==parsed) BadgeManager.applyEdgeSnapshot(parsed); });
                    }
                }
            } catch (Exception ignored) {
                cachedEtag="";
            } finally {
                diskLoaded=ApplicationLoader.applicationContext!=null;
            }
        }
    }

    public static boolean hasLoadedSnapshot() {
        ensureDiskLoaded();
        return cachedSnapshot != null;
    }

    public static JSONObject peekCatalogBadge(String badgeKey) {
        if (badgeKey == null || badgeKey.isEmpty()) return null;
        ensureDiskLoaded();
        JSONObject snap = cachedSnapshot;
        if (snap == null) return null;
        JSONObject catalog = snap.optJSONObject("catalog");
        return catalog == null ? null : catalog.optJSONObject(badgeKey);
    }

    public static boolean shouldFallbackToDirectSupabase() {
        // Do not fan out a failed public snapshot into one RPC per visible contact.
        return TelegyouBannerConfig.EDGE_URL==null || TelegyouBannerConfig.EDGE_URL.isEmpty();
    }

    public static void ensureBadgesLoaded() {
        if (diskLoaded) {
            long now=SystemClock.elapsedRealtime();
            if (now<freshUntilElapsed || now<retryAfterElapsed || invalidationQueued) return;
        }
        ensureSnapshot(null);
    }

    public static void ensureSnapshot(TelegyouTestQuest.Callback callback) {
        ensureDiskLoaded();
        fetchSnapshotAsync(false,callback);
    }

    public static void invalidateAndRefreshBadges() {
        ensureDiskLoaded();
        synchronized (LOCK) {
            if (quotaPaused()) return;
            freshUntilElapsed=0L;
            cachePrefs().edit().remove("valid_until").apply();
            if (invalidationQueued || SystemClock.elapsedRealtime()<retryAfterElapsed) return;
            invalidationQueued=true;
        }
        // A single edit can trigger several UI callbacks.
        AndroidUtilities.runOnUIThread(() -> EXEC.execute(() -> {
            if (quotaPaused()) { invalidationQueued=false; return; }
            HttpURLConnection conn=null;
            try {
                String edge=edgeBaseUrl();
                if (!edge.isEmpty()) {
                    conn=openEdge(edge+"/v1/badges/invalidate","POST");
                    pauseOnLimit(conn,conn.getResponseCode());
                }
            } catch (Exception ignored) {
            } finally {
                if (conn!=null) conn.disconnect();
            }
            cachedEtag="";
            fetchSnapshotAsync(true,null);
            invalidationQueued=false;
        }),750);
    }

    public static void invalidateProfileBannerAsync(final long userId) {
        if (userId <= 0 || quotaPaused()) return;
        EXEC.execute(() -> {
            HttpURLConnection conn = null;
            try {
                String edge = edgeBaseUrl();
                if (!edge.isEmpty()) {
                    conn = openEdge(edge + "/b/" + userId + "/invalidate", "POST");
                    conn.getResponseCode();
                }
            } catch (Throwable ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private static final String STANDBY_URL = "https://br-royal-queen-bhm824gb-cosmetics.compute.c-10.eu-central-1.aws.neon.tech/v1/snapshot";

    private static HttpURLConnection openSnapshot(String edge, boolean force) throws Exception {
        if (!quotaPaused()) {
            HttpURLConnection primary = null;
            try {
                primary = openEdge(edge + "/v1/snapshot", "GET");
                primary.setInstanceFollowRedirects(false);
                if (!force && cachedEtag != null && !cachedEtag.isEmpty() && cachedSnapshot != null)
                    primary.setRequestProperty("If-None-Match", cachedEtag);
                int status = primary.getResponseCode();
                pauseOnLimit(primary, status);
                if ((status == 200 || status == 304)
                        && !"D1-FALLBACK".equals(primary.getHeaderField("X-Telegyou-Cache"))) return primary;
            } catch (java.io.IOException unavailable) {
                // One standby attempt per shared snapshot request.
            }
            if (primary != null) primary.disconnect();
        }
        // No account identifiers, authorization headers, or primary validators on the standby.
        HttpURLConnection standby = openEdge(STANDBY_URL, "GET");
        standby.setInstanceFollowRedirects(false);
        return standby;
    }

    private static void fetchSnapshotAsync(final boolean force, final TelegyouTestQuest.Callback callback) {
        synchronized (LOCK) {
            long now=SystemClock.elapsedRealtime();
            JSONObject current=cachedSnapshot;
            if (now<retryAfterElapsed ||
                    ((!force || now<quotaUntilElapsed) && current!=null && (invalidationQueued || now<freshUntilElapsed))) {
                if (callback!=null) AndroidUtilities.runOnUIThread(() -> callback.done(current,
                        current==null ? new java.io.IOException("Snapshot temporarily unavailable") : null));
                return;
            }
            if (callback != null) waiters.add(callback);
            if (fetchInFlight) {
                forcePending |= force;
                return;
            }
            fetchInFlight = true;
        }
        EXEC.execute(() -> {
            JSONObject result = cachedSnapshot;
            Throwable failure = null;
            HttpURLConnection conn = null;
            try {
                String edge = edgeBaseUrl();
                if (edge.isEmpty()) throw new IllegalStateException("Edge URL not configured");
                conn = openSnapshot(edge, force);
                int code = conn.getResponseCode();
                if (code == 304 && cachedSnapshot != null) {
                    if (freshUntilElapsed == 0L) {
                        BadgeManager.applyEdgeSnapshot(cachedSnapshot);
                        AndroidUtilities.runOnUIThread(() -> TelegyouNick.update(cachedSnapshot.optJSONObject("appearance")));
                    }

                    cachePrefs().edit().putLong("valid_until",System.currentTimeMillis()+SNAPSHOT_TTL_MS)
                            .remove("retry_until").apply();
                    result = cachedSnapshot;
                } else if (code >= 200 && code < 300) {
                    String body = readStream(conn, 512 * 1024);
                    JSONObject fresh = new JSONObject(body);
                    if (fresh.optJSONObject("user_badges") == null || fresh.optJSONObject("catalog") == null)
                        throw new java.io.IOException("Incomplete badge snapshot");
                    // Supabase emits generated_at in UTC. A different edge location
                    // can serve an older snapshot immediately after an account edit.
                    String previous = cachedSnapshot == null ? "" : cachedSnapshot.optString("generated_at", "");
                    String incoming = fresh.optString("generated_at", "");
                    if (previous.length() >= 19 && incoming.length() >= 19
                            && incoming.substring(0, 19).compareTo(previous.substring(0, 19)) < 0) {
                        throw new java.io.IOException("Outdated badge snapshot");
                    }
                    String etag = STANDBY_URL.equals(conn.getURL().toString()) ? "" : conn.getHeaderField("ETag");
                    if (etag == null) etag = "";
                    cachedSnapshot = fresh;
                    cachedEtag = etag;

                    result = fresh;
                    try {
                        Context c = ApplicationLoader.applicationContext;
                        if (c != null) {
                            c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                                    .putString("snapshot_json", body)
                                    .putString("snapshot_etag", etag)
                                    .putLong("valid_until",System.currentTimeMillis()+SNAPSHOT_TTL_MS)
                                    .remove("retry_until")
                                    .apply();
                        }
                    } catch (Throwable ignored) {}
                    BadgeManager.applyEdgeSnapshot(fresh);
                    AndroidUtilities.runOnUIThread(() -> TelegyouNick.update(fresh.optJSONObject("appearance")));
                } else {
                    throw new java.io.IOException("Edge snapshot HTTP " + code);
                }
                failures=0;
                retryAfterElapsed=0L;
                freshUntilElapsed=SystemClock.elapsedRealtime()+SNAPSHOT_TTL_MS;
            } catch (Throwable t) {
                long delay=backoff(failures++,false,System.currentTimeMillis())
                        + java.util.concurrent.ThreadLocalRandom.current().nextInt(60_000);
                retryAfterElapsed=SystemClock.elapsedRealtime()+delay;
                if (ApplicationLoader.applicationContext!=null)
                    cachePrefs().edit().putLong("retry_until",System.currentTimeMillis()+delay).apply();
                if (result == null) failure = t;
            } finally {
                if (conn != null) conn.disconnect();
            }

            final List<TelegyouTestQuest.Callback> toNotify;
            synchronized (LOCK) {
                fetchInFlight = false;
                if (forcePending) {
                    forcePending = false;
                    if (SystemClock.elapsedRealtime()>=Math.max(retryAfterElapsed,quotaUntilElapsed)) {
                        fetchSnapshotAsync(true,null);
                        return;
                    }
                }
                toNotify = new ArrayList<>(waiters);
                waiters.clear();
            }
            final JSONObject finalResult = result;
            final Throwable finalError = failure;
            if (!toNotify.isEmpty()) {
                AndroidUtilities.runOnUIThread(() -> {
                    for (TelegyouTestQuest.Callback cb : toNotify) {
                        try { cb.done(finalResult, finalError); } catch (Throwable ignored) {}
                    }
                });
            }
        });
    }

    /**
     * Resolves server_stats via Cloudflare Edge Cache without creating anonymous Supabase Auth users
     * for unpaired accounts. Falls back to Supabase only when migrating an unconfirmed stored session.
     */
    public static void serverStats(final Context context, final TelegyouTestQuest.Callback callback) {
        final Context app = context != null && context.getApplicationContext() != null
                ? context.getApplicationContext() : ApplicationLoader.applicationContext;
        final String accountId = TelegyouAccountSession.currentAccountId();
        SharedPreferences session = TelegyouAccountSession.sessionPrefs(app, accountId);
        final boolean paired = TelegyouDataConsent.isPaired(app);
        final boolean requiresPairing = session.getBoolean("requires_pairing", false);
        final boolean hasAccountToken = TelegyouSessionStore.hasSession(session);
        final boolean hasLegacyToken = TelegyouSessionStore.hasSession(TelegyouAccountSession.legacySessionPrefs(app));

        if (!paired && !requiresPairing && (hasAccountToken || hasLegacyToken)) {
            TelegyouTestQuest.call("server_stats", (result, error) -> {
                if (error == null && result != null) {
                    if (result.optBoolean("connected", false)) {
                        TelegyouDataConsent.markPairedForAccount(app, accountId);
                    }
                    callback.done(result, null);
                    return;
                }
                replyStatsFromEdge(false, callback);
            });
            return;
        }
        replyStatsFromEdge(paired && !requiresPairing, callback);
    }

    private static void replyStatsFromEdge(final boolean connected, final TelegyouTestQuest.Callback callback) {
        ensureSnapshot((snap, err) -> {
            if (snap != null && snap.optInt("connected_users", -1) >= 0) {
                try {
                    JSONObject out = new JSONObject();
                    out.put("connected", connected);
                    out.put("connected_users", snap.optInt("connected_users", -1));
                    callback.done(out, null);
                    return;
                } catch (Throwable ignored) {}
            }
            if (connected && shouldFallbackToDirectSupabase()) {
                TelegyouTestQuest.call("server_stats", callback);
            } else if (connected) {
                try { callback.done(new JSONObject().put("connected",true),null); }
                catch (org.json.JSONException e) { callback.done(null,e); }
            } else {
                callback.done(null, err != null ? err : new java.io.IOException("Edge stats unavailable"));
            }
        });
    }

    public static void communityBanners(final boolean forceRefresh, final TelegyouTestQuest.Callback callback) {
        ensureDiskLoaded();
        boolean refresh=false;
        if (forceRefresh) synchronized (LOCK) {
            long now=SystemClock.elapsedRealtime();
            if (now>=manualAfterElapsed) {
                manualAfterElapsed=now+600_000L;
                refresh=true;
            }
        }
        fetchSnapshotAsync(refresh, (snap, err) -> {
            if (snap != null && snap.optJSONArray("community_banners") != null) {
                callback.done(snap, null);
                return;
            }
            callback.done(null, err != null ? err : new java.io.IOException("Community banners unavailable"));
        });
    }

    public static void triggerAdminBackup(final TelegyouTestQuest.Callback callback) {
        adminEdgeRequest("/v1/admin/backup", "POST", callback);
    }

    public static void fetchAdminBackups(final TelegyouTestQuest.Callback callback) {
        adminEdgeRequest("/v1/admin/backups", "GET", callback);
    }

    static void downloadBackup(String account, String source, Uri uri, TelegyouTestQuest.Callback callback) {
        new Thread(() -> {
            Context context = ApplicationLoader.applicationContext;
            HttpURLConnection conn = null;
            Throwable error = null;
            try {
                String token = TelegyouTestQuest.accessToken(context,account);
                conn = openEdge(edgeBaseUrl() + "/v1/admin/backups/" + source, "supabase".equals(source) ? "POST" : "GET");
                conn.setInstanceFollowRedirects(false);
                conn.setReadTimeout(45000);
                conn.setRequestProperty("Authorization","Bearer " + token);
                if (conn.getResponseCode() != 200) throw new java.io.IOException("Backup unavailable");
                String body = readStream(conn, 16 * 1024 * 1024);
                JSONObject backup = new JSONObject(body);
                backup.getJSONObject("tables").getJSONArray("mirror".equals(source) ? "mirror_state" : "badges");
                backup.getJSONObject("counts");
                if (!account.equals(TelegyouAccountSession.currentAccountId())) throw new java.io.IOException("Account changed");
                try (java.io.OutputStream out = context.getContentResolver().openOutputStream(uri,"wt")) {
                    if (out == null) throw new java.io.IOException("Cannot open document");
                    out.write(body.getBytes("UTF-8"));
                }
            } catch (Exception e) { error = e; }
            finally { if (conn != null) conn.disconnect(); }
            Throwable failure = error;
            AndroidUtilities.runOnUIThread(() -> callback.done(null,failure));
        }, "telegyou-download").start();
    }

    private static void adminEdgeRequest(final String path, final String method, final TelegyouTestQuest.Callback callback) {
        final String accountId = TelegyouAccountSession.currentAccountId();
        new Thread(() -> {
            JSONObject result = null;
            Throwable failure = null;
            HttpURLConnection conn = null;
            try {
                Context c = ApplicationLoader.applicationContext;
                String token = TelegyouTestQuest.accessToken(c, accountId);
                String edge = edgeBaseUrl();
                if (edge.isEmpty()) throw new IllegalStateException("Cloudflare Edge URL не настроен");
                conn = openEdge(edge + path, method);
                conn.setRequestProperty("Authorization", "Bearer " + token);
                if ("POST".equals(method)) {
                    conn.setDoOutput(true);
                    conn.setRequestProperty("Content-Type", "application/json");
                    try (java.io.OutputStream out = conn.getOutputStream()) {
                        out.write("{}".getBytes("UTF-8"));
                    }
                }
                int code = conn.getResponseCode();
                String body = readStream(conn, 256 * 1024);
                if (code < 200 || code >= 300) {
                    throw new java.io.IOException("Edge backup HTTP " + code + ": " + body);
                }
                result = new JSONObject(body);
            } catch (Throwable t) {
                FileLog.e(t);
                failure = t;
            } finally {
                if (conn != null) conn.disconnect();
            }
            final JSONObject ans = result;
            final Throwable err = failure;
            AndroidUtilities.runOnUIThread(() -> callback.done(ans, err));
        }, "telegyou-edge-backup").start();
    }

    private static HttpURLConnection openEdge(String url, String method) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(10000);
        c.setReadTimeout(18000);
        c.setUseCaches(false);
        c.setRequestProperty("User-Agent", USER_AGENT);
        c.setRequestProperty("Accept", "application/json");
        return c;
    }

    private static String readStream(HttpURLConnection c, int maxBytes) throws Exception {
        InputStream in;
        try { in = c.getInputStream(); }
        catch (java.io.IOException e) {
            in = c.getErrorStream();
            if (in == null) throw e;
        }
        try (InputStream stream = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = stream.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > maxBytes) throw new java.io.IOException("Edge response too large");
            }
            return out.toString("UTF-8");
        }
    }
}
