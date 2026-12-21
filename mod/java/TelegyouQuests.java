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
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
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
        ensureLoaded();
        if (loading) {
            return;
        }
        loading = true;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String json = fetch(URL_STR);
                    if (json != null && json.length() > 0) {
                        parse(json);
                        try {
                            prefs().edit().putString("cached_json2", json).apply();
                        } catch (Throwable ignored) {
                        }
                    }
                } catch (Throwable ignored) {
                } finally {
                    loading = false;
                }
                if (onDone != null) {
                    AndroidUtilities.runOnUIThread(onDone);
                }
            }
        }).start();
    }

    /** Никогда не блокирует вызывающий поток (может вызываться из BadgeManager.decorate). */
    public static void refresh() {
        ensureLoaded();
        if (System.currentTimeMillis() - lastFetch < REFRESH_MS && quests.size() > 0) {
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

    public static synchronized void count(int actionType) {
        ensureLoaded();
        refresh();
        for (Quest q : quests) {
            if (q.type != actionType) continue;
            step(q);
        }
    }

    public static synchronized void countTotal() {
        ensureLoaded();
        refresh();
        for (Quest q : quests) {
            if (q.type != 2) continue;
            step(q);
        }
    }

    private static void step(Quest q) {
        int cur = progress(q.id);
        if (cur >= q.target) return;
        prefs().edit().putInt(progressKey(q.id), cur + 1).apply();
        if (cur + 1 >= q.target) {
            grant(q.rewardId);
            notifyDone(q);
        }
    }

    /** Вход в Telegyou; LaunchActivity.onResume may also run on every screen unlock. */
    private static boolean appOpenCountedThisProcess;
    public static synchronized void onAppOpen() {
        if (appOpenCountedThisProcess) return;
        appOpenCountedThisProcess = true;
        try {
            Utilities.globalQueue.postRunnable(new Runnable() {
                @Override
                public void run() {
                    try {
                        count(QUEST_OPEN);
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

    public static synchronized void grant(String rewardId) {
        if (rewardId == null || rewardId.length() == 0) return;
        if (has(rewardId)) return;
        prefs().edit().putBoolean(inventoryKey(rewardId), true).apply();
    }

    public static boolean has(String rewardId) {
        return prefs().getBoolean(inventoryKey(rewardId), false);
    }

    public static List<Reward> inventory() {
        refresh();
        List<Reward> out = new ArrayList<>();
        for (Reward r : rewards.values()) {
            if (has(r.id)) out.add(r);
        }
        return out;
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
