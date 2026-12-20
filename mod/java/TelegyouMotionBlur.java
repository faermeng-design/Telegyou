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
import java.util.WeakHashMap;
import java.util.Iterator;

/** Lightweight, opt-in motion blur with speed-sensitive smooth ramp-up and fade-out. */
public final class TelegyouMotionBlur {
    public static final int LIST = 1, CHATS = 2;
    private static final String PREFS = "telegyou_motion_blur";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<RecyclerView, BlurState> STATES = new WeakHashMap<>();
    private static final long FRAME_MS = 33L;
    private static final long QUIET_MS = 64L;
    private TelegyouMotionBlur() {}

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
    // onFastScroll is called even while the effect is off. Read preferences only
    // on first use and on configuration changes, never per child or per frame.
    private static volatile Boolean cachedEnabled;
    private static volatile int cachedScope = -1, cachedStrength;
    public static boolean enabled() {
        Boolean current = cachedEnabled;
        if (current == null) cachedEnabled = current = prefs().getBoolean("enabled", false);
        return current;
    }
    public static int scopes() {
        if (cachedScope < 0) cachedScope = prefs().getInt("scopes", LIST | CHATS);
        return cachedScope;
    }
    public static int strength() {
        if (cachedStrength == 0) cachedStrength = Math.max(1, Math.min(10, prefs().getInt("strength", 5)));
        return cachedStrength;
    }
    public static void setEnabled(boolean v) { cachedEnabled = v; prefs().edit().putBoolean("enabled", v).apply(); }
    public static void setScope(int scope, boolean v) {
        int bits = scopes(); bits = v ? bits | scope : bits & ~scope;
        cachedScope = bits;
        prefs().edit().putInt("scopes", bits).apply();
    }
    public static void setStrength(int v) {
        cachedStrength = Math.max(1, Math.min(10, v));
        prefs().edit().putInt("strength", cachedStrength).apply();
    }

    /** Called for each RecyclerView scroll event; dy-per-frame determines the target blur. */
    public static void onFastScroll(final RecyclerView list, int dy, int scope) {
        if (list == null || Build.VERSION.SDK_INT < 31 || !enabled()) return;
        if (dy == 0 || (scopes() & scope) == 0) return;
        if (!list.isAttachedToWindow() || !list.isHardwareAccelerated() || !list.isShown()
                || !android.animation.ValueAnimator.areAnimatorsEnabled()) { clear(list); return; }
        BlurState state = STATES.get(list);
        if (state == null) {
            if (Math.abs(dy) < 3) return;
            state = new BlurState(list, scope);
            STATES.put(list, state);
        }
        // A slow drag remains barely perceptible, while a fast flick ramps toward
        // the configured maximum. dy is a per-frame delta from RecyclerView.
        state.target = Math.min(1f, Math.abs((float) dy) / 34f);
        state.lastScroll = SystemClock.uptimeMillis();
        state.maxRadius = 0.5f + strength() * 0.28f;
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
        final int scope;
        float intensity;
        float target;
        float maxRadius;
        long lastScroll;
        long lastFrame;
        boolean running;
        final Map<View, android.graphics.RenderEffect> children = new WeakHashMap<>();
        final java.util.HashSet<View> visible = new java.util.HashSet<>();
        android.graphics.RenderEffect appliedEffect;
        float appliedRadius = -1f;
        final Runnable frame = new Runnable() {
            @Override public void run() {
                if (!enabled() || (scopes() & scope) == 0 || !list.isAttachedToWindow() || !list.isShown()) {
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
                // Quantize radius and reuse the same RenderEffect between nearby frames.
                // This avoids allocating a new native effect object on every animation tick.
                float radius = Math.round((maxRadius * intensity) * 4f) / 4f;
                if (radius <= 0f) {
                    clear(list);
                    return;
                }
                if (appliedEffect == null || Math.abs(radius - appliedRadius) >= 0.25f) {
                    appliedRadius = radius;
                    appliedEffect = android.graphics.RenderEffect.createBlurEffect(
                            radius, radius, android.graphics.Shader.TileMode.DECAL);
                }
                visible.clear();
                for (int i = 0; i < list.getChildCount(); i++) {
                    View child = list.getChildAt(i);
                    visible.add(child);
                    if (children.get(child) != appliedEffect) {
                        child.setRenderEffect(appliedEffect);
                        children.put(child, appliedEffect);
                    }
                }
                // Remove detached/recycled children without allocating a snapshot set each frame.
                Iterator<View> iterator = children.keySet().iterator();
                while (iterator.hasNext()) {
                    View child = iterator.next();
                    if (!visible.contains(child)) {
                        if (child != null) child.setRenderEffect(null);
                        iterator.remove();
                    }
                }
                MAIN.postDelayed(this, FRAME_MS);
            }
        };

        BlurState(RecyclerView list, int scope) { this.list = list; this.scope = scope; }

        void clearChildren() {
            for (View child : children.keySet()) {
                if (child != null) child.setRenderEffect(null);
            }
            children.clear();
            visible.clear();
            appliedEffect = null;
            appliedRadius = -1f;
        }
    }
}

