package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.ui.ActionBar.Theme;

import java.util.Random;

/** Telegyou: падающий снег поверх приложения. Нажатия не перехватывает. */
public class TelegyouSnow extends View {

    private static final int COUNT = 55;
    private static final long FRAME = 33;

    private static volatile Boolean enabled;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] x = new float[COUNT];
    private final float[] y = new float[COUNT];
    private final float[] r = new float[COUNT];
    private final float[] v = new float[COUNT];
    private final float[] ph = new float[COUNT];
    private final Random random = new Random();
    private long last;
    private long powerChecked;
    private boolean powerSave;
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
        long now = SystemClock.uptimeMillis();
        if (now - powerChecked > 5000) {
            powerChecked = now;
            try {
                PowerManager pm = (PowerManager) getContext().getSystemService(Context.POWER_SERVICE);
                powerSave = pm != null && pm.isPowerSaveMode();
            } catch (Throwable ignored) {
            }
        }
        if (!isOn() || powerSave) {
            last = 0;
            postInvalidateDelayed(1000);
            return;
        }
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
}
