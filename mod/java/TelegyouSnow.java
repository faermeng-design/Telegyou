package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.ui.ActionBar.Theme;

import java.util.Random;

/**
 * Telegyou: падающий снег поверх приложения + сугроб на поле ввода,
 * который неравномерно накапливается и опадает при нажатии.
 */
public class TelegyouSnow extends View {

    private static final int COUNT = 120;
    private static final long ACCUMULATION_FRAME_MS = 33;
    private static volatile int fps;
    private long nextFrameNs;
    private boolean framePending;

    private static int validFps(int value) {
        switch (value) {
            case 30: case 60: case 90: case 120: case 144: return value;
            default: return 30;
        }
    }

    public static int snowFps() {
        if (fps == 0) {
            try { fps = validFps(prefs().getInt("snow_fps", 30)); }
            catch (ClassCastException ignored) { fps = 30; }
        }
        return fps;
    }

    public static void setSnowFps(int value) {
        fps = validFps(value);
        prefs().edit().putInt("snow_fps", fps).apply();
        TelegyouSnow layer = snowLayer.get();
        if (layer != null) {
            layer.restartFrames();
        }
    }

    private final android.view.Choreographer.FrameCallback frame = this::tick;

    private void scheduleFrame() {
        if (framePending || !isAttachedToWindow()) return;
        framePending = true;
        android.view.Choreographer.getInstance().postFrameCallback(frame);
    }

    private void tick(long timeNs) {
        framePending = false;
        if (!isOn() || !isShown() || getWindowVisibility() != VISIBLE) return;
        if (timeNs + 500000L < nextFrameNs) {
            scheduleFrame();
            return;
        }
        long period = 1000000000L / snowFps();
        // Keep fractional display intervals without replaying missed frames.
        if (nextFrameNs == 0 || timeNs - nextFrameNs >= period) nextFrameNs = timeNs;
        nextFrameNs += period;
        invalidate();
    }

    private void stopFrames() {
        if (frame != null) android.view.Choreographer.getInstance().removeFrameCallback(frame);
        framePending = false;
        last = nextFrameNs = 0;
        if (resumeSnow != null) removeCallbacks(resumeSnow);
        delayedFrame = false;
    }

    private void restartFrames() {
        stopFrames();
        nextPowerCheck = 0;
        invalidate();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        snowLayer = new java.lang.ref.WeakReference<>(this);
        restartFrames();
    }

    @Override protected void onDetachedFromWindow() {
        stopFrames();
        super.onDetachedFromWindow();
    }

    @Override protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE) restartFrames();
        else stopFrames();
    }
    private static final int TAG_INPUT_SNOW = 0x7e1e7701;

    private static volatile Boolean enabled;
    private static volatile Boolean accumEnabled;
    private static volatile float speedValue, sizeValue;
    private static volatile int intensityValue;
    private static java.lang.ref.WeakReference<TelegyouSnow> snowLayer = new java.lang.ref.WeakReference<>(null);
    private static long nextPowerCheck;
    private static boolean powerSave;
    private static boolean animationsEnabled = true;

    private static boolean motionAllowed(Context c) {
        long now = SystemClock.uptimeMillis();
        if (now >= nextPowerCheck) {
            powerSave = isPowerSave(c);
            try {
                animationsEnabled = android.os.Build.VERSION.SDK_INT >= 26
                        ? android.animation.ValueAnimator.areAnimatorsEnabled()
                        : android.provider.Settings.Global.getFloat(c.getContentResolver(),
                                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f;
            } catch (RuntimeException unavailable) {
                animationsEnabled = true;
            }
            nextPowerCheck = now + 1000L;
        }
        return animationsEnabled && !powerSave;
    }

    private static long frameDelay(boolean animate, boolean saving, boolean busy) {
        if (!animate) return 2000L;
        return saving ? 67L : 0L;
    }

    private boolean delayedFrame;
    private final Runnable resumeSnow = () -> {
        delayedFrame = false;
        invalidate();
    };

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] x = new float[COUNT];
    private final float[] y = new float[COUNT];
    private final float[] r = new float[COUNT];
    private final float[] v = new float[COUNT];
    private final int[] groups = new int[COUNT];
    private final float[] phaseSin = new float[COUNT], phaseCos = new float[COUNT];
    private final float[][] points = new float[6][COUNT*2];
    private final int[] lengths = new int[6];
    private final Random random = new Random();
    private long last;
    private boolean seeded;

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("telegyou_newyear", Context.MODE_PRIVATE);
    }

    public static boolean isOn() {
        Boolean e = enabled;
        if (e == null) {
            try {
                e = prefs().getBoolean("snow", true);
            } catch (Throwable t) {
                e = true;
            }
            enabled = e;
        }
        return e;
    }

    public static void setOn(boolean on) {
        enabled = on;
        TelegyouSnow layer = snowLayer.get();
        if (layer != null) layer.post(layer::restartFrames);
        try { prefs().edit().putBoolean("snow", on).apply(); } catch (Throwable ignored) { }
    }

    private static boolean isPowerSave(Context c) {
        if (c == null) return false;
        try {
            android.os.PowerManager pm = (android.os.PowerManager) c.getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isPowerSaveMode();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean snowAccumulate() {
        Boolean e = accumEnabled;
        if (e == null) {
            try {
                e = prefs().getBoolean("snow_accum", true);
            } catch (Throwable t) {
                e = true;
            }
            accumEnabled = e;
        }
        return e;
    }

    public static void setSnowAccumulate(boolean on) {
        accumEnabled = on;
        try { prefs().edit().putBoolean("snow_accum", on).apply(); } catch (Throwable ignored) { }
    }

    private static float finiteSetting(float value, float low, float high, float fallback) {
        if (Float.isNaN(value) || Float.isInfinite(value)) return fallback;
        return Math.max(low, Math.min(high, value));
    }

    public static float snowSpeed() {
        float current = speedValue;
        if (current > 0) return current;
        try {
            return speedValue = finiteSetting(prefs().getFloat("snow_speed", 1f), 0.25f, 2.5f, 1f);
        } catch (RuntimeException ignored) { return 1f; }
    }

    public static void setSnowSpeed(float speed) {
        speedValue = finiteSetting(speed, 0.25f, 2.5f, 1f);
        try { prefs().edit().putFloat("snow_speed", speedValue).apply(); }
        catch (RuntimeException ignored) { }
    }

    public static float snowSize() {
        float current = sizeValue;
        if (current > 0) return current;
        try {
            return sizeValue = finiteSetting(prefs().getFloat("snow_size", 1f), 0.5f, 2.2f, 1f);
        } catch (RuntimeException ignored) { return 1f; }
    }

    public static void setSnowSize(float size) {
        sizeValue = finiteSetting(size, 0.5f, 2.2f, 1f);
        try { prefs().edit().putFloat("snow_size", sizeValue).apply(); }
        catch (RuntimeException ignored) { }
    }

    public static int snowIntensity() {
        int current = intensityValue;
        if (current > 0) return current;
        try {
            return intensityValue = Math.max(15, Math.min(COUNT, prefs().getInt("snow_intensity", 55)));
        } catch (RuntimeException ignored) { return 55; }
    }

    public static void setSnowIntensity(int count) {
        intensityValue = Math.max(15, Math.min(COUNT, count));
        try { prefs().edit().putInt("snow_intensity", intensityValue).apply(); }
        catch (RuntimeException ignored) { }
    }

    // ---- лёгкое насыпание снега на чаты в списке ----
    private static final java.util.HashMap<Long, Float> CHAT_SNOW = new java.util.HashMap<>();
    private static final Paint CHAT_SNOW_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static long lastChatSnowTick;

    private static long busyUntil;
    public static void deferEffects() { busyUntil = SystemClock.uptimeMillis() + 140; }
    public static boolean busy() { return SystemClock.uptimeMillis() < busyUntil; }
    public static void shedAllChats() {
        if (busy()) { deferEffects(); return; }
        deferEffects();
        synchronized (CHAT_SNOW) {
            CHAT_SNOW.clear();
        }
    }

    public static void shedChat(long dialogId) {
        synchronized (CHAT_SNOW) {
            CHAT_SNOW.remove(dialogId);
        }
    }

    public static void drawChatSnow(Canvas canvas, View cell, long dialogId) {
        if (busy() || !isOn() || !snowAccumulate() || canvas == null || cell == null || dialogId == 0) {
            return;
        }
        int w = cell.getWidth();
        if (w <= 0) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        float level;
        synchronized (CHAT_SNOW) {
            Float cur = CHAT_SNOW.get(dialogId);
            level = cur == null ? 0.25f : cur;
            if (lastChatSnowTick == 0 || now - lastChatSnowTick > 250) {
                level = Math.min(1f, level + 0.015f * snowSpeed());
                CHAT_SNOW.put(dialogId, level);
                if (CHAT_SNOW.size() > 200) {
                    CHAT_SNOW.clear();
                }
            }
        }
        if (now - lastChatSnowTick > 250) {
            lastChatSnowTick = now;
        }
        boolean dark = true;
        try {
            dark = Theme.isCurrentThemeDark();
        } catch (Throwable ignored) {
        }
        float h = AndroidUtilities.dpf2(2.2f) * (0.4f + 0.6f * level) * Math.min(1.4f, snowSize());
        CHAT_SNOW_PAINT.setColor(dark ? 0xD8FFFFFF : 0xCCDCEAFF);
        int pad = AndroidUtilities.dp(14);
        // Sparse frost stays inside the avatar area, away from row separators.
        int count = Math.min(7, 2 + (int) (level * 5));
        for (int i = 0; i < count; i++) {
            float x = pad + AndroidUtilities.dpf2(8 + i * 5);
            float y = AndroidUtilities.dpf2(8 + Math.abs((dialogId + i * 7) % 5));
            canvas.drawCircle(org.telegram.messenger.LocaleController.isRTL ? w - x : x, y,
                    h * (i % 2 == 0 ? .55f : .35f), CHAT_SNOW_PAINT);
        }
    }

    public TelegyouSnow(Context c) {
        super(c);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    private void seed(int w, int h) {
        for (int i = 0; i < COUNT; i++) {
            x[i] = random.nextFloat() * w;
            y[i] = random.nextFloat() * h;
            r[i] = AndroidUtilities.density * (1.1f + random.nextFloat() * 2.1f);
            v[i] = AndroidUtilities.density * (18f + random.nextFloat() * 34f);
            groups[i] = Math.min(2,(int)((r[i]/AndroidUtilities.density-1.1f)/.7f)) + (i%3==0 ? 3 : 0);
            float phase = random.nextFloat() * 6.28f;
            phaseSin[i] = (float)Math.sin(phase);
            phaseCos[i] = (float)Math.cos(phase);
        }
        seeded = true;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0) {
            seed(w, h);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (delayedFrame) {
            removeCallbacks(resumeSnow);
            delayedFrame = false;
        }
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        if (!isOn() || !isShown() || getWindowVisibility() != VISIBLE) {
            last = 0;
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (!seeded) {
            seed(w, h);
        }
        motionAllowed(getContext());
        boolean animate = animationsEnabled;
        float dt = !animate || last == 0 ? 0 : Math.min(0.1f, (now - last) / 1000f);
        last = animate ? now : 0;
        boolean dark = true;
        try {
            dark = Theme.isCurrentThemeDark();
        } catch (Throwable ignored) {
        }
        paint.setColor(dark ? 0xFFFFFFFF : 0xFF8FB8F0);
        float t = (now % 100000L) / 1000f;
        float spd = snowSpeed();
        float sz = snowSize();
        int cnt = snowIntensity();
        float drift = AndroidUtilities.density * 10f * spd * dt;
        float sin = (float)Math.sin(t * .9f) * drift, cos = (float)Math.cos(t * .9f) * drift;
        java.util.Arrays.fill(lengths, 0);
        for (int i = 0; i < cnt; i++) {
            float rad = r[i] * sz;
            y[i] += v[i] * spd * dt;
            x[i] += sin * phaseCos[i] + cos * phaseSin[i];
            if (y[i] - rad > h) {
                y[i] = -rad;
                x[i] = random.nextFloat() * w;
            }
            if (x[i] < -rad) {
                x[i] = w + rad;
            } else if (x[i] > w + rad) {
                x[i] = -rad;
            }
            int group = groups[i];
            points[group][lengths[group]++] = x[i];
            points[group][lengths[group]++] = y[i];
        }
        paint.setStrokeCap(Paint.Cap.ROUND);
        for(int group=0;group<6;group++){
            if(lengths[group]==0)continue;
            paint.setAlpha(group>=3 ? 200 : 125);
            paint.setStrokeWidth(2f * AndroidUtilities.density * sz * (1.45f + .7f * (group%3)));
            canvas.drawPoints(points[group],0,lengths[group],paint);
        }
        long delay = frameDelay(animate, powerSave, busy());
        if (delay > 0) {
            nextFrameNs = 0;
            // Keep the seeded layer visible even when Android disables animations.
            delayedFrame = postDelayed(resumeSnow, delay);
        } else {
            scheduleFrame();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && isOn()) {
            snowLayer = new java.lang.ref.WeakReference<>(this);
            restartFrames();
        }
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) restartFrames();
        else stopFrames();
    }

    // ---- сугроб на поле ввода (живой: хлопья падают и наметают сугроб, снег оседает и осыпается) ----

    private static final class InputSnowState {
        static final int BINS = 28;
        static final int LAND = 7;   // хлопья, которые летят на поле
        static final int FALL = 48;  // осыпающиеся при нажатии комочки
        static final int GLINT = 4;  // искорки на сугробе

        final float[] cap = new float[BINS];   // форма: сколько снега помещается в столбике
        final float[] h = new float[BINS];     // сколько снега лежит (0..cap)
        final float[] tmp = new float[BINS];
        final long[] collapseAt = new long[BINS];
        final float[] xs = new float[BINS];
        final float[] ys = new float[BINS];
        final Path path = new Path();
        final Path shade = new Path();
        final Path icePath = new Path();
        final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint shadeP = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint icePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint iceShine = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint flake = new Paint(Paint.ANTI_ALIAS_FLAG);

        // летящие хлопья
        final float[] lx = new float[LAND];
        final float[] ly = new float[LAND];
        final float[] lvy = new float[LAND];
        final float[] lr = new float[LAND];
        final float[] lph = new float[LAND];
        final boolean[] lOn = new boolean[LAND];

        // осыпание
        final float[] fx = new float[FALL];
        final float[] fy = new float[FALL];
        final float[] fvx = new float[FALL];
        final float[] fvy = new float[FALL];
        final float[] fr = new float[FALL];
        final float[] fa = new float[FALL];

        final float[] gu = new float[GLINT];
        final float[] gt = new float[GLINT];

        long lastTick;
        long nextSpawn;
        long collapseUntil;
        float wind;
        float windTarget;
        long windChange;
        final Random rng = new Random();
        float tapU = 0.5f;
        float ice;
        int lastTextCount = -1;
        long nextDraftCheck;

        float tapDir(int bin, int n) {
            float u = bin / (float) (n - 1);
            return u >= tapU ? 1f : -1f;
        }

        InputSnowState() {
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(Math.max(1f, AndroidUtilities.density * 0.8f));
            reseedShape();
            for (int i = 0; i < GLINT; i++) {
                gu[i] = rng.nextFloat();
                gt[i] = rng.nextFloat() * 6.28f;
            }
        }

        void reseedShape() {
            // неровная форма: несколько бугров, плавно сходит к краям
            float p1 = rng.nextFloat() * 6.28f;
            float p2 = rng.nextFloat() * 6.28f;
            for (int i = 0; i < BINS; i++) {
                float u = i / (float) (BINS - 1);
                float edge = (float) Math.pow(Math.sin(u * Math.PI), 0.5);
                float bump = 0.62f
                        + 0.30f * (float) Math.sin(u * 8.5f + p1)
                        + 0.20f * (float) Math.cos(u * 15.0f + p2)
                        + 0.18f * rng.nextFloat();
                cap[i] = Math.max(0.12f, Math.min(1f, edge * bump));
            }
        }

        float fullness() {
            float a = 0, b = 0;
            for (int i = 0; i < BINS; i++) {
                a += h[i];
                b += cap[i];
            }
            return b <= 0 ? 0 : a / b;
        }

        boolean flakesAlive() {
            for (int i = 0; i < LAND; i++) {
                if (lOn[i]) {
                    return true;
                }
            }
            return false;
        }

        /** Снег оседает: слишком крутые склоны осыпаются к соседям, лишнее у краёв падает. */
        void settle(float dt) {
            float k = Math.min(1f, dt * 5f);
            for (int i = 0; i < BINS; i++) {
                tmp[i] = h[i];
            }
            for (int i = 0; i < BINS - 1; i++) {
                float diff = h[i] - h[i + 1];
                float lim = 0.12f;
                if (Math.abs(diff) > lim) {
                    float move = (Math.abs(diff) - lim) * 0.5f * k * Math.signum(diff);
                    tmp[i] -= move;
                    tmp[i + 1] += move;
                }
            }
            for (int i = 0; i < BINS; i++) {
                h[i] = Math.max(0f, Math.min(cap[i] * 1.08f, tmp[i]));
            }
        }
    }

    private static InputSnowState stateOf(View host, boolean create) {
        Object tag = host.getTag(TAG_INPUT_SNOW);
        if (tag instanceof InputSnowState) {
            return (InputSnowState) tag;
        }
        if (!create) {
            return null;
        }
        InputSnowState st = new InputSnowState();
        host.setTag(TAG_INPUT_SNOW, st);
        return st;
    }

    private static int draftLength(View view) {
        if (view instanceof EditText) {
            CharSequence text = ((EditText) view).getText();
            return text == null ? 0 : text.length();
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            int max = 0;
            for (int i = 0; i < group.getChildCount(); i++) {
                max = Math.max(max, draftLength(group.getChildAt(i)));
            }
            return max;
        }
        return 0;
    }

    /** Рисует живой сугроб на верхнем крае поля ввода: падающие хлопья наметают снег, ветер, искорки. */
    public static void drawInputSnow(Canvas canvas, View host, Rect island) {
        if (canvas == null || host == null || island == null || island.isEmpty()) {
            return;
        }
        if (!isOn() || !snowAccumulate() || !host.isShown() || host.getWindowVisibility() != VISIBLE || !motionAllowed(host.getContext())) {
            InputSnowState st = stateOf(host, false);
            if (st != null && st.lastTick != 0) {
                java.util.Arrays.fill(st.h, 0f);
                java.util.Arrays.fill(st.lOn, false);
                java.util.Arrays.fill(st.fa, 0f);
                st.ice = 0f;
                st.lastTextCount = -1;
                st.lastTick = 0;
            }
            return;
        }

        InputSnowState st = stateOf(host, true);
        long now = SystemClock.uptimeMillis();
        float d = AndroidUtilities.density;
        float dt = st.lastTick == 0 ? 0.016f : Math.min(0.06f, (now - st.lastTick) / 1000f);
        st.lastTick = now;

        // Набранные буквы понемногу «съедают» снежный край, не сбрасывая его целиком.
        int chars = st.lastTextCount;
        if (chars < 0 || now >= st.nextDraftCheck) {
            chars = draftLength(host);
            st.nextDraftCheck = now + 100L;
        }
        if (st.lastTextCount < 0) {
            st.lastTextCount = chars;
        } else if (chars > st.lastTextCount) {
            int added = chars - st.lastTextCount;
            float totalSnow = 0f;
            for (float amount : st.h) totalSnow += amount;
            float remaining = Math.max(0f, totalSnow - added * 0.026f);
            float scale = totalSnow <= 0f ? 0f : remaining / totalSnow;
            for (int i = 0; i < st.h.length; i++) st.h[i] *= scale;
        }
        st.lastTextCount = chars;
        float iceTarget = Math.min(0.52f, st.fullness() * 0.52f);
        st.ice += (iceTarget - st.ice) * Math.min(1f, dt * 1.15f);

        boolean dark = true;
        try {
            dark = Theme.isCurrentThemeDark();
        } catch (Throwable ignored) {
        }

        float cornerPad = Math.min(island.width() * 0.10f, d * 12f);
        float left = island.left + cornerPad;
        float right = island.right - cornerPad;
        float span = right - left;
        float baseY = island.top + d * 1.2f;
        float maxH = d * 11f;
        int n = InputSnowState.BINS;
        if (span < d * 20f) {
            return;
        }

        boolean collapsing = now < st.collapseUntil;

        // ветер меняется плавно
        if (now > st.windChange) {
            st.windChange = now + 2500 + st.rng.nextInt(3500);
            st.windTarget = (st.rng.nextFloat() - 0.5f) * d * 26f;
        }
        st.wind += (st.windTarget - st.wind) * Math.min(1f, dt * 0.8f);

        // осыпание после нажатия: столбики опускаются волной от места нажатия
        if (collapsing) {
            for (int i = 0; i < n; i++) {
                if (st.collapseAt[i] != 0 && now >= st.collapseAt[i] && st.h[i] > 0f) {
                    float before = st.h[i];
                    st.h[i] = Math.max(0f, st.h[i] - dt * 5.5f);
                    if (before > 0.05f && st.rng.nextFloat() < 0.55f) {
                        spawnChunk(st, left + span * (i / (float) (n - 1)), baseY - maxH * before, d, i, n);
                    }
                }
            }
        } else {
            // новые хлопья, пока сугроб не полон (когда полон — изредка, чтобы снег «жил»)
            float full = st.fullness();
            if (now >= st.nextSpawn) {
                float speed = snowSpeed();
                long baseDelay = full < 0.98f ? 320 + st.rng.nextInt(460) : 2200 + st.rng.nextInt(2600);
                st.nextSpawn = now + Math.max(140L, (long) (baseDelay / speed));
                for (int i = 0; i < InputSnowState.LAND; i++) {
                    if (!st.lOn[i]) {
                        st.lOn[i] = true;
                        st.lx[i] = left + span * (0.04f + 0.92f * st.rng.nextFloat());
                        st.ly[i] = baseY - maxH - d * (8f + st.rng.nextFloat() * 10f);
                        st.lvy[i] = d * (18f + st.rng.nextFloat() * 16f);
                        st.lr[i] = d * (1.1f + st.rng.nextFloat() * 1.3f);
                        st.lph[i] = st.rng.nextFloat() * 6.28f;
                        break;
                    }
                }
            }
            st.settle(dt);
        }

        // форма сугроба
        float total = 0f;
        for (int i = 0; i < n; i++) {
            total += st.h[i];
            st.xs[i] = left + span * (i / (float) (n - 1));
            st.ys[i] = baseY - maxH * st.h[i];
        }
        if (total > 0.02f) {
            st.path.rewind();
            st.path.moveTo(st.xs[0], baseY + d * 0.8f);
            st.path.lineTo(st.xs[0], st.ys[0]);
            for (int i = 0; i < n - 1; i++) {
                float mx = (st.xs[i] + st.xs[i + 1]) * 0.5f;
                float my = (st.ys[i] + st.ys[i + 1]) * 0.5f;
                st.path.quadTo(st.xs[i], st.ys[i], mx, my);
            }
            st.path.lineTo(st.xs[n - 1], st.ys[n - 1]);
            st.path.lineTo(st.xs[n - 1], baseY + d * 0.8f);
            st.path.quadTo(left + span * 0.5f, baseY + d * 2.1f, st.xs[0], baseY + d * 0.8f);
            st.path.close();

            float pileK = Math.max(0f, Math.min(1f, total / (n * 0.45f)));
            float pileEase = pileK * pileK * (3f - 2f * pileK);
            st.fill.setColor(dark ? 0xFFF4F8FF : 0xFFEAF2FF);
            // Fade in with actual accumulated volume: no fully-formed white bar on the first flakes.
            st.fill.setAlpha(Math.min(225, (int) (225f * pileEase)));
            canvas.drawPath(st.path, st.fill);

            // мягкая голубая тень снизу — объём
            st.shade.rewind();
            st.shade.moveTo(st.xs[0], baseY + d * 0.8f);
            for (int i = 0; i < n; i++) {
                st.shade.lineTo(st.xs[i], baseY - maxH * st.h[i] * 0.35f);
            }
            st.shade.lineTo(st.xs[n - 1], baseY + d * 0.8f);
            st.shade.close();
            st.shadeP.setColor(dark ? 0x3390B4E6 : 0x2A6E96D2);
            st.shadeP.setAlpha((int) (255 * pileEase));
            canvas.drawPath(st.shade, st.shadeP);

            st.stroke.setColor(dark ? 0x66FFFFFF : 0x888FB8F0);
            st.stroke.setAlpha((int) (255 * pileEase));
            canvas.drawPath(st.path, st.stroke);

            // Тонкая полупрозрачная наледь по кромке: слабеет вместе с сугробом.
            if (st.ice > 0.015f) {
                st.icePath.rewind();
                st.icePath.moveTo(st.xs[0], st.ys[0] + d * 0.25f);
                for (int i = 0; i < n - 1; i++) {
                    float mx = (st.xs[i] + st.xs[i + 1]) * 0.5f;
                    float my = (st.ys[i] + st.ys[i + 1]) * 0.5f + d * 0.2f;
                    st.icePath.quadTo(st.xs[i], st.ys[i] + d * 0.25f, mx, my);
                }
                st.icePath.lineTo(st.xs[n - 1], st.ys[n - 1] + d * 0.25f);
                st.icePaint.setStyle(Paint.Style.STROKE);
                st.icePaint.setStrokeCap(Paint.Cap.ROUND);
                st.icePaint.setStrokeJoin(Paint.Join.ROUND);
                st.icePaint.setStrokeWidth(d * (1.2f + st.ice * 1.4f));
                st.icePaint.setColor(dark ? 0xFFBDEAFF : 0xFF93C8F2);
                st.icePaint.setAlpha((int) (42f * st.ice));
                canvas.drawPath(st.icePath, st.icePaint);
                float shimmer = (0.5f + 0.5f * (float) Math.sin(now / 780f)) * (n - 1);
                int shineBin = Math.max(0, Math.min(n - 1, (int) shimmer));
                st.iceShine.setColor(0xFFFFFFFF);
                st.iceShine.setAlpha((int) (65f * st.ice));
                canvas.drawCircle(st.xs[shineBin], st.ys[shineBin], d * 1.1f, st.iceShine);
            }

            // искорки на верхушке
            st.flake.setColor(0xFFFFFFFF);
            for (int g = 0; g < InputSnowState.GLINT; g++) {
                st.gt[g] += dt * (2.2f + g * 0.4f);
                float tw = (float) Math.sin(st.gt[g]);
                if (tw <= 0.35f) {
                    if (tw < -0.95f) {
                        st.gu[g] = st.rng.nextFloat();
                    }
                    continue;
                }
                int bi = Math.min(n - 1, Math.max(0, (int) (st.gu[g] * (n - 1))));
                if (st.h[bi] < 0.2f) {
                    continue;
                }
                st.flake.setAlpha((int) (255 * (tw - 0.35f) / 0.65f));
                canvas.drawCircle(st.xs[bi], st.ys[bi] + d * 1.6f, d * 0.9f, st.flake);
            }
        }

        // летящие хлопья: падают с покачиванием и ложатся на сугроб
        boolean anyLand = false;
        st.flake.setColor(dark ? 0xFFFFFFFF : 0xFF9CC2F2);
        for (int i = 0; i < InputSnowState.LAND; i++) {
            if (!st.lOn[i]) {
                continue;
            }
            anyLand = true;
            st.lph[i] += dt * 3.2f;
            st.ly[i] += st.lvy[i] * dt;
            st.lx[i] += (st.wind + (float) Math.sin(st.lph[i]) * d * 14f) * dt;
            if (st.lx[i] < left || st.lx[i] > right) {
                st.lOn[i] = false;
                continue;
            }
            float u = (st.lx[i] - left) / span;
            int bi = Math.min(n - 1, Math.max(0, Math.round(u * (n - 1))));
            float top = baseY - maxH * st.h[bi];
            if (st.ly[i] >= top - st.lr[i] * 0.5f) {
                st.lOn[i] = false;
                if (!collapsing) {
                    float add = 0.10f;
                    st.h[bi] += add * 0.5f;
                    if (bi > 0) st.h[bi - 1] += add * 0.25f;
                    if (bi < n - 1) st.h[bi + 1] += add * 0.25f;
                }
                continue;
            }
            float fade = Math.min(1f, (st.ly[i] - (baseY - maxH - d * 19f)) / (d * 7f));
            st.flake.setAlpha((int) (230 * Math.max(0f, fade)));
            canvas.drawCircle(st.lx[i], st.ly[i], st.lr[i], st.flake);
        }

        // осыпающиеся комочки
        boolean anyFall = false;
        st.flake.setColor(dark ? 0xFFFFFFFF : 0xFF8FB8F0);
        for (int i = 0; i < InputSnowState.FALL; i++) {
            if (st.fa[i] <= 0f) {
                continue;
            }
            st.fvy[i] += d * 520f * dt;
            st.fvx[i] *= (1f - Math.min(0.9f, dt * 1.2f));
            st.fx[i] += st.fvx[i] * dt;
            st.fy[i] += st.fvy[i] * dt;
            st.fa[i] -= dt * 1.25f;
            if (st.fa[i] > 0f) {
                anyFall = true;
                st.flake.setAlpha((int) (240 * Math.min(1f, st.fa[i])));
                canvas.drawCircle(st.fx[i], st.fy[i], st.fr[i], st.flake);
            }
        }

        if (!collapsing && st.collapseUntil != 0) {
            st.collapseUntil = 0;
            java.util.Arrays.fill(st.collapseAt, 0L);
            st.reseedShape();
            st.nextSpawn = now + 900;
        }

        if (anyLand || anyFall || collapsing) {
            host.postInvalidateDelayed(busy() || powerSave ? 67L : ACCUMULATION_FRAME_MS);
        } else if (total > 0.2f) {
            // сугроб лежит: редкие искорки и новые хлопья
            host.postInvalidateDelayed(Math.max(60, Math.min(250, st.nextSpawn - now)));
        } else {
            host.postInvalidateDelayed(Math.max(30, Math.min(300, st.nextSpawn - now)));
        }
    }

    private static void spawnChunk(InputSnowState st, float x, float y, float d, int bin, int n) {
        for (int k = 0; k < InputSnowState.FALL; k++) {
            if (st.fa[k] > 0f) {
                continue;
            }
            float dir = st.tapDir(bin, n);
            st.fx[k] = x + (st.rng.nextFloat() - 0.5f) * d * 4f;
            st.fy[k] = y + st.rng.nextFloat() * d * 3f;
            st.fvx[k] = dir * d * (30f + st.rng.nextFloat() * 90f) + (st.rng.nextFloat() - 0.5f) * d * 30f;
            st.fvy[k] = -d * (40f + st.rng.nextFloat() * 90f);
            st.fr[k] = d * (1.2f + st.rng.nextFloat() * 2.4f);
            st.fa[k] = 0.9f + st.rng.nextFloat() * 0.3f;
            return;
        }
    }

    /** При нажатии на поле ввода снег осыпается волной от места нажатия. */
    public static void onInputTap(View host, float x, float y, Rect island) {
        if (host == null || island == null || island.isEmpty()) {
            return;
        }
        if (!isOn() || !snowAccumulate() || !host.isShown() || host.getWindowVisibility() != VISIBLE || !motionAllowed(host.getContext())) {
            return;
        }
        InputSnowState st = stateOf(host, false);
        if (st == null || st.fullness() <= 0.04f) {
            return;
        }
        float d = AndroidUtilities.density;
        if (x < island.left - d * 8f || x > island.right + d * 8f
                || y < island.top - d * 24f || y > island.bottom + d * 8f) {
            return;
        }
        float cornerPad = Math.min(island.width() * 0.10f, d * 12f);
        float left = island.left + cornerPad;
        float span = Math.max(d * 20f, island.right - cornerPad - left);
        float tu = Math.max(0f, Math.min(1f, (x - left) / span));
        long now = SystemClock.uptimeMillis();
        int n = InputSnowState.BINS;
        st.tapU = tu;
        for (int i = 0; i < n; i++) {
            float u = i / (float) (n - 1);
            st.collapseAt[i] = now + (long) (Math.abs(u - tu) * 420f);
        }
        st.collapseUntil = now + 1400;
        java.util.Arrays.fill(st.lOn, false);
        host.invalidate();
    }
}
