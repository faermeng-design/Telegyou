package org.telegram.ui;

import android.content.Context;
import android.os.SystemClock;
import android.util.LruCache;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.TelegyouQuests;
import org.telegram.messenger.UserConfig;

/** Separate from the shared quest catalog and its on-disk cache. */
public final class TelegyouPersonalGoal {
    public static final String KEY = "million_messages";
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final ConcurrentHashMap<String, State> states = new ConcurrentHashMap<>();
    private static final class State {
        final LruCache<Integer,Boolean> seen = new LruCache<>(128);
        volatile JSONObject data;
        volatile long retryAfter;
        long refreshedAt;
        long lastSend = -1000;
        boolean pending;
    }
    private TelegyouPersonalGoal() {}

    private static State state(String id) {
        State s = states.get(id);
        if (s != null) return s;
        State fresh = new State();
        State prior = states.putIfAbsent(id, fresh);
        return prior == null ? fresh : prior;
    }

    public static JSONObject snapshot(int account) {
        State s = states.get(TelegyouAccountSession.accountId(account));
        return s == null ? null : s.data;
    }

    public static void refresh(int account, Runnable callback) {
        String id = TelegyouAccountSession.accountId(account);
        State s = state(id);
        IO.execute(() -> {
            try {
                long now = SystemClock.elapsedRealtime();
                if (s.data == null || now - s.refreshedAt >= 30000L) sync(id, s, null);
            }
            catch (Exception ignored) { s.retryAfter = SystemClock.elapsedRealtime() + 5000; }
            AndroidUtilities.runOnUIThread(callback);
        });
    }

    // Telegram's immediate server acknowledgement, never the send button or a scheduled draft.
    public static void acknowledged(int account, Object[] args) {
        if (account < 0 || args == null || args.length < 7 || !Boolean.FALSE.equals(args[6])
                || !(args[0] instanceof Integer) || !(args[1] instanceof Integer)
                || (Integer) args[0] >= 0 || (Integer) args[1] <= 0) return;
        long uid = UserConfig.getInstance(account).getClientUserId();
        if (uid <= 0) return;
        String id = Long.toString(uid);
        State s = state(id);
        synchronized (s) {
            long now = SystemClock.elapsedRealtime();
            if (now < s.retryAfter || s.seen.put((Integer)args[0], Boolean.TRUE) != null
                    || s.pending || now - s.lastSend < 1000) return;
            s.pending = true;
            s.lastSend = now;
        }
        IO.execute(() -> {
            try {
                if (s.data == null) sync(id, s, null);
                JSONObject data = s.data;
                if (data == null || data.optInt("progress") >= data.optInt("target")) return;
                sync(id, s, data.getString("ticket"));
                JSONObject updated = s.data;
                if (updated != null && updated.optBoolean("granted")) {
                    AndroidUtilities.runOnUIThread(() -> {
                        if (id.equals(TelegyouAccountSession.currentAccountId())) {
                            TelegyouQuests.showServerNotification(updated);
                            TelegyouEdgeClient.invalidateAndRefreshBadges();
                        }
                    });
                }
            } catch (Exception ignored) {
                s.data = null;
                s.retryAfter = SystemClock.elapsedRealtime() + 5000;
            } finally {
                synchronized (s) { s.pending = false; }
            }
        });
    }

    private static void sync(String id, State s, String ticket) throws Exception {
        Context c = ApplicationLoader.applicationContext;
        if (!TelegyouDataConsent.pairedForGoal(c, id)) {
            s.data = null;
            s.retryAfter = SystemClock.elapsedRealtime() + 60000;
            return;
        }
        String token = TelegyouTestQuest.accessToken(c, id);
        byte[] body = new JSONObject().put("p_ticket", ticket == null ? JSONObject.NULL : ticket)
                .toString().getBytes("UTF-8");
        JSONObject result = new JSONObject(TelegyouBannerFragment.read(TelegyouBannerFragment.request(
                "/rest/v1/rpc/personal_goal", "POST", token, "application/json", body)));
        if (!id.equals(result.optString("account")) || !result.has("ticket")) {
            s.data = null;
            s.retryAfter = Long.MAX_VALUE;
            return;
        }
        result.put("quest_id", KEY).put("reward_value", KEY).put("reward_label", "1M");
        s.refreshedAt = SystemClock.elapsedRealtime();
        s.data = result;
        s.retryAfter = result.optInt("progress") >= result.optInt("target") ? Long.MAX_VALUE : 0;
    }
}
