package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Telegyou: система квестов и инвентаря косметики.
 * Квесты загружаются из quests.json (GitHub), кэшируются локально и имеют встроенный fallback.
 */
public class TelegyouQuests {

    private static final String PREFS = "telegyou_quests";
    private static final String BASE_URL = "https://raw.githubusercontent.com/faermeng-design/Telegyou/master/";
    private static final String URL_STR = BASE_URL + "quests.json";
    private static final long REFRESH_MS = 30 * 60 * 1000L;

    public static final int TYPE_BADGE = 0;
    public static final int TYPE_COLOR = 1;
    public static final int TYPE_BG = 2;
    public static final int TYPE_FX = 3;

    /** Тип квеста «вход в приложение». 0 — отправка, 1 — получение, 2 — всего действий. */
    public static final int QUEST_OPEN = 3;

    private static final String FALLBACK_JSON = "{"
            + "\"rewards\":{},"
            + "\"quests\":["
            + "{\"id\":\"welcome\",\"title\":\"Добро пожаловать в Telegyou\",\"desc\":\"Откройте Telegyou.\",\"type\":3,\"target\":1,\"rewardId\":\"\"}"
            + "],\"active\":{}}";

    public static class Reward {
        public String id;
        public int type;
        public String label;
        public String info;
        public String value;
        public String icon;
        public String iconUrl;
    }

    public static class Quest {
        public String id;
        public String title;
        public String desc;
        public int type;
        public int target;
        public String rewardId;
    }

    private static volatile List<Quest> quests = new ArrayList<>();
    private static volatile Map<String, Reward> rewards = new HashMap<>();
    private static volatile Map<String, String> activeConfig = new HashMap<>();
    private static volatile long lastFetch = 0;
    private static volatile boolean loading = false;

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS + "_" + org.telegram.ui.TelegyouAccountSession.currentAccountId(), Context.MODE_PRIVATE);
    }

    private static String progressKey(String questId) {
        return "q_" + questId;
    }

    private static String inventoryKey(String rewardId) {
        return "inv_" + rewardId;
    }

    private static String activeKey(int type) {
        return "active_" + type;
    }

    private static void ensureLoaded() {
        if (!quests.isEmpty()) {
            return;
        }
        try {
            String cached = prefs().getString("cached_json2", null);
            if (cached != null && cached.length() > 0) {
                parse(cached);
            }
        } catch (Throwable ignored) {
        }
        if (quests.isEmpty()) {
            parse(FALLBACK_JSON);
        }
    }

    public static void forceRefresh(final Runnable onDone) {
        lastFetch = 0;
        refreshAsync(onDone);
    }

    public static void refreshAsync(final Runnable onDone) {
        if (!org.telegram.ui.TelegyouDataConsent.isPaired(ApplicationLoader.applicationContext)) {
            if (onDone != null) AndroidUtilities.runOnUIThread(onDone);
            return;
        }
        ensureLoaded();
        if (loading) return;
        loading = true;
        try {
            org.telegram.ui.TelegyouTestQuest.call("quest_sync", (result, error) -> {
                try { if (error == null && result != null) applyServerSnapshot(result); }
                finally { loading = false; if (onDone != null) AndroidUtilities.runOnUIThread(onDone); }
            });
        } catch (Throwable ignored) {
            loading = false;
            if (onDone != null) AndroidUtilities.runOnUIThread(onDone);
        }
    }

    /** Никогда не блокирует вызывающий поток (может вызываться из BadgeManager.decorate). */
    public static void refresh() {
        ensureLoaded();
        if (System.currentTimeMillis() - lastFetch < REFRESH_MS) {
            return;
        }
        if (loading) {
            return;
        }
        lastFetch = System.currentTimeMillis();
        refreshAsync(null);
    }

    private static String fetch(String urlStr) {
        try {
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(urlStr + "?t=" + System.currentTimeMillis()).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            int code = c.getResponseCode();
            if (code != 200) {
                return null;
            }
            java.io.InputStream is = c.getInputStream();
            byte[] buf = new byte[8192];
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            int n;
            while ((n = is.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            is.close();
            return new String(bos.toByteArray(), "UTF-8");
        } catch (Throwable t) {
            return null;
        }
    }

    private static void parse(String json) {
        try {
            JSONObject root = new JSONObject(json);
            Map<String, Reward> newRewards = new HashMap<>();
            JSONObject r = root.optJSONObject("rewards");
            if (r != null) {
                java.util.Iterator<String> it = r.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    JSONObject o = r.optJSONObject(k);
                    if (o == null) continue;
                    Reward rw = new Reward();
                    rw.id = k;
                    rw.type = o.optInt("type", TYPE_BADGE);
                    rw.label = o.optString("label", k);
                    rw.info = o.optString("info", "");
                    rw.value = o.optString("value", "");
                    rw.iconUrl = o.optString("icon_url", "");
                    rw.icon = o.optString("icon", "");
                    newRewards.put(k, rw);
                }
            }
            List<Quest> newQuests = new ArrayList<>();
            JSONArray q = root.optJSONArray("quests");
            if (q != null) {
                for (int i = 0; i < q.length(); i++) {
                    JSONObject o = q.optJSONObject(i);
                    if (o == null) continue;
                    Quest qs = new Quest();
                    qs.id = o.optString("id", "");
                    qs.title = o.optString("title", qs.id);
                    qs.desc = o.optString("desc", "");
                    qs.type = o.optInt("type", 0);
                    qs.target = o.optInt("target", 1);
                    qs.rewardId = o.optString("rewardId", "");
                    if (qs.id.length() > 0) newQuests.add(qs);
                }
            }
            Map<String, String> newActive = new HashMap<>();
            JSONObject a = root.optJSONObject("active");
            if (a != null) {
                java.util.Iterator<String> it2 = a.keys();
                while (it2.hasNext()) {
                    String k = it2.next();
                    newActive.put(k, a.optString(k, ""));
                }
            }
            rewards = newRewards;
            quests = newQuests;
            activeConfig = newActive;
            lastFetch = System.currentTimeMillis();
        } catch (Throwable ignored) {
        }
    }

    public static List<Quest> all() {
        refresh();
        return quests;
    }

    public static Reward reward(String id) {
        ensureLoaded();
        return rewards.get(id);
    }

    public static Map<String, Reward> rewards() {
        refresh();
        return rewards;
    }

    public static void count(int actionType) {
        recordServerEvent(actionType == 0 ? "message_sent" : actionType == 1 ? "message_received" : "message_activity");
    }

    public static void countTotal() {
        recordServerEvent("message_activity");
    }

    // Receipts are scoped by auth_user_id. Only app opens need a stable daily key.
    private static String receiptKey(String type) {
        return "app_open".equals(type) ? "app:" + (System.currentTimeMillis() / 86400000L)
                : java.util.UUID.randomUUID().toString();
    }

    private static void recordServerEvent(String eventType) {
        if (!org.telegram.ui.TelegyouDataConsent.isPaired(ApplicationLoader.applicationContext)) return;
        try {
            org.telegram.ui.TelegyouTestQuest.call("quest_event", new JSONObject().put("event_type", eventType).put("event_key", receiptKey(eventType)),
                    (result, error) -> {
                        if (error != null || result == null) return;
                        JSONArray completed = result.optJSONArray("completed");
                        if (completed != null) for (int i = 0; i < completed.length(); i++) {
                            JSONObject row = completed.optJSONObject(i);
                            if (row != null) showServerNotification(row);
                        }
                        syncServer();
                    });
        } catch (Throwable ignored) {}
    }

    public static void showServerNotification(JSONObject row) {
        if (row == null) return;
        String notificationId = row.optString("id", row.optString("notification_id", ""));
        if (!notificationId.isEmpty() && !shownNotificationIds.add(notificationId)) return;
        final Quest q = new Quest();
        q.id = row.optString("quest_id", "quest");
        q.title = row.optString("title", "Квест выполнен");
        q.rewardId = row.optString("reward_value", "");
        final Reward reward = q.rewardId.length() == 0 ? null : new Reward();
        if (reward != null) {
            reward.id = q.rewardId;
            reward.type = q.rewardId.startsWith("nick:") ? TYPE_FX : TYPE_BADGE;
            reward.label = row.optString("reward_label", q.rewardId);
            reward.icon = row.optString("reward_icon", "🏅");
            reward.iconUrl = row.optString("reward_icon_url", "");
            reward.value = q.rewardId;
        }
        AndroidUtilities.runOnUIThread(() -> {
            try { org.telegram.ui.TelegyouQuestToast.show(q.title, reward); } catch (Throwable ignored) {}
        }, 400);
    }

    private static final java.util.Set<String> shownNotificationIds =
            java.util.Collections.synchronizedSet(new java.util.HashSet<String>());

    private static final java.util.Set<Long> pendingGrants = new java.util.HashSet<>();

    // Snapshot callbacks run on the UI thread. Acknowledge only after the card is attached.
    private static void queueGrant(long id, JSONObject row) {
        if (!pendingGrants.add(id)) return;
        String account = org.telegram.ui.TelegyouAccountSession.currentAccountId();
        String key = "inventory:" + account + ":" + id;
        String name = row.optString("reward_label", row.optString("reward_value"));
        String url = row.optString("reward_icon_url", "");
        AndroidUtilities.runOnUIThread(new Runnable() {
            @Override public void run() {
                if (!account.equals(org.telegram.ui.TelegyouAccountSession.currentAccountId())) {
                    pendingGrants.remove(id);
                    return;
                }
                if (!shownNotificationIds.contains(key)) {
                    if (org.telegram.ui.TelegyouQuestToast.isShowing()) {
                        AndroidUtilities.runOnUIThread(this, 600);
                        return;
                    }
                    if (!org.telegram.ui.TelegyouQuestToast.showGrant(account, name, row.optString("reward_value"), url)) {
                        pendingGrants.remove(id);
                        return;
                    }
                    shownNotificationIds.add(key);
                }
                pendingGrants.remove(id);
                try {
                    org.telegram.ui.TelegyouTestQuest.call("quest_ack",
                            new JSONObject().put("notification_ids", new JSONArray().put(id)), (r, e) -> {});
                } catch (Exception ignored) {}
            }
        }, 800);
    }

    private static void syncServer() {
        try {
            org.telegram.ui.TelegyouTestQuest.call("quest_sync", (result, error) -> {
                if (error == null && result != null) applyServerSnapshot(result);
            });
        } catch (Throwable ignored) {}
    }

    private static void applyServerSnapshot(JSONObject result) {
        JSONArray rows = result.optJSONArray("quests");
        if (rows == null) return;
        List<Quest> fresh = new ArrayList<>();
        Map<String, Reward> freshRewards = new HashMap<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject o = rows.optJSONObject(i);
            if (o == null) continue;
            Quest q = new Quest();
            q.id = o.optString("id", "");
            q.title = o.optString("title", q.id);
            q.desc = o.optString("desc", "");
            String eventType = o.optString("event_type", "app_open");
            q.type = "message_sent".equals(eventType) ? 0 : "message_received".equals(eventType) ? 1 : "message_activity".equals(eventType) ? 2 : QUEST_OPEN;
            q.target = Math.max(1, o.optInt("target", 1));
            JSONObject reward = o.optJSONObject("reward");
            q.rewardId = reward == null ? "" : reward.optString("value", "");
            if (!q.id.isEmpty()) {
                fresh.add(q);
                prefs().edit().putInt(progressKey(q.id), Math.min(q.target, o.optInt("progress", 0))).apply();
            }
            if (reward != null && !q.rewardId.isEmpty()) {
                Reward r = new Reward();
                r.id = q.rewardId; r.value = q.rewardId;
                String rt = reward.optString("type", "badge");
                r.type = "color".equals(rt) ? TYPE_COLOR : "bg".equals(rt) ? TYPE_BG : "fx".equals(rt) ? TYPE_FX : TYPE_BADGE;
                r.label = reward.optString("label", q.rewardId);
                r.icon = reward.optString("icon", "🏅");
                r.iconUrl = reward.optString("icon_url", "");
                r.info = "";
                freshRewards.put(r.id, r);
            }
        }
        quests = fresh;
        rewards = freshRewards;
        lastFetch = System.currentTimeMillis();
        JSONArray notifications = result.optJSONArray("notifications");
        if (notifications != null && notifications.length() > 0) {
            JSONArray ids = new JSONArray();
            for (int i = 0; i < notifications.length(); i++) {
                JSONObject n = notifications.optJSONObject(i);
                if (n == null) continue;
                long id = n.optLong("id", 0);
                if (id > 0 && n.has("quest_id") && n.isNull("quest_id") && "badge".equals(n.optString("reward_type"))) {
                    queueGrant(id, n);
                    continue;
                }
                showServerNotification(n);
                if (id > 0) ids.put(id);
            }
            try {
                if (ids.length() > 0) org.telegram.ui.TelegyouTestQuest.call("quest_ack", new JSONObject().put("notification_ids", ids), (a, e) -> {});
            } catch (Throwable ignored) {}
        }
    }

    private static void step(Quest q) {
        int cur = progress(q.id);
        if (cur >= q.target) return;
        prefs().edit().putInt(progressKey(q.id), cur + 1).apply();
        // Client-side progress never grants an authoritative reward. A trusted server must award it.
    }

    /** Вход в Telegyou; LaunchActivity.onResume may also run on every screen unlock. */
    public static void reportWelcome() {
        recordServerEvent("app_open");
    }
    private static String lastOpenKey;
    public static synchronized void onAppOpen() {
        try { org.telegram.ui.TelegyouDataConsent.maybeShowFirstRun(); } catch (Throwable ignored) {}
        if (!org.telegram.ui.TelegyouDataConsent.isPaired(ApplicationLoader.applicationContext)) return;
        String account = org.telegram.ui.TelegyouAccountSession.currentAccountId();
        String key = account + ":" + receiptKey("app_open");
        if (key.equals(lastOpenKey)) {
            refresh();
            return;
        }
        lastOpenKey = key;
        try {
            Utilities.globalQueue.postRunnable(new Runnable() {
                @Override
                public void run() {
                    try {
                        if (!account.equals(org.telegram.ui.TelegyouAccountSession.currentAccountId())) return;
                        recordServerEvent("app_open");
                        syncServer();
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    /** Окошко «Выполнен квест» снизу экрана (Material 3). */
    private static void notifyDone(final Quest q) {
        final Reward r = q.rewardId == null || q.rewardId.length() == 0 ? null : rewards.get(q.rewardId);
        AndroidUtilities.runOnUIThread(new Runnable() {
            @Override
            public void run() {
                try {
                    org.telegram.ui.TelegyouQuestToast.show(q.title, r);
                } catch (Throwable ignored) {
                }
            }
        }, 1200);
    }

    public static int progress(String questId) {
        return prefs().getInt(progressKey(questId), 0);
    }

    public static boolean completed(String questId) {
        ensureLoaded();
        for (Quest q : quests) {
            if (q.id.equals(questId)) return progress(q.id) >= q.target;
        }
        return false;
    }

    /** Kept for compatibility; client code cannot grant trusted inventory items. */
    public static synchronized void grant(String rewardId) {
        // Rewards are issued by a trusted server or administrator only.
    }

    public static boolean has(String rewardId) {
        return false;
    }

    /** Authoritative inventory is loaded from Supabase by TelegyouInventoryFragment. */
    public static List<Reward> inventory() {
        return new ArrayList<>();
    }

    public static int activeType() { return prefs().getInt("active_type_stored", 0); }
    public static void setActiveType(int t) { prefs().edit().putInt("active_type_stored", t).apply(); }

    public static String activeValue(int type) {
        return prefs().getString(activeKey(type), "");
    }

    public static void setActiveValue(int type, String value) {
        prefs().edit().putString(activeKey(type), value).apply();
    }

    private static long currentMyId() {
        try {
            return UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
        } catch (Throwable t) {
            return 0;
        }
    }

    public static String activeFor(int type, long userId) {
        long myId = currentMyId();
        if (myId != 0 && userId == myId) {
            String v = activeValue(type);
            if (v.length() > 0) return v;
        }
        String pub = activeConfig.get(type + ":" + userId);
        return pub != null ? pub : "";
    }

    public static void publishActive(int type, long userId, String value) {
        setActiveValue(type, value);
        activeConfig.put(type + ":" + userId, value);
    }

    public static String activeBadge() { return activeValue(TYPE_BADGE); }
    public static String activeColor() { return activeValue(TYPE_COLOR); }
    public static String activeBg() { return activeValue(TYPE_BG); }
    public static String activeFx() { return activeValue(TYPE_FX); }

    public static Reward activeReward(int type, long userId) {
        ensureLoaded();
        refresh();
        String v = activeFor(type, userId);
        if (v.length() == 0) return null;
        Reward r = rewards.get(v);
        if (r != null && r.type == type) return r;
        for (Reward rr : rewards.values()) {
            if (rr.type == type && (rr.id.equals(v) || rr.value.equals(v))) return rr;
        }
        return null;
    }
}
