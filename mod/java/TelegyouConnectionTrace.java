package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

/** Small local trace of pairing steps. Never records codes, tokens or account IDs. */
public final class TelegyouConnectionTrace {
    private static final String PREFS = "telegyou_connection_trace";
    private TelegyouConnectionTrace() {}

    /** Only transport and validation state; never includes addresses, SSIDs or proxy settings. */
    public static String network(Context context) {
        if (context == null) return "unknown";
        try {
            ConnectivityManager manager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (manager == null) return "unknown";
            Network active = manager.getActiveNetwork();
            if (active == null) return "offline";
            NetworkCapabilities caps = manager.getNetworkCapabilities(active);
            if (caps == null) return "unknown";
            String type = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ? "wifi" :
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ? "mobile" :
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ? "ethernet" : "other";
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) type += "_vpn";
            return type + (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ? "_validated" : "_unvalidated");
        } catch (RuntimeException ignored) {
            return "unknown";
        }
    }

    public static void record(Context context, String step, String result) {
        if (context == null || !step.matches("[a-z_]{1,32}") || !result.matches("[a-z_0-9]{1,40}")) return;
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String line = System.currentTimeMillis() + " " + step + " " + result;
        synchronized (TelegyouConnectionTrace.class) {
            String old = p.getString("events", "");
            String[] lines = old.split("\n");
            StringBuilder out = new StringBuilder();
            for (int i = Math.max(0, lines.length - 31); i < lines.length; i++) {
                if (!lines[i].isEmpty()) out.append(lines[i]).append('\n');
            }
            p.edit().putString("events", out.append(line).toString()).apply();
        }
    }

    public static String report(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("events", "");
    }
}
