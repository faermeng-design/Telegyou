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

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.ui.ActionBar.Theme;

import java.util.Random;

/**
 * Telegyou: падающий снег поверх приложения + сугроб на поле ввода,
 * который неравномерно накапливается и опадает при нажатии.
 */
public class TelegyouSnow extends View {

    private static final int COUNT = 55;
    private static final long FRAME = 33;
    private static final int TAG_INPUT_SNOW = 0x7e1e7701;

    private static volatile Boolean enabled;
    private static volatile long globalPowerChecked;
    private static volatile boolean globalPowerSave;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] x = new float[COUNT];
    private final float[] y = new float[COUNT];
    private final float[] r = new float[COUNT];
    private final float[] v = new float[COUNT];
    private final float[] ph = new float[COUNT];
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
        try {
            prefs().edit().putBoolean("snow", on).apply();
        } catch (Throwable ignored) {
        }
    }

    private static boolean isPowerSave(Context ctx) {
        long now = SystemClock.uptimeMillis();
        if (now - globalPowerChecked > 5000) {
            globalPowerChecked = now;
            try {
                PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
                globalPowerSave = pm != null && pm.isPowerSaveMode();
            } catch (Throwable ignored) {
            }
        }
        return globalPowerSave;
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
            ph[i] = random.nextFloat() * 6.28f;
        }
        seeded = true;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (!seeded && w > 0 && h > 0) {
            seed(w, h);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        if (!isOn() || isPowerSave(getContext())) {
            last = 0;
            postInvalidateDelayed(1000);
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (!seeded) {
            seed(w, h);
        }
        float dt = last == 0 ? 0 : Math.min(0.1f, (now - last) / 1000f);
        last = now;
        boolean dark = true;
        try {
            dark = Theme.isCurrentThemeDark();
        } catch (Throwable ignored) {
        }
        paint.setColor(dark ? 0xFFFFFFFF : 0xFF8FB8F0);
        float t = (now % 100000L) / 1000f;
        for (int i = 0; i < COUNT; i++) {
            y[i] += v[i] * dt;
            x[i] += (float) Math.sin(t * 0.9f + ph[i]) * AndroidUtilities.density * 10f * dt;
            if (y[i] - r[i] > h) {
                y[i] = -r[i];
                x[i] = random.nextFloat() * w;
            }
            if (x[i] < -r[i]) {
                x[i] = w + r[i];
            } else if (x[i] > w + r[i]) {
                x[i] = -r[i];
            }
            paint.setAlpha(i % 3 == 0 ? 200 : 125);
            canvas.drawCircle(x[i], y[i], r[i], paint);
        }
        postInvalidateDelayed(FRAME);
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) {
            last = 0;
            invalidate();
        }
    }

    // ---- сугроб на поле ввода ----

    private static final class InputSnowState {
        static final int BINS = 20;
        static final int FALL = 28;

        final float[] w = new float[BINS];
        final float[] xs = new float[BINS];
        final float[] ys = new float[BINS];
        final Path path = new Path();
        final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint flake = new Paint(Paint.ANTI_ALIAS_FLAG);

        final float[] fx = new float[FALL];
        final float[] fy = new float[FALL];
        final float[] fvx = new float[FALL];
        final float[] fvy = new float[FALL];
        final float[] fr = new float[FALL];
        final float[] fa = new float[FALL];

        float pile; // 0..1
        long lastTick;
        long lastFall;
        boolean falling;
        final Random rng = new Random();

        InputSnowState() {
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(Math.max(1f, AndroidUtilities.density * 0.8f));
            reseedShape();
        }

        void reseedShape() {
            // неравномерные бугорки по ширине: выше в нескольких местах, плавно сходят по краям
            float p1 = rng.nextFloat() * 6.28f;
            float p2 = rng.nextFloat() * 6.28f;
            for (int i = 0; i < BINS; i++) {
                float u = i / (float) (BINS - 1);
                float edge = (float) Math.sin(u * Math.PI); // 0 по краям, 1 в центре
                float edgeCurve = (float) Math.pow(edge, 0.55);
                float bump = 0.65f
                        + 0.35f * (float) Math.sin(u * 9.5f + p1)
                        + 0.25f * (float) Math.cos(u * 17.0f + p2)
                        + 0.25f * rng.nextFloat();
                w[i] = Math.max(0.15f, edgeCurve * bump);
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

    /** Рисует неравномерно скопившийся снег на верхнем крае поля ввода и падающие при нажатии хлопья. */
    public static void drawInputSnow(Canvas canvas, View host, Rect island) {
        if (canvas == null || host == null || island == null || island.isEmpty()) {
            return;
        }
        if (!isOn() || isPowerSave(host.getContext())) {
            InputSnowState st = stateOf(host, false);
            if (st != null) {
                st.pile = 0f;
                st.falling = false;
                st.lastTick = 0;
            }
            return;
        }

        InputSnowState st = stateOf(host, true);
        long now = SystemClock.uptimeMillis();
        float d = AndroidUtilities.density;

        // постепенное накопление (~28 сек до полного сугроба), без лишних перерисовок когда сугроб уже полон
        if (!st.falling) {
            if (st.lastTick == 0) {
                st.lastTick = now;
            } else if (st.pile < 1f) {
                float dt = Math.min(0.5f, (now - st.lastTick) / 1000f);
                st.lastTick = now;
                st.pile = Math.min(1f, st.pile + dt * 0.036f);
            }
        }

        boolean dark = true;
        try {
            dark = Theme.isCurrentThemeDark();
        } catch (Throwable ignored) {
        }

        float cornerPad = Math.min(island.width() * 0.12f, d * 14f);
        float left = island.left + cornerPad;
        float right = island.right - cornerPad;
        float span = right - left;
        float baseY = island.top + d * 1.2f;

        if (span > d * 20f && st.pile > 0.02f) {
            float maxH = d * 9.5f * st.pile;
            int n = InputSnowState.BINS;
            for (int i = 0; i < n; i++) {
                float u = i / (float) (n - 1);
                st.xs[i] = left + span * u;
                st.ys[i] = baseY - maxH * st.w[i];
            }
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
            // слегка повторяем мягкую линию нижнего края сугроба по капсуле ввода
            st.path.quadTo(left + span * 0.5f, baseY + d * 2.1f, st.xs[0], baseY + d * 0.8f);
            st.path.close();

            st.fill.setColor(dark ? 0xFFF4F8FF : 0xFFEAF2FF);
            st.fill.setAlpha(Math.min(242, (int) (170 + 72 * st.pile)));
            canvas.drawPath(st.path, st.fill);

            st.stroke.setColor(dark ? 0x55FFFFFF : 0x888FB8F0);
            canvas.drawPath(st.path, st.stroke);
        }

        // анимация опадания снега после нажатия (идёт ~0.8 сек, затем замирает)
        if (st.falling) {
            float dt = st.lastFall == 0 ? 0.016f : Math.min(0.05f, (now - st.lastFall) / 1000f);
            st.lastFall = now;
            boolean anyAlive = false;
            st.flake.setColor(dark ? 0xFFFFFFFF : 0xFF8FB8F0);
            for (int i = 0; i < InputSnowState.FALL; i++) {
                if (st.fa[i] <= 0f) {
                    continue;
                }
                st.fvy[i] += d * 360f * dt; // мягкая гравитация
                st.fx[i] += st.fvx[i] * dt;
                st.fy[i] += st.fvy[i] * dt;
                st.fa[i] -= dt * 1.45f;
                if (st.fa[i] > 0f) {
                    anyAlive = true;
                    st.flake.setAlpha((int) (235 * Math.min(1f, st.fa[i])));
                    canvas.drawCircle(st.fx[i], st.fy[i], st.fr[i], st.flake);
                }
            }
            if (anyAlive) {
                host.postInvalidateDelayed(25);
            } else {
                st.falling = false;
                st.lastTick = now;
                st.reseedShape();
                host.postInvalidateDelayed(120);
            }
        } else if (st.pile < 1f) {
            // редкий тик (~8 FPS) только пока сугроб растёт
            host.postInvalidateDelayed(120);
        }
    }

    /** При нажатии на поле ввода весь накопившийся снег опадает вниз. */
    public static void onInputTap(View host, float x, float y, Rect island) {
        if (host == null || island == null || island.isEmpty()) {
            return;
        }
        if (!isOn() || isPowerSave(host.getContext())) {
            return;
        }
        InputSnowState st = stateOf(host, false);
        if (st == null || st.pile <= 0.08f) {
            return;
        }
        float d = AndroidUtilities.density;
        if (x < island.left - d * 8f || x > island.right + d * 8f
                || y < island.top - d * 24f || y > island.bottom + d * 8f) {
            return;
        }
        float cornerPad = Math.min(island.width() * 0.12f, d * 14f);
        float left = island.left + cornerPad;
        float span = Math.max(d * 20f, island.right - cornerPad - left);
        float maxH = d * 9.5f * st.pile;
        float baseY = island.top + d * 1.2f;

        for (int i = 0; i < InputSnowState.FALL; i++) {
            float u = st.rng.nextFloat();
            int bin = Math.min(InputSnowState.BINS - 1, Math.max(0, (int) (u * (InputSnowState.BINS - 1))));
            st.fx[i] = left + span * u;
            st.fy[i] = baseY - maxH * st.w[bin] * (0.3f + 0.7f * st.rng.nextFloat());
            st.fvx[i] = (st.rng.nextFloat() - 0.5f) * d * 55f;
            st.fvy[i] = d * (18f + st.rng.nextFloat() * 45f);
            st.fr[i] = d * (1.4f + st.rng.nextFloat() * 2.2f);
            st.fa[i] = 0.85f + st.rng.nextFloat() * 0.25f;
        }
        st.pile = 0f;
        st.falling = true;
        st.lastFall = SystemClock.uptimeMillis();
        host.invalidate();
    }
}
