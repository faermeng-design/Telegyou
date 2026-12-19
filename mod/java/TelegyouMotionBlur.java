package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;

import androidx.recyclerview.widget.RecyclerView;

import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.HashSet;

/** Lightweight, opt-in motion blur with speed-sensitive smooth ramp-up and fade-out. */
public final class TelegyouMotionBlur {
    public static final int LIST = 1, CHATS = 2;
    private static final String PREFS = "telegyou_motion_blur";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<RecyclerView, BlurState> STATES = new WeakHashMap<>();
    private static final long FRAME_MS = 16L;
    private static final long QUIET_MS = 64L;
    private TelegyouMotionBlur() {}

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
    public static boolean enabled() {
        // На слабых устройствах размытие при прокрутке — главный виновник фризов:
        // RenderEffect на каждую ячейку не считаем, даже если тумблер включён.
        if (org.telegram.messenger.SharedConfig.deviceIsLow()) {
            return false;
        }
        return prefs().getBoolean("enabled", false);
    }
    public static int scopes() { return prefs().getInt("scopes", LIST | CHATS); }
    public static int strength() { return prefs().getInt("strength", 5); }
    public static void setEnabled(boolean v) { prefs().edit().putBoolean("enabled", v).apply(); }
    public static void setScope(int scope, boolean v) {
        int bits = scopes(); bits = v ? bits | scope : bits & ~scope;
        prefs().edit().putInt("scopes", bits).apply();
    }
    public static void setStrength(int v) { prefs().edit().putInt("strength", Math.max(1, Math.min(10, v))).apply(); }

    /** Called for each RecyclerView scroll event; dy-per-frame determines the target blur. */
    public static void onFastScroll(final RecyclerView list, int dy, int scope) {
        if (list == null || Build.VERSION.SDK_INT < 31) return;
        if (!enabled() || (scopes() & scope) == 0) {
            clear(list);
            return;
        }
        BlurState state = STATES.get(list);
        if (state == null) {
            state = new BlurState(list);
            STATES.put(list, state);
        }
        // A slow drag remains barely perceptible, while a fast flick ramps toward
        // the configured maximum. dy is a per-frame delta from RecyclerView.
        state.target = Math.min(1f, Math.abs((float) dy) / 34f);
        state.lastScroll = SystemClock.uptimeMillis();
        // «Простое» размытие: мягкий радиус вместо сильного смаза.
        state.maxRadius = 0.30f + strength() * 0.38f;
        try {
            // На светлых обоях/теме смаз убивает контраст — держим размытие слабым,
            // чтобы текст списка чатов оставался читаемым.
            if (!org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()) {
                state.maxRadius = Math.min(state.maxRadius, 1.2f);
            }
        } catch (Throwable ignored) {
        }
        if (!state.running) {
            state.running = true;
            state.lastFrame = state.lastScroll;
            MAIN.post(state.frame);
        }
    }

    private static void clear(RecyclerView list) {
        BlurState state = STATES.remove(list);
        if (state != null) {
            MAIN.removeCallbacks(state.frame);
            state.clearChildren();
        }
    }

    private static final class BlurState {
        final RecyclerView list;
        float intensity;
        float target;
        float maxRadius;
        long lastScroll;
        long lastFrame;
        boolean running;
        Set<View> children = new HashSet<>();
        Set<View> visible = new HashSet<>();
        final Runnable frame = new Runnable() {
            @Override public void run() {
                if (!enabled() || !list.isAttachedToWindow()) {
                    clear(list);
                    return;
                }
                long now = SystemClock.uptimeMillis();
                if (now - lastScroll > QUIET_MS) target = 0f;
                float dt = Math.max(1f, Math.min(50f, now - lastFrame));
                lastFrame = now;
                // Faster response while increasing blur, softer and longer fade-out.
                float timeConstant = target > intensity ? 42f : 150f;
                float blend = 1f - (float) Math.exp(-dt / timeConstant);
                intensity += (target - intensity) * blend;
                if (intensity < 0.012f && target == 0f) {
                    clear(list);
                    return;
                }
                float radius = maxRadius * intensity;
                android.graphics.RenderEffect effect = android.graphics.RenderEffect.createBlurEffect(
                        radius, radius, android.graphics.Shader.TileMode.DECAL);
                for (int i = 0; i < list.getChildCount(); i++) {
                    View child = list.getChildAt(i);
                    visible.add(child);
                    child.setRenderEffect(effect);
                }
                for (View child : children) {
                    if (!visible.contains(child)) child.setRenderEffect(null);
                }
                children.clear();
                Set<View> previous = children;
                children = visible;
                visible = previous;
                MAIN.postDelayed(this, FRAME_MS);
            }
        };

        BlurState(RecyclerView list) { this.list = list; }

        void clearChildren() {
            for (View child : children) child.setRenderEffect(null);
            children.clear();
        }
    }
}
