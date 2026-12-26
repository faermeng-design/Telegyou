package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;

public final class TelegyouDownloads {
    private static final int STANDARD = 0, AUTO = 1, FAST = 2, WIFI = 3;
    private static volatile long expires;
    private static volatile int percent;

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("telegyou_downloads", Context.MODE_PRIVATE);
    }

    public static int mode() { return prefs().getInt("mode", AUTO); }

    public static synchronized void select(int mode) {
        if (mode < STANDARD || mode > WIFI) return;
        prefs().edit().putInt("mode", mode).apply();
        expires = 0;
    }

    static int boost(int mode, boolean wifi, boolean metered, int kbps, int battery,
                     boolean powerSave, boolean hot, boolean restricted) {
        if (mode == STANDARD || powerSave || hot || restricted || battery <= 20) return 0;
        if (mode == WIFI) return wifi && !metered ? 50 : 0;
        if (mode == FAST) return 50;
        if (mode != AUTO || metered || kbps < 10000) return 0;
        return kbps >= 50000 ? 50 : 25;
    }

    private static int sample() {
        int mode = mode();
        if (mode == STANDARD || Build.VERSION.SDK_INT < 23) return 0;
        Context c = ApplicationLoader.applicationContext;
        ConnectivityManager cm = (ConnectivityManager)c.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkCapabilities net = cm.getNetworkCapabilities(cm.getActiveNetwork());
        if (net == null || !net.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) return 0;
        PowerManager power = (PowerManager)c.getSystemService(Context.POWER_SERVICE);
        BatteryManager battery = (BatteryManager)c.getSystemService(Context.BATTERY_SERVICE);
        boolean metered = cm.isActiveNetworkMetered();
        return boost(mode, net.hasTransport(NetworkCapabilities.TRANSPORT_WIFI), metered,
                net.getLinkDownstreamBandwidthKbps(), battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY),
                power.isPowerSaveMode(), Build.VERSION.SDK_INT >= 29 &&
                power.getCurrentThermalStatus() >= PowerManager.THERMAL_STATUS_MODERATE,
                metered && Build.VERSION.SDK_INT >= 24 &&
                cm.getRestrictBackgroundStatus() == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED);
    }

    // Share a snapshot across active transfers. Never change chunk boundaries or connections.
    private static synchronized void refresh(long now) {
        if (now < expires) return;
        try { percent = sample(); } catch (RuntimeException unavailable) { percent = 0; }
        expires = now + 3000;
    }

    public static int window(int base, int chunk) {
        long now = SystemClock.elapsedRealtime();
        if (now >= expires) refresh(now);
        if (percent == 0 || chunk <= 0) return base;
        return base + Math.min(Math.min(8, 1048576 / chunk), base * percent / 100);
    }
}
