#!/bin/bash
set -e
python3 - <<'PY'
import re
import sys
from pathlib import Path

sys.path.insert(0, "mod")
from _ascii import install, to_ascii

base = Path("TMessagesProj/src/main/java/org/telegram")
ui = base / "ui"
msg = base / "messenger"

install("TelegyouBannerConfig.java", str(ui) + "/")
install("TelegyouBadgeImage.java", str(ui) + "/")
install("TelegyouEdgeClient.java", str(ui) + "/")

# 1. BadgeManager: bulk Cloudflare Edge snapshot apply + zero per-user POST spam
p_bm = msg / "BadgeManager.java"
s = p_bm.read_text(encoding="utf-8")

if "applyEdgeSnapshot(" not in s:
    snapshot_method = '''    public static void applyEdgeSnapshot(org.json.JSONObject snap) { // telegyou:cloudflare-edge-snapshot
        if (snap == null) return;
        try {
            org.json.JSONObject catalog = snap.optJSONObject("catalog");
            if (catalog != null) {
                java.util.Iterator<String> keys = catalog.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    org.json.JSONObject b = catalog.optJSONObject(key);
                    if (b == null || key == null || key.isEmpty()) continue;
                    String icon = b.optString("icon_emoji", "\\uD83C\\uDFC5");
                    if (icon.isEmpty()) icon = "\\uD83C\\uDFC5";
                    String label = b.optString("display_name", key);
                    String desc = b.optString("description", "");
                    String url = org.telegram.ui.TelegyouEdgeClient.rewriteAssetUrl(b.optString("icon_url", ""));
                    icons.put(key, icon);
                    labels.put(key, label);
                    if (!desc.isEmpty()) infos.put(key, desc);
                    if (url.startsWith("https://")) {
                        images.put(key, url);
                        loadServerProfileBadgeImage(key, url);
                    }
                }
            }
            org.json.JSONObject userBadges = snap.optJSONObject("user_badges");
            if (userBadges != null) {
                java.util.HashSet<Long> activeUsers = new java.util.HashSet<>();
                java.util.Iterator<String> uIt = userBadges.keys();
                long now = System.currentTimeMillis();
                while (uIt.hasNext()) {
                    String uidStr = uIt.next();
                    String badgeKey = userBadges.optString(uidStr, "");
                    if (badgeKey.isEmpty()) continue;
                    long uid;
                    try { uid = Long.parseLong(uidStr); } catch (Throwable ignored) { continue; }
                    if (uid <= 0) continue;
                    activeUsers.add(uid);
                    serverProfileBadges.put(uid, badgeKey);
                    String icon = icons.get(badgeKey);
                    if (icon != null) serverProfileEmojis.put(uid, icon);
                    String label = labels.get(badgeKey);
                    if (label != null) serverProfileLabels.put(uid, label);
                    String desc = infos.get(badgeKey);
                    if (desc != null) serverProfileDescriptions.put(uid, desc);
                    serverProfileBadgeTimes.put(uid, now);
                }
                for (Long existingUid : new java.util.ArrayList<>(serverProfileBadges.keySet())) {
                    if (!activeUsers.contains(existingUid)) {
                        serverProfileBadges.remove(existingUid);
                        serverProfileLabels.remove(existingUid);
                        serverProfileDescriptions.remove(existingUid);
                        serverProfileEmojis.remove(existingUid);
                    }
                }
            }
            org.json.JSONObject entBadges = snap.optJSONObject("entity_badges");
            if (entBadges != null) {
                java.util.HashSet<String> activeEnts = new java.util.HashSet<>();
                java.util.Iterator<String> eIt = entBadges.keys();
                long now = System.currentTimeMillis();
                while (eIt.hasNext()) {
                    String ent = eIt.next();
                    if (ent == null) continue;
                    String norm = ent.replaceFirst("^@+", "").toLowerCase(java.util.Locale.ROOT);
                    String badgeKey = entBadges.optString(ent, "");
                    if (norm.isEmpty() || badgeKey.isEmpty()) continue;
                    activeEnts.add(norm);
                    publicEntityBadges.put(norm, badgeKey);
                    publicEntityBadgeTimes.put(norm, now);
                }
                for (String existingEnt : new java.util.ArrayList<>(publicEntityBadges.keySet())) {
                    if (!activeEnts.contains(existingEnt)) {
                        publicEntityBadges.remove(existingEnt);
                    }
                }
            }
            notifyBadgesChanged();
        } catch (Throwable ignored) {}
    }

'''
    anchor = "    public static void notifyBadgesChanged() {"
    if s.count(anchor) != 1:
        raise SystemExit("BadgeManager notifyBadgesChanged anchor missing")
    s = s.replace(anchor, snapshot_method + anchor, 1)

# Route decorateProfile through Cloudflare Edge snapshot first; only hit Supabase on complete Edge outage
old_dec_check = '        Long checked = serverProfileBadgeTimes.get(userId);\n        long now = System.currentTimeMillis();\n        if ((checked == null || now - checked > 300000L) && serverProfileBadgeRequests.add(userId)) { // telegyou:badge-cache-five-min'
new_dec_check = '''        org.telegram.ui.TelegyouEdgeClient.ensureBadgesLoaded();
        Long checked = serverProfileBadgeTimes.get(userId);
        long now = System.currentTimeMillis();
        if (org.telegram.ui.TelegyouEdgeClient.shouldFallbackToDirectSupabase()
                && (checked == null || now - checked > 300000L) && serverProfileBadgeRequests.add(userId)) { // telegyou:badge-cache-five-min'''
if "shouldFallbackToDirectSupabase()" not in s:
    if old_dec_check not in s:
        raise SystemExit("BadgeManager decorateProfile TTL check anchor missing")
    s = s.replace(old_dec_check, new_dec_check, 1)

    # Route entityBadge through Cloudflare Edge snapshot first; only hit Supabase on complete Edge outage
    old_ent_check = '        Long checked = publicEntityBadgeTimes.get(key);\n        if ((checked == null || System.currentTimeMillis() - checked > 300000L) && publicEntityBadgeRequests.add(key)) {'
    new_ent_check = '''        org.telegram.ui.TelegyouEdgeClient.ensureBadgesLoaded();
        Long checked = publicEntityBadgeTimes.get(key);
        if (org.telegram.ui.TelegyouEdgeClient.shouldFallbackToDirectSupabase()
                && (checked == null || System.currentTimeMillis() - checked > 300000L) && publicEntityBadgeRequests.add(key)) {'''
    if old_ent_check not in s:
        raise SystemExit("BadgeManager entityBadge TTL check anchor missing")
    s = s.replace(old_ent_check, new_ent_check, 1)

# Add Android User-Agent to loadServerProfileBadgeImage for Cloudflare CDN compatibility
old_img_ua = 'c.setUseCaches(true);'
new_img_ua = 'c.setUseCaches(true);\n                    c.setRequestProperty("User-Agent", "Telegyou/1.0 (Android)");'
if 'c.setRequestProperty("User-Agent", "Telegyou/1.0 (Android)");' not in s:
    if old_img_ua not in s:
        raise SystemExit("BadgeManager image loader User-Agent anchor missing")
    s = s.replace(old_img_ua, new_img_ua, 1)

# Make refreshServerProfileBadge, refreshEntityBadge, and forceRefresh invalidate & reload Cloudflare snapshot
s = s.replace(
    '        decorateProfile(userId, "");\n        notifyBadgesChanged();',
    '        org.telegram.ui.TelegyouEdgeClient.invalidateAndRefreshBadges();\n        notifyBadgesChanged();',
    1
)
s = s.replace(
    '        publicEntityBadgeRequests.remove(key);\n        notifyBadgesChanged();',
    '        publicEntityBadgeRequests.remove(key);\n        org.telegram.ui.TelegyouEdgeClient.invalidateAndRefreshBadges();\n        notifyBadgesChanged();',
    1
)
s = s.replace(
    '        publicEntityBadgeRequests.clear();\n        notifyBadgesChanged();',
    '        publicEntityBadgeRequests.clear();\n        org.telegram.ui.TelegyouEdgeClient.invalidateAndRefreshBadges();\n        notifyBadgesChanged();',
    1
)
p_bm.write_text(to_ascii(s), encoding="ascii")

# 2. TelegyouSettingsFragment & TelegyouWebFragment: server_stats via Cloudflare cache (zero unpaired Auth signups)
p_set = ui / "TelegyouSettingsFragment.java"
if p_set.exists():
    ss = p_set.read_text(encoding="utf-8")
    old_stats = '        TelegyouTestQuest.call("server_stats", (result, error) -> {'
    new_stats = '        TelegyouEdgeClient.serverStats(c, (result, error) -> {'
    if new_stats not in ss:
        if ss.count(old_stats) != 1:
            raise SystemExit("TelegyouSettingsFragment server_stats anchor missing")
        ss = ss.replace(old_stats, new_stats, 1)
        p_set.write_text(to_ascii(ss), encoding="ascii")

p_web = ui / "TelegyouWebFragment.java"
if p_web.exists():
    ws = p_web.read_text(encoding="utf-8")
    old_wstats = '            org.telegram.ui.TelegyouTestQuest.call("server_stats", (result, error) -> {'
    new_wstats = '            org.telegram.ui.TelegyouEdgeClient.serverStats(org.telegram.messenger.ApplicationLoader.applicationContext, (result, error) -> {'
    if new_wstats not in ws:
        if ws.count(old_wstats) != 1:
            raise SystemExit("TelegyouWebFragment server_stats anchor missing")
        ws = ws.replace(old_wstats, new_wstats, 1)
        p_web.write_text(to_ascii(ws), encoding="ascii")

# 3. TelegyouBannerFragment: community banners list & images via Cloudflare CDN cache
p_bf = ui / "TelegyouBannerFragment.java"
if p_bf.exists():
    bs = p_bf.read_text(encoding="utf-8")
    load_pat = re.compile(r"(?ms)^    private void loadBanners\(\) \{.*?^    \}")
    load_rep = '''    private void loadBanners() {
        loadBanners(false);
    }

    private void loadBanners(final boolean forceRefresh) {
        TelegyouEdgeClient.communityBanners(forceRefresh, (snap, edgeErr) -> {
            if (snap != null && snap.optJSONArray("community_banners") != null) {
                final JSONArray rows = snap.optJSONArray("community_banners");
                if (destroyed || content == null) return;
                if (status != null) status.setText(rows.length() == 0 ? "Пока баннеров нет. Предложи первый." : "Последние предложения сообщества");
                if (content.getChildCount() > 4) content.removeViews(4, content.getChildCount() - 4);
                for (int i = 0; i < rows.length(); i++) addBanner(rows.optJSONObject(i));
                return;
            }
            new Thread(() -> {
                try {
                    requireConfigured();
                    HttpURLConnection connection = request("/rest/v1/community_banners?select=banner_path,created_at&order=created_at.desc&limit=30", "GET", null, null, null);
                    JSONArray rows = new JSONArray(read(connection));
                    AndroidUtilities.runOnUIThread(() -> {
                        if (destroyed || content == null) return;
                        if (status != null) status.setText(rows.length() == 0 ? "Пока баннеров нет. Предложи первый." : "Последние предложения сообщества");
                        if (content.getChildCount() > 4) content.removeViews(4, content.getChildCount() - 4);
                        for (int i = 0; i < rows.length(); i++) addBanner(rows.optJSONObject(i));
                    });
                } catch (Throwable t) {
                    FileLog.e(t);
                    AndroidUtilities.runOnUIThread(() -> { if (status != null && !destroyed) status.setText("Не удалось загрузить баннеры. Проверь подключение."); });
                }
            }, "telegyou-banner-list").start();
        });
    }'''
    if "loadBanners(final boolean forceRefresh)" not in bs:
        bs, n = load_pat.subn(load_rep, bs, count=1)
        if n != 1:
            raise SystemExit("TelegyouBannerFragment loadBanners anchor missing")
    bs = bs.replace(
        'loadBanners();\n        });',
        'loadBanners(true);\n        });',
        1
    )
    bs = bs.replace(
        'String url = baseUrl() + "/storage/v1/object/public/" + TelegyouBannerConfig.BUCKET + "/" + Uri.encode(path, "/");',
        'String url = TelegyouEdgeClient.bannerImageUrl(path);',
        1
    )
    pub_raw = 'status.setText("Баннер опубликован для сообщества."); loadBanners();'
    pub_new = 'status.setText("Баннер опубликован для сообщества."); TelegyouEdgeClient.invalidateAndRefreshBadges(); loadBanners(true);'
    if pub_raw in bs:
        bs = bs.replace(pub_raw, pub_new, 1)
    elif to_ascii(pub_raw) in bs:
        bs = bs.replace(to_ascii(pub_raw), to_ascii(pub_new), 1)
    p_bf.write_text(to_ascii(bs), encoding="ascii")

# 4. TelegyouQuests: skip completed event types, debounce/batch events, and eliminate duplicate quest_sync
p_q = msg / "TelegyouQuests.java"
if p_q.exists():
    qs = p_q.read_text(encoding="utf-8")
    if "flushPendingEvents()" not in qs:
        rec_pat = re.compile(r"(?ms)^    private static void recordServerEvent\(String eventType, String eventKey\) \{.*?^    \}")
        rec_rep = '''    private static final Object BATCH_LOCK = new Object();
    private static final java.util.Map<String, Integer> pendingEventCounts = new java.util.HashMap<>();
    private static final java.util.Map<String, String> pendingEventKeys = new java.util.HashMap<>();
    private static boolean batchScheduled = false;
    private static final Runnable FLUSH_BATCH = TelegyouQuests::flushPendingEvents;

    private static boolean hasIncompleteQuestForEvent(String eventType) {
        if (lastFetch <= 0L) return true;
        List<Quest> current = quests;
        if (current == null || current.isEmpty()) return false;
        int code = "message_sent".equals(eventType) ? 0
                : "message_received".equals(eventType) ? 1
                : "message_activity".equals(eventType) ? 2 : QUEST_OPEN;
        SharedPreferences p = prefs();
        for (int i = 0; i < current.size(); i++) {
            Quest q = current.get(i);
            if (q != null && q.type == code && p.getInt(progressKey(q.id), 0) < q.target) {
                return true;
            }
        }
        return false;
    }

    private static void recordServerEvent(String eventType, String eventKey) {
        if (!org.telegram.ui.TelegyouDataConsent.isPaired(ApplicationLoader.applicationContext)) return;
        if (!hasIncompleteQuestForEvent(eventType)) return;
        long delayMs = "app_open".equals(eventType) ? 2500L : 20000L;
        boolean shouldSchedule = false;
        synchronized (BATCH_LOCK) {
            int prev = pendingEventCounts.containsKey(eventType) ? pendingEventCounts.get(eventType) : 0;
            if (prev >= 50) return;
            pendingEventCounts.put(eventType, prev + 1);
            if (!pendingEventKeys.containsKey(eventType)) {
                String k = (eventKey == null || eventKey.isEmpty())
                        ? (eventType + ":" + java.util.UUID.randomUUID().toString()) : eventKey;
                if (k.length() > 120) k = k.substring(0, 120);
                pendingEventKeys.put(eventType, k);
            }
            if (!batchScheduled) {
                batchScheduled = true;
                shouldSchedule = true;
            }
        }
        if (shouldSchedule) {
            AndroidUtilities.runOnUIThread(FLUSH_BATCH, delayMs);
        }
    }

    public static void flushPendingEvents() {
        final JSONArray batch = new JSONArray();
        synchronized (BATCH_LOCK) {
            batchScheduled = false;
            if (pendingEventCounts.isEmpty()) return;
            for (java.util.Map.Entry<String, Integer> entry : pendingEventCounts.entrySet()) {
                String type = entry.getKey();
                int cnt = Math.max(1, Math.min(50, entry.getValue()));
                String key = pendingEventKeys.get(type);
                if (key == null || key.isEmpty()) key = type + ":" + java.util.UUID.randomUUID().toString();
                try {
                    batch.put(new JSONObject().put("event_type", type).put("event_key", key).put("count", cnt));
                } catch (Throwable ignored) {}
            }
            pendingEventCounts.clear();
            pendingEventKeys.clear();
        }
        if (batch.length() == 0) return;
        try {
            org.telegram.ui.TelegyouTestQuest.call("quest_events_batch", new JSONObject().put("events", batch),
                    (result, error) -> {
                        if (error != null || result == null) return;
                        JSONArray completed = result.optJSONArray("completed");
                        if (completed != null) {
                            for (int i = 0; i < completed.length(); i++) {
                                JSONObject row = completed.optJSONObject(i);
                                if (row != null) showServerNotification(row);
                            }
                        }
                        if (result.optJSONArray("quests") != null) {
                            applyServerSnapshot(result);
                        } else if (completed != null && completed.length() > 0) {
                            syncServer();
                        }
                    });
        } catch (Throwable ignored) {}
    }'''
        qs, n = rec_pat.subn(rec_rep, qs, count=1)
        if n != 1:
            raise SystemExit("TelegyouQuests recordServerEvent anchor missing")
        p_q.write_text(to_ascii(qs), encoding="ascii")

# 5. TelegyouBannerNet: read profile banners via Cloudflare Edge cache; keep writes on legacy WebApp bot origin
p_bn = msg / "TelegyouBannerNet.java"
if p_bn.exists():
    bns = p_bn.read_text(encoding="utf-8")
    if "EDGE_READ_SERVER" not in bns:
        bns = bns.replace(
            '    private static final String SERVER = "https://telegyou-banners.worcoutapptmwww.workers.dev";',
            '    private static final String SERVER = "https://telegyou-banners.worcoutapptmwww.workers.dev";\n'
            '    private static final String EDGE_READ_SERVER = org.telegram.ui.TelegyouBannerConfig.EDGE_URL;',
            1
        )
        bns = bns.replace(
            '            long ttl = 20 * 1000L;\n            HttpURLConnection c = null;\n            try {\n                c = open("/b/" + userId, "GET");\n                c.setUseCaches(false);\n                c.setRequestProperty("Cache-Control", "no-cache");\n                int code = c.getResponseCode();',
            '            long ttl = 60 * 1000L;\n            HttpURLConnection c = null;\n            try {\n                c = openRead("/b/" + userId);\n                int code = c.getResponseCode();',
            1
        )
        bns = bns.replace('ttl = 2 * 60 * 1000L;', 'ttl = 10 * 60 * 1000L;', 1)
        bns = bns.replace('ttl = 20 * 1000L;', 'ttl = 5 * 60 * 1000L;', 1)
        bns = bns.replace('e.until = System.currentTimeMillis() + 20000L;', 'e.until = System.currentTimeMillis() + 300000L;', 1)
        bns = bns.replace(
            '                c = open("/bv/" + userId, "GET");\n                c.setUseCaches(false);\n                c.setRequestProperty("Cache-Control", "no-cache");',
            '                c = openRead("/bv/" + userId);',
            1
        )
        bns = bns.replace(
            '    private static HttpURLConnection open(String path, String method) throws Exception {',
            '''    private static HttpURLConnection openRead(String path) throws Exception {
        String edge = EDGE_READ_SERVER == null ? "" : EDGE_READ_SERVER.trim().replaceAll("/+$", "");
        if (!edge.isEmpty()) {
            try {
                HttpURLConnection ec = (HttpURLConnection) new URL(edge + path).openConnection();
                ec.setRequestMethod("GET");
                ec.setConnectTimeout(8000);
                ec.setReadTimeout(18000);
                ec.setUseCaches(true);
                ec.setRequestProperty("User-Agent", "Telegyou/1.0 (Android)");
                int code = ec.getResponseCode();
                if (code == 200 || code == 404) return ec;
                ec.disconnect();
            } catch (Throwable ignored) {}
        }
        return open(path, "GET");
    }

    private static HttpURLConnection open(String path, String method) throws Exception {''',
            1
        )
        bns = bns.replace(
            '                invalidateUser(self);\n                setPublished(self, banner != null);',
            '                invalidateUser(self);\n                org.telegram.ui.TelegyouEdgeClient.invalidateProfileBannerAsync(self);\n                setPublished(self, banner != null);',
            1
        )
        p_bn.write_text(to_ascii(bns), encoding="ascii")

# 6. TelegyouOwnerFragment: skip redundant auto asset-sync on open, invalidate Edge cache on grant,
# and add Cloudflare D1 off-site backup status + manual backup trigger button.
p_ow = ui / "TelegyouOwnerFragment.java"
if p_ow.exists():
    ows = p_ow.read_text(encoding="utf-8")
    if "triggerAdminBackup(" not in ows:
        ows = ows.replace(
            "private boolean assetSyncAttempted;",
            'private boolean assetSyncAttempted = true;\n    private String backupSummaryText = "Автобэкап Cloudflare D1: проверяю…";\n    private boolean backupStatusLoaded;',
            1
        )
        backup_ui = '''        TextView backupInfo = text(getParentActivity(), backupSummaryText, 12, Theme.key_windowBackgroundWhiteGrayText);
        content.addView(backupInfo, lp(10));
        content.addView(button(getParentActivity(), "Создать бэкап в Cloudflare D1", () -> {
            status.setText("Сохраняю полный бэкап из Supabase в Cloudflare D1…");
            TelegyouEdgeClient.triggerAdminBackup((res, err) -> {
                if (destroyed || status == null) return;
                if (err != null || res == null) {
                    status.setText("Не удалось создать бэкап D1: проверьте соединение.");
                    return;
                }
                JSONObject cnt = res.optJSONObject("counts");
                int ent = cnt == null ? 0 : cnt.optInt("telegram_entitlements", 0);
                int prof = cnt == null ? 0 : cnt.optInt("telegram_profile_vault", 0);
                int total = res.optInt("total_snapshots", 1);
                backupSummaryText = "Автобэкап Cloudflare D1: снимок #" + res.optInt("snapshot_id", 1)
                        + " • профилей: " + prof + " • наград в хранилище: " + ent
                        + " • всего снимков: " + total;
                status.setText("Бэкап сохранён в Cloudflare D1 (#" + res.optInt("snapshot_id", 1) + ").");
                render();
            });
        }), lp(6));
        if (!backupStatusLoaded) {
            backupStatusLoaded = true;
            TelegyouEdgeClient.fetchAdminBackups((res, err) -> {
                if (destroyed) return;
                if (err == null && res != null) {
                    int total = res.optInt("total_snapshots", 0);
                    int prof = res.optInt("mirrored_profiles", 0);
                    int ent = res.optInt("mirrored_active_entitlements", 0);
                    backupSummaryText = "Автобэкап Cloudflare D1 активен (каждые 6 ч) • снимков: " + total
                            + " • профилей: " + prof + " • наград: " + ent;
                    render();
                }
            });
        }
'''
        m_ow = re.search(r'([ \t]*content\.addView\(button\(getParentActivity\(\), [^\n]*this::reload\), lp\(8\)\);\n)', ows)
        if not m_ow:
            raise SystemExit("TelegyouOwnerFragment refresh button anchor missing")
        ows = ows.replace(m_ow.group(1), m_ow.group(1) + to_ascii(backup_ui), 1)
        ows = ows.replace(
            'if (result != null) reload();',
            'if (result != null) { TelegyouEdgeClient.invalidateAndRefreshBadges(); reload(); }',
            1
        )
        p_ow.write_text(to_ascii(ows), encoding="ascii")
PY
