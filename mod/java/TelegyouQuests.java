package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.ui.TelegyouTestQuest;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;

/** Server-authoritative Telegyou quests, progress, rewards and completion notifications. */
public final class TelegyouQuests {
    private static final String PREFS = "telegyou_quests";
    public static final int TYPE_BADGE = 0;
    public static final int TYPE_COLOR = 1;
    public static final int TYPE_BG = 2;
    public static final int TYPE_FX = 3;
    public static final int QUEST_OPEN = 3;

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
        public String eventType;
        public int type;
        public int target;
        public String rewardId;
        public int progress;
        public boolean completed;
    }

    private static volatile List<Quest> quests = new ArrayList<>();
    private static volatile Map<String, Reward> rewards = new HashMap<>();
    private static volatile Map<String, Integer> progressByQuest = new HashMap<>();
    private static volatile Map<String, String> activeConfig = new HashMap<>();
    private static volatile long lastSync;
    private static volatile boolean loading;
    private static boolean appOpenCountedThisProcess;
    private static final Set<Long> shownNotificationIds = Collections.synchronizedSet(new HashSet<Long>());
    private static final Queue<JSONObject> notificationQueue = new ArrayDeque<>();
    private static boolean showingNotification;
    private static final Object notificationLock = new Object();

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static void refreshAsync(final Runnable onDone) {
        synchronized (TelegyouQuests.class) {
            if (loading) return;
            loading = true;
        }
        TelegyouTestQuest.call("quest_sync", (result, error) -> {
            if (result != null) parseServer(result);
            synchronized (TelegyouQuests.class) {
                loading = false;
                lastSync = System.currentTimeMillis();
            }
            if (result != null) enqueueNotifications(result.optJSONArray("notifications"));
            if (onDone != null) onDone.run();
        });
    }

    public static void forceRefresh(final Runnable onDone) {
        lastSync = 0;
        refreshAsync(onDone);
    }

    public static void refresh() {
        if (System.currentTimeMillis() - lastSync > 60_000L) refreshAsync(null);
    }

    private static void parseServer(JSONObject root) {
        JSONArray rows = root.optJSONArray("quests");
        if (rows == null) return;
        List<Quest> newQuests = new ArrayList<>();
        Map<String, Reward> newRewards = new HashMap<>();
        Map<String, Integer> newProgress = new HashMap<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row == null) continue;
            Quest q = new Quest();
            q.id = row.optString("id", "");
            q.title = row.optString("title", q.id);
            q.desc = row.optString("desc", "");
            q.eventType = row.optString("event_type", "");
            q.target = Math.max(1, row.optInt("target", 1));
            q.progress = Math.max(0, Math.min(q.target, row.optInt("progress", 0)));
            q.completed = row.optBoolean("completed", q.progress >= q.target);
            q.rewardId = "";
            JSONObject rw = row.optJSONObject("reward");
            if (rw != null) {
                Reward reward = fromReward(rw.optString("type", ""), rw.optString("value", ""),
                        rw.optString("label", ""), rw.optString("icon", "🏅"));
                q.rewardId = reward.id;
                q.type = reward.type;
                if (!reward.id.isEmpty()) newRewards.put(reward.id, reward);
            }
            if (!q.id.isEmpty()) {
                newQuests.add(q);
                newProgress.put(q.id, q.progress);
            }
        }
        quests = newQuests;
        rewards = newRewards;
        progressByQuest = newProgress;
    }

    private static Reward fromReward(String typeName, String value, String label, String icon) {
        Reward r = new Reward();
        r.id = value == null ? "" : value;
        r.value = r.id;
        r.label = label == null ? "" : label;
        r.icon = icon == null ? "" : icon;
        if ("badge".equals(typeName)) r.type = TYPE_BADGE;
        else if ("color".equals(typeName)) r.type = TYPE_COLOR;
        else if ("bg".equals(typeName)) r.type = TYPE_BG;
        else if ("fx".equals(typeName)) r.type = TYPE_FX;
        return r;
    }

    private static void enqueueNotifications(JSONArray rows) {
        if (rows == null) return;
        synchronized (notificationLock) {
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.optJSONObject(i);
                if (row == null) continue;
                long id = row.optLong("id", 0);
                if (id > 0 && shownNotificationIds.add(id)) notificationQueue.add(row);
            }
        }
        drainNotifications();
    }

    private static void drainNotifications() {
        final JSONObject row;
        synchronized (notificationLock) {
            if (showingNotification || notificationQueue.isEmpty()) return;
            showingNotification = true;
            row = notificationQueue.poll();
        }
        AndroidUtilities.runOnUIThread(() -> {
            long notificationId = row.optLong("id", row.optLong("notification_id", 0));
            Reward reward = null;
            if (!row.isNull("reward_type")) {
                reward = fromReward(row.optString("reward_type", ""), row.optString("reward_value", ""),
                        row.optString("reward_label", ""), row.optString("reward_icon", "🏅"));
            }
            try {
                org.telegram.ui.TelegyouQuestToast.show(row.optString("title", "Квест выполнен"), reward);
            } catch (Throwable t) {
                FileLog.e(t);
            }
            final long ackId = notificationId;
            AndroidUtilities.runOnUIThread(() -> {
                try {
                    if (ackId > 0) {
                        JSONObject args = new JSONObject().put("notification_ids", new JSONArray().put(ackId));
                        TelegyouTestQuest.call("quest_ack", args, (result, error) -> {});
                    }
                } catch (Throwable t) {
                    FileLog.e(t);
                }
                synchronized (notificationLock) { showingNotification = false; }
                drainNotifications();
            }, 4200);
        });
    }

    private static void recordEvent(String eventType) {
        try {
            JSONObject args = new JSONObject()
                    .put("event_type", eventType)
                    .put("event_key", eventType + ":" + UUID.randomUUID().toString());
            TelegyouTestQuest.call("quest_event", args, (result, error) -> {
                if (result != null) {
                    JSONArray completed = result.optJSONArray("completed");
                    enqueueNotifications(completed);
                    if (completed != null && completed.length() > 0) refreshAsync(null);
                }
            });
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    public static List<Quest> all() {
        refresh();
        return quests;
    }

    public static Reward reward(String id) {
        refresh();
        return rewards.get(id);
    }

    public static Map<String, Reward> rewards() {
        refresh();
        return rewards;
    }

    public static synchronized void count(int actionType) {
        if (actionType == 0) recordEvent("message_sent");
        else if (actionType == 1) recordEvent("message_received");
        else if (actionType == QUEST_OPEN) recordEvent("app_open");
    }

    public static synchronized void countTotal() {
        recordEvent("message_activity");
    }

    public static synchronized void onAppOpen() {
        if (appOpenCountedThisProcess) return;
        appOpenCountedThisProcess = true;
        recordEvent("app_open");
    }

    public static int progress(String questId) {
        Integer value = progressByQuest.get(questId);
        return value == null ? 0 : value;
    }

    public static boolean completed(String questId) {
        for (Quest q : quests) if (q.id.equals(questId)) return q.completed || progress(q.id) >= q.target;
        return false;
    }

    /** Quest rewards are issued by the server. Client-side grant is intentionally disabled. */
    public static synchronized void grant(String rewardId) {}
    public static boolean has(String rewardId) { return false; }
    public static List<Reward> inventory() { return new ArrayList<>(); }

    public static int activeType() { return prefs().getInt("active_type_stored", TYPE_BADGE); }
    public static void setActiveType(int type) { prefs().edit().putInt("active_type_stored", type).apply(); }
    public static String activeValue(int type) { return prefs().getString("active_" + type, ""); }
    public static void setActiveValue(int type, String value) { prefs().edit().putString("active_" + type, value).apply(); }

    private static long currentMyId() {
        try { return UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId(); }
        catch (Throwable t) { return 0; }
    }

    public static String activeFor(int type, long userId) {
        long myId = currentMyId();
        if (myId != 0 && userId == myId) {
            String value = activeValue(type);
            if (!value.isEmpty()) return value;
        }
        return activeConfig.getOrDefault(type + ":" + userId, "");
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
        String value = activeFor(type, userId);
        if (value.isEmpty()) return null;
        Reward reward = rewards.get(value);
        return reward != null && reward.type == type ? reward : null;
    }
}
