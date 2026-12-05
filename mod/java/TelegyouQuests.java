package org.telegram.messenger;

import org.json.JSONArray;
import org.json.JSONObject;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Telegyou: система квестов и инвентаря косметики.
 * Квесты задаются публичным конфигом quests.json (на GitHub), как бейджи в BadgeManager.
 * Прогресс квестов и инвентарь наград хранятся локально в prefs.
 * Награды: бейдж (badge), цвет ника (color), фон профиля (bg), анимация (fx).
 * Активное состояние (которую награду показывать) записывается в активный конфиг,
 * чтобы другие пользователи видели выбранную косметику у ника/профиля.
 */
public class TelegyouQuests {

    private static final String PREFS = "telegyou_quests";
    private static final String BASE_URL = "https://raw.githubusercontent.com/faermeng-design/Telegram/master/";
    private static final String URL_STR = BASE_URL + "quests.json";
    private static final long REFRESH_MS = 30 * 60 * 1000L;

    // тип награды
    public static final int TYPE_BADGE = 0;
    public static final int TYPE_COLOR = 1;
    public static final int TYPE_BG = 2;
    public static final int TYPE_FX = 3;

    /** Описание награды. */
    public static class Reward {
        public String id;
        public int type;        // TYPE_*
        public String label;
        public String info;
        public String value;    // badge id / color hex / bg id / fx key
        public String icon;
    }

    /** Описание квеста. */
    public static class Quest {
        public String id;
        public String title;
        public String desc;
        public int type;        // 0 = отправка, 1 = получение, 2 = общее количество
        public int target;      // сколько действий
        public String rewardId;
    }

    private static volatile List<Quest> quests = new ArrayList<>();
    private static volatile Map<String, Reward> rewards = new HashMap<>();
    private static volatile Map<String, String> activeConfig = new HashMap<>(); // активное состояние (публичное)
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

    // ---------- загрузка конфига ----------

    public static void forceRefresh() {
        lastFetch = 0;
        refresh();
    }

    public static synchronized void refresh() {
        if (loading) return;
        if (System.currentTimeMillis() - lastFetch < REFRESH_MS && quests.size() > 0) return;
        loading = true;
        try {
            String json = fetch(URL_STR);
            if (json != null) parse(json);
        } catch (Throwable ignored) {
        }
        loading = false;
    }

    private static String fetch(String urlStr) {
        try {
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(urlStr + "?t=" + System.currentTimeMillis()).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            int code = c.getResponseCode();
            if (code != 200) return null;
            java.io.InputStream is = c.getInputStream();
            byte[] buf = new byte[8192];
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            int n;
            while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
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
            // активное состояние (публичное, видно другим)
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

    // ---------- квесты ----------

    public static List<Quest> all() {
        refresh();
        return quests;
    }

    public static Reward reward(String id) {
        return rewards.get(id);
    }

    public static Map<String, Reward> rewards() {
        refresh();
        return rewards;
    }

    /** Считать действие для квестов. type: 0 = отправка, 1 = получение. */
    public static synchronized void count(int actionType) {
        refresh();
        for (Quest q : quests) {
            if (q.type != actionType) continue;
            int cur = progress(q.id);
            if (cur >= q.target) continue;
            prefs().edit().putInt(progressKey(q.id), cur + 1).apply();
            if (cur + 1 >= q.target) {
                grant(q.rewardId);
            }
        }
    }

    /** Считать общее количество действий (квест type=2). */
    public static synchronized void countTotal() {
        refresh();
        for (Quest q : quests) {
            if (q.type != 2) continue;
            int cur = progress(q.id);
            if (cur >= q.target) continue;
            prefs().edit().putInt(progressKey(q.id), cur + 1).apply();
            if (cur + 1 >= q.target) {
                grant(q.rewardId);
            }
        }
    }

    public static int progress(String questId) {
        return prefs().getInt(progressKey(questId), 0);
    }

    public static boolean completed(String questId) {
        for (Quest q : quests) {
            if (q.id.equals(questId)) return progress(q.id) >= q.target;
        }
        return false;
    }

    // ---------- инвентарь ----------

    public static synchronized void grant(String rewardId) {
        if (rewardId == null || rewardId.length() == 0) return;
        if (has(rewardId)) return;
        prefs().edit().putBoolean(inventoryKey(rewardId), true).apply();
    }

    public static boolean has(String rewardId) {
        return prefs().getBoolean(inventoryKey(rewardId), false);
    }

    /** Все полученные награды (инвентарь). */
    public static List<Reward> inventory() {
        refresh();
        List<Reward> out = new ArrayList<>();
        for (Reward r : rewards.values()) {
            if (has(r.id)) out.add(r);
        }
        return out;
    }

    // ---------- активное состояние (выбор косметики) ----------

    public static int activeType() { return prefs().getInt("active_type_stored", 0); }
    public static void setActiveType(int t) { prefs().edit().putInt("active_type_stored", t).apply(); }

    public static String activeValue(int type) {
        return prefs().getString(activeKey(type), "");
    }

    public static void setActiveValue(int type, String value) {
        prefs().edit().putString(activeKey(type), value).apply();
    }

    /** Активное состояние пользователя (то, что выбрано в профиле). */
    public static String activeFor(int type, long userId) {
        if (userId == UserConfig.getInstance(0).getCurrentUser().id) {
            // свой — локально
            String v = activeValue(type);
            if (v.length() > 0) return v;
        }
        // публичное конфиг
        String pub = activeConfig.get(type + ":" + userId);
        return pub != null ? pub : "";
    }

    /** Записать активное состояние в публичный конфиг (для видимости другим). */
    public static void publishActive(int type, long userId, String value) {
        setActiveValue(type, value);
        activeConfig.put(type + ":" + userId, value);
    }

    /** Активные награды (badge/color/bg/fx) для текущего пользователя. */
    public static String activeBadge() { return activeValue(TYPE_BADGE); }
    public static String activeColor() { return activeValue(TYPE_COLOR); }
    public static String activeBg() { return activeValue(TYPE_BG); }
    public static String activeFx() { return activeValue(TYPE_FX); }

    /** Активная награда данного типа и пользователя (Reward), нулевая если не выбрана. */
    public static Reward activeReward(int type, long userId) {
        refresh();
        String v = activeFor(type, userId);
        if (v.length() == 0) return null;
        Reward r = rewards.get(v);
        if (r != null && r.type == type) return r;
        // значение может быть явным id награды
        for (Reward rr : rewards.values()) {
            if (rr.type == type && (rr.id.equals(v) || rr.value.equals(v))) return rr;
        }
        return null;
    }
}
