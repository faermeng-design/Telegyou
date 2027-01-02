package org.telegram.messenger;

import android.content.SharedPreferences;

/** Additional device-only pins. Server pinned state is left untouched. */
public final class TelegyouLocalPins {
    private TelegyouLocalPins() {}

    private static SharedPreferences preferences(int account) {
        long userId = UserConfig.getInstance(account).getClientUserId();
        return ApplicationLoader.applicationContext.getSharedPreferences("telegyou_local_pins_" + account + "_" + userId, 0);
    }

    public static long order(int account, long dialogId) {
        return preferences(account).getLong("dialog_" + dialogId, 0L);
    }

    public static boolean contains(int account, long dialogId) {
        return order(account, dialogId) != 0;
    }

    public static synchronized void set(int account, long dialogId, boolean pin) {
        SharedPreferences prefs = preferences(account);
        SharedPreferences.Editor editor = prefs.edit();
        String key = "dialog_" + dialogId;
        if (pin) {
            long next = Math.max(System.currentTimeMillis(), prefs.getLong("last", 0L) + 1L);
            editor.putLong("last", next).putLong(key, next);
        } else {
            editor.remove(key);
        }
        editor.apply();
    }

    public static synchronized void swap(int account, long first, long second) {
        SharedPreferences prefs = preferences(account);
        String firstKey = "dialog_" + first, secondKey = "dialog_" + second;
        long firstOrder = prefs.getLong(firstKey, 0L), secondOrder = prefs.getLong(secondKey, 0L);
        if (firstOrder == 0 || secondOrder == 0) return;
        prefs.edit().putLong(firstKey, secondOrder).putLong(secondKey, firstOrder).apply();
    }
}
