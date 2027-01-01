package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

/** Small local trace of pairing steps. Never records codes, tokens or account IDs. */
public final class TelegyouConnectionTrace {
    private static final String PREFS = "telegyou_connection_trace";
    private TelegyouConnectionTrace() {}

    public static void record(Context context, String step, String result) {
        if (context == null || !step.matches("[a-z_]{1,32}") || !result.matches("[a-z_0-9]{1,40}")) return;
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String line = System.currentTimeMillis() + " " + step + " " + result;
        synchronized (TelegyouConnectionTrace.class) {
            String old = p.getString("events", "");
            String[] lines = old.split("\n");
            StringBuilder out = new StringBuilder();
            for (int i = Math.max(0, lines.length - 11); i < lines.length; i++) {
                if (!lines[i].isEmpty()) out.append(lines[i]).append('\n');
            }
            p.edit().putString("events", out.append(line).toString()).apply();
        }
    }

    public static String report(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("events", "");
    }
}
