package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import androidx.recyclerview.widget.RecyclerView;

/** Lightweight, opt-in motion blur for rapidly moving visible rows. */
public final class TelegyouMotionBlur {
    public static final int LIST = 1, CHATS = 2;
    private static final String PREFS = "telegyou_motion_blur";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private TelegyouMotionBlur() {}

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
    public static boolean enabled() { return prefs().getBoolean("enabled", false); }
    public static int scopes() { return prefs().getInt("scopes", LIST | CHATS); }
    public static int strength() { return prefs().getInt("strength", 5); }
    public static void setEnabled(boolean v) { prefs().edit().putBoolean("enabled", v).apply(); }
    public static void setScope(int scope, boolean v) {
        int bits = scopes(); bits = v ? bits | scope : bits & ~scope;
        prefs().edit().putInt("scopes", bits).apply();
    }
    public static void setStrength(int v) { prefs().edit().putInt("strength", Math.max(1, Math.min(10, v))).apply(); }

    /** Called only during a substantial scroll delta; work is restricted to visible children. */
    public static void onFastScroll(final RecyclerView list, int dy, int scope) {
        if (!enabled() || (scopes() & scope) == 0 || Math.abs(dy) < 12 || Build.VERSION.SDK_INT < 31) return;
        final float radius = 1.5f + strength() * 0.75f;
        for (int i = 0; i < list.getChildCount(); i++) {
            View child = list.getChildAt(i);
            child.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(radius, radius, android.graphics.Shader.TileMode.DECAL));
        }
        MAIN.removeCallbacksAndMessages(list);
        MAIN.postAtTime(new Runnable() {
            @Override public void run() {
                for (int i = 0; i < list.getChildCount(); i++) list.getChildAt(i).setRenderEffect(null);
            }
        }, list, android.os.SystemClock.uptimeMillis() + 90L);
    }
}
