#!/bin/bash
M="TMessagesProj/src/main/java/org/telegram/messenger"
UI="TMessagesProj/src/main/java/org/telegram/ui"
cat > "$M/TelegyouTheme.java" <<'JAVAEOF'
package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;

import java.util.TimeZone;

/** Telegyou: цвета, фон, стрик и счётчики мода. */
public class TelegyouTheme {

    public static final String VERSION = "Telegyou 4.0.0";

    public static final String[] ACCENT_NAMES = {
            "Ультрафиолет", "Мята", "Океан", "Закат", "Лайм", "Роза",
            "Золото", "Графит", "Белый", "Малина", "Лаванда", "Изумруд"
    };
    public static final int[] ACCENTS = {
            0xFF9B5CFF, 0xFF2DD4BF, 0xFF38BDF8, 0xFFFB923C, 0xFFA3E635, 0xFFFB7185,
            0xFFFACC15, 0xFF94A3B8, 0xFFF4F4F5, 0xFFE11D74, 0xFFC4B5FD, 0xFF10B981
    };
    public static final String[] BG_NAMES = {
            "Чёрный", "Графит", "Полночь", "Бордо", "Хвоя", "Индиго", "Океан", "Мокко"
    };
    public static final int[] BGS = {
            0xFF000000, 0xFF111113, 0xFF070B1E, 0xFF1A080E, 0xFF06140D, 0xFF0F0828, 0xFF05141C, 0xFF16100C
    };

    /** Растёт при любом изменении оформления, чтобы страницы перерисовывались. */
    public static int version = 0;

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("telegyou_theme", Context.MODE_PRIVATE);
    }

    private static int clamp(int v, int n) {
        return v < 0 || v >= n ? 0 : v;
    }

    public static int accentIndex() {
        try {
            return clamp(prefs().getInt("accent", 0), ACCENTS.length);
        } catch (Throwable t) {
            return 0;
        }
    }

    public static boolean accentAuto() {
        try {
            return prefs().getBoolean("accent_auto", true);
        } catch (Throwable t) {
            return true;
        }
    }

    public static void setAccentAuto(boolean on) {
        try {
            prefs().edit().putBoolean("accent_auto", on).apply();
        } catch (Throwable ignored) {
        }
        version++;
        TelegyouDesignSwitch.version++;
    }

    /** Акцент, подходящий текущей теме (тёмная/светлая). */
    public static int autoAccent() {
        try {
            android.content.res.Resources res = ApplicationLoader.applicationContext.getResources();
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                int id = res.getIdentifier("system_accent1_500", "color", "android");
                if (id != 0) {
                    return res.getColor(id, ApplicationLoader.applicationContext.getTheme());
                }
            }
            boolean dark = (res.getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                    == android.content.res.Configuration.UI_MODE_NIGHT_YES;
            return dark ? 0xFF9B5CFF : 0xFF38BDF8;
        } catch (Throwable t) {
            return ACCENTS[0];
        }
    }

    public static void setAccentIndex(int i) {
        try {
            prefs().edit().putInt("accent", clamp(i, ACCENTS.length)).putBoolean("accent_auto", false).apply();
        } catch (Throwable ignored) {
        }
        version++;
        TelegyouDesignSwitch.version++;
    }

    private static volatile int cachedVersion = -1, cachedAccent, cachedM3Base;
    private static volatile boolean cachedAuto;
    private static volatile long accentReadAt;

    public static int accent() {
        if (ApplicationLoader.applicationContext == null) return ACCENTS[0];
        long now = android.os.SystemClock.uptimeMillis();
        if (cachedVersion != version || (cachedAuto && now - accentReadAt > 1000L)) {
            cachedAuto = accentAuto();
            cachedAccent = cachedAuto ? autoAccent() : ACCENTS[accentIndex()];
            try { cachedM3Base = prefs().contains("bg") ? BGS[bgIndex()] : 0xFF141218; }
            catch (RuntimeException e) { cachedM3Base = 0xFF141218; }
            accentReadAt = now;
            cachedVersion = version;
        }
        return cachedAccent;
    }

    public static int m3BaseColor() {
        if (ApplicationLoader.applicationContext == null) return 0xFF141218;
        accent();
        return cachedM3Base;
    }

    public static int accent2() {
        float[] hsv = new float[3];
        Color.colorToHSV(accent(), hsv);
        hsv[0] = (hsv[0] + 28f) % 360f;
        hsv[2] = Math.max(0.35f, hsv[2] * 0.62f);
        return Color.HSVToColor(hsv);
    }

    /** Цвет текста/значка поверх акцентной заливки. */
    public static int onAccent() {
        return Color.red(accent()) * 0.299 + Color.green(accent()) * 0.587 + Color.blue(accent()) * 0.114 > 175 ? 0xFF111111 : 0xFFFEFEFF;
    }

    public static int bgIndex() {
        try {
            return clamp(prefs().getInt("bg", 0), BGS.length);
        } catch (Throwable t) {
            return 0;
        }
    }

    public static void setBgIndex(int i) {
        try {
            prefs().edit().putInt("bg", clamp(i, BGS.length)).apply();
        } catch (Throwable ignored) {
        }
        version++;
        TelegyouDesignSwitch.version++;
    }

    public static int bgColor() {
        return BGS[bgIndex()];
    }

    public static boolean glass() {
        try {
            return prefs().getBoolean("glass", true);
        } catch (Throwable t) {
            return true;
        }
    }

    public static void setGlass(boolean v) {
        try {
            prefs().edit().putBoolean("glass", v).apply();
        } catch (Throwable ignored) {
        }
        version++;
    }

    public static boolean notifTop() {
        try {
            return prefs().getBoolean("notif_top", false);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void setNotifTop(boolean top) {
        try {
            prefs().edit().putBoolean("notif_top", top).apply();
        } catch (Throwable ignored) {
        }
        version++;
    }

    public static boolean showSeconds() {
        try {
            return prefs().getBoolean("show_seconds", false);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void setShowSeconds(boolean on) {
        try {
            prefs().edit().putBoolean("show_seconds", on).apply();
        } catch (Throwable ignored) {
        }
        version++;
    }

    // ---- стрик: сколько дней подряд заходишь в Telegram с модом ----

    private static long today() {
        long now = System.currentTimeMillis();
        return (now + TimeZone.getDefault().getOffset(now)) / 86400000L;
    }

    public static synchronized void touch() {
        try {
            SharedPreferences p = prefs();
            long day = today();
            long last = p.getLong("last_day", -1);
            if (last == day) {
                return;
            }
            int streak = p.getInt("streak", 0);
            streak = (last == day - 1) ? streak + 1 : 1;
            int best = Math.max(streak, p.getInt("best", 0));
            int total = p.getInt("total", 0) + 1;
            SharedPreferences.Editor e = p.edit();
            e.putLong("last_day", day).putInt("streak", streak).putInt("best", best).putInt("total", total);
            if (p.getLong("first_day", -1) < 0) {
                e.putLong("first_day", day);
            }
            e.apply();
        } catch (Throwable ignored) {
        }
    }

    /** Текущий стрик; если пропущен день, он уже сброшен. */
    public static int streak() {
        try {
            SharedPreferences p = prefs();
            long last = p.getLong("last_day", -1);
            if (last < 0) {
                return 0;
            }
            return today() - last > 1 ? 0 : p.getInt("streak", 0);
        } catch (Throwable t) {
            return 0;
        }
    }

    /** Самолётик летает, если стрик не меньше двух дней. */
    public static boolean streakActive() {
        return streak() >= 2;
    }

    public static int bestStreak() {
        try {
            return prefs().getInt("best", 0);
        } catch (Throwable t) {
            return 0;
        }
    }

    public static int totalDays() {
        try {
            return prefs().getInt("total", 0);
        } catch (Throwable t) {
            return 0;
        }
    }

    public static String daysWord(int n) {
        int a = n % 100;
        int b = n % 10;
        if (a >= 11 && a <= 14) {
            return n + " дней";
        }
        if (b == 1) {
            return n + " день";
        }
        if (b >= 2 && b <= 4) {
            return n + " дня";
        }
        return n + " дней";
    }
}

JAVAEOF
cat > "$UI/TelegyouPlaneView.java" <<'JAVAEOF'
package org.telegram.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.LinearInterpolator;

import org.telegram.messenger.TelegyouTheme;

/** Бумажный самолётик. Есть стрик: летает петлями. Нет стрика: просто лежит. */
public class TelegyouPlaneView extends View {

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path pA = new Path();
    private final Path pB = new Path();
    private final Path pC = new Path();
    private ValueAnimator loop;
    private ValueAnimator hop;
    private float t = 0f;
    private float hopV = 0f;
    private boolean flying;
    private int glowColor = 0;
    private int glowSize = 0;
    private int streakColor = 0;

    public void setStreakDays(int days) {
        streakColor = days < 7 ? 0xFFB8C7D9 : days < 30 ? 0xFF63B3FF : days < 100 ? 0xFFFFC857 : 0xFFFF7B54;
        glowShader = null;
        invalidate();
    }

    private int planeColor() {
        return streakColor != 0 ? streakColor : TelegyouTheme.accent();
    }
    private RadialGradient glowShader;
    private RadialGradient shadowShader;

    public TelegyouPlaneView(Context context) {
        super(context);
        pA.moveTo(96, 8);
        pA.lineTo(6, 44);
        pA.lineTo(38, 56);
        pA.close();
        pB.moveTo(96, 8);
        pB.lineTo(38, 56);
        pB.lineTo(62, 68);
        pB.close();
        pC.moveTo(38, 56);
        pC.lineTo(52, 92);
        pC.lineTo(62, 68);
        pC.close();
        flying = TelegyouTheme.streakActive();
        setOnTouchListener(new OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                    hop();
                }
                return true;
            }
        });
    }

    /** Обновить состояние после смены стрика или цвета. */
    public void refresh() {
        boolean now = TelegyouTheme.streakActive();
        if (now != flying) {
            flying = now;
        }
        glowShader = null;
        if (isAttachedToWindow()) {
            if (flying) {
                startLoop();
            } else {
                stopLoop();
            }
        }
        invalidate();
    }

    public void setFlying(boolean f) {
        flying = f;
        glowShader = null;
        if (isAttachedToWindow()) {
            if (f) {
                startLoop();
            } else {
                stopLoop();
            }
        }
        invalidate();
    }

    private void hop() {
        if (hop != null) {
            hop.cancel();
        }
        hop = ValueAnimator.ofFloat(0f, 1f);
        hop.setDuration(flying ? 900 : 700);
        hop.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                hopV = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        hop.start();
    }

    private void startLoop() {
        if (loop != null) {
            return;
        }
        loop = ValueAnimator.ofFloat(0f, 1f);
        loop.setDuration(5600);
        loop.setRepeatCount(ValueAnimator.INFINITE);
        loop.setInterpolator(new LinearInterpolator());
        loop.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                t = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        loop.start();
    }

    private void stopLoop() {
        if (loop != null) {
            loop.cancel();
            loop = null;
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (flying) {
            startLoop();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        stopLoop();
        if (hop != null) {
            hop.cancel();
        }
    }

    private static int mix(int a, int b, float k) {
        int r = (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * k);
        int g = (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * k);
        int bl = (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k);
        return Color.rgb(r, g, bl);
    }

    private void drawPlane(Canvas c, float size, float cx, float cy, float angle, float bank) {
        int acc = planeColor();
        float s = size / 100f;
        c.save();
        c.translate(cx, cy);
        c.rotate(angle);
        c.scale(s, s * (1f - 0.18f * Math.abs(bank)));
        c.translate(-51f, -50f);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(mix(Color.WHITE, acc, 0.10f));
        c.drawPath(pA, fill);
        fill.setColor(mix(Color.WHITE, acc, 0.30f));
        c.drawPath(pB, fill);
        fill.setColor(mix(Color.WHITE, acc, 0.58f));
        c.drawPath(pC, fill);
        c.restore();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) {
            return;
        }
        float cx = w / 2f;
        float cy = h / 2f;
        float base = Math.min(w, h);
        int acc = planeColor();

        // мягкое свечение за самолётиком
        if (glowShader == null || glowColor != acc || glowSize != (int) base) {
            glowColor = acc;
            glowSize = (int) base;
            glowShader = new RadialGradient(0, 0, base * 0.5f,
                    new int[]{(acc & 0x00FFFFFF) | 0x66000000, (acc & 0x00FFFFFF) | 0x00000000},
                    null, Shader.TileMode.CLAMP);
            shadowShader = new RadialGradient(0, 0, base * 0.5f,
                    new int[]{0x66000000, 0x00000000}, null, Shader.TileMode.CLAMP);
        }
        glow.setShader(glowShader);
        canvas.save();
        canvas.translate(cx, cy);
        glow.setAlpha(flying ? 255 : 150);
        canvas.drawCircle(0, 0, base * 0.5f, glow);
        canvas.restore();

        if (!flying) {
            // лежит: слегка наклонён, внизу мягкая тень
            float lift = (float) Math.sin(hopV * Math.PI) * base * 0.16f;
            float wob = (float) Math.sin(hopV * Math.PI * 3) * 6f * (1f - hopV);
            shadow.setShader(shadowShader);
            canvas.save();
            canvas.translate(cx, cy + base * 0.30f);
            canvas.scale(1f - lift / base * 0.8f, 0.14f);
            canvas.drawCircle(0, 0, base * 0.34f, shadow);
            canvas.restore();
            drawPlane(canvas, base * 0.58f, cx, cy - lift, -9f + wob, 0f);
            return;
        }

        // летает петлёй-восьмёркой со следом и искрами
        double a = t * Math.PI * 2;
        float ax = w * 0.27f;
        float by = h * 0.17f;
        float speedBoost = 1f + hopV * 0.0f;
        for (int k = 16; k >= 1; k--) {
            double tt = a - k * 0.075 * speedBoost;
            float px = cx + ax * (float) Math.sin(tt);
            float py = cy + by * (float) Math.sin(2 * tt);
            float f = 1f - k / 17f;
            dot.setColor(mix(Color.WHITE, acc, 0.45f));
            dot.setAlpha((int) (150 * f));
            canvas.drawCircle(px, py, base * 0.034f * f + 1.5f, dot);
        }
        float x = cx + ax * (float) Math.sin(a);
        float y = cy + by * (float) Math.sin(2 * a);
        double dx = ax * Math.cos(a);
        double dy = by * 2 * Math.cos(2 * a);
        float ang = (float) Math.toDegrees(Math.atan2(dy, dx)) + 24f;
        float bank = (float) Math.cos(2 * a);
        drawPlane(canvas, base * 0.40f, x, y, ang, bank);
        for (int i = 0; i < 7; i++) {
            double ph = (t * 2 + i / 7.0) * Math.PI * 2;
            float sx = cx + (float) Math.cos(i * 2.4) * base * (0.30f + 0.12f * (i % 3));
            float sy = cy + (float) Math.sin(i * 1.7) * base * (0.22f + 0.08f * (i % 2));
            float tw = (float) (0.5 + 0.5 * Math.sin(ph));
            dot.setColor(Color.WHITE);
            dot.setAlpha((int) (200 * tw));
            canvas.drawCircle(sx, sy, base * 0.012f + base * 0.012f * tw, dot);
        }
    }
}

JAVAEOF
cat > "$UI/TelegyouUi.java" <<'JAVAEOF'
package org.telegram.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.PathParser;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.TelegyouTheme;

/** Общие стеклянные детали интерфейса мода Telegyou. */
public class TelegyouUi {

    private static final Typeface M3_REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);
    private static final Typeface M3_MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    public static final String BACK = "M20,11H7.83l5.59,-5.59L12,4l-8,8 8,8 1.41,-1.41L7.83,13H20v-2z";
    public static final String EYE = "M12,4.5C7,4.5 2.73,7.61 1,12c1.73,4.39 6,7.5 11,7.5s9.27,-3.11 11,-7.5c-1.73,-4.39 -6,-7.5 -11,-7.5zM12,17c-2.76,0 -5,-2.24 -5,-5s2.24,-5 5,-5 5,2.24 5,5 -2.24,5 -5,5zM12,9c-1.66,0 -3,1.34 -3,3s1.34,3 3,3 3,-1.34 3,-3 -1.34,-3 -3,-3z";
    public static final String TRASH = "M6,19c0,1.1 0.9,2 2,2h8c1.1,0 2,-0.9 2,-2V7H6v12zM19,4h-3.5l-1,-1h-5l-1,1H5v2h14V4z";
    public static final String GHOST = "M12,2C7.58,2 4,5.58 4,10v12l2.67,-2 2.66,2 2.67,-2 2.67,2 2.66,-2 2.67,2V10c0,-4.42 -3.58,-8 -8,-8zM9,12.25a1.25,1.25 0 1,1 0,-2.5 1.25,1.25 0 0,1 0,2.5zM15,12.25a1.25,1.25 0 1,1 0,-2.5 1.25,1.25 0 0,1 0,2.5z";
    public static final String PALETTE = "M12,3a9,9 0 0,0 0,18c0.83,0 1.5,-0.67 1.5,-1.5 0,-0.39 -0.15,-0.74 -0.39,-1.01 -0.23,-0.26 -0.38,-0.61 -0.38,-0.99 0,-0.83 0.67,-1.5 1.5,-1.5H16c2.76,0 5,-2.24 5,-5 0,-4.42 -4.03,-8 -9,-8zM6.5,12c-0.83,0 -1.5,-0.67 -1.5,-1.5S5.67,9 6.5,9 8,9.67 8,10.5 7.33,12 6.5,12zM9.5,8C8.67,8 8,7.33 8,6.5S8.67,5 9.5,5s1.5,0.67 1.5,1.5S10.33,8 9.5,8zM14.5,8c-0.83,0 -1.5,-0.67 -1.5,-1.5S13.67,5 14.5,5s1.5,0.67 1.5,1.5S15.33,8 14.5,8zM17.5,12c-0.83,0 -1.5,-0.67 -1.5,-1.5S16.67,9 17.5,9s1.5,0.67 1.5,1.5S18.33,12 17.5,12z";
    public static final String ARCHIVE = "M20.54,5.23l-1.39,-1.68C18.88,3.21 18.47,3 18,3H6c-0.47,0 -0.88,0.21 -1.16,0.55L3.46,5.23C3.17,5.57 3,6.02 3,6.5V19c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2V6.5c0,-0.48 -0.17,-0.93 -0.46,-1.27zM12,17.5L6.5,12H10v-2h4v2h3.5L12,17.5zM5.12,5l0.81,-1h12l0.94,1H5.12z";
    public static final String CHART = "M5,9.2h3V19H5V9.2zM10.6,5h2.8v14h-2.8V5zM16.2,13H19v6h-2.8v-6z";
    public static final String KEY = "M12.65,10C11.83,7.67 9.61,6 7,6c-3.31,0 -6,2.69 -6,6s2.69,6 6,6c2.61,0 4.83,-1.67 5.65,-4H17v4h4v-4h2v-4H12.65zM7,14c-1.1,0 -2,-0.9 -2,-2s0.9,-2 2,-2 2,0.9 2,2 -0.9,2 -2,2z";
    public static final String CHEV = "M10,6L8.59,7.41 13.17,12l-4.58,4.59L10,18l6,-6z";
    public static final String CHECK = "M9,16.17L4.83,12l-1.42,1.41L9,19 21,7l-1.41,-1.41z";
    public static final String FIRE = "M13.5,0.67s0.74,2.65 0.74,4.8c0,2.06 -1.35,3.73 -3.41,3.73 -2.07,0 -3.63,-1.67 -3.63,-3.73l0.03,-0.36C5.21,7.51 4,10.62 4,14c0,4.42 3.58,8 8,8s8,-3.58 8,-8C20,8.61 17.41,3.8 13.5,0.67zM11.71,19c-1.78,0 -3.22,-1.4 -3.22,-3.14 0,-1.62 1.05,-2.76 2.81,-3.12 1.77,-0.36 3.6,-1.21 4.62,-2.58 0.39,1.29 0.59,2.65 0.59,4.04 0,2.65 -2.15,4.8 -4.8,4.8z";
    public static final String DASH = "M3,13h8V3H3v10zm0,8h8v-6H3v6zm10,0h8V11h-8v10zm0,-18v6h8V3h-8z";
    public static final String SEND = "M2.01,21L23,12 2.01,3 2,10l15,2 -15,2z";
    public static final String PLUGIN = "M9,2h6l1,2h3v15a2,2 0 0,1-2,2H5a2,2 0 0,1-2-2V4h3V2zM8,8h8v2H8V8zm0,4h8v2H8v-2zm0,4h5v2H8v-2z";
    public static final String ELYX = "M12,2l3,6 6,1-4.5,4.5L17,20l-5,-3-5,3 1.5,-6.5L3,9l6,-1z";
    public static final String EAF = "M4,4h16v12H4V4zm0,14h16v2H4v-2zM7,7h10v2H7V7zm0,4h7v2h-7v-2z";
    public static final String STAR = "M12,17.27L18.18,21l-1.64,-7.03L22,9.24l-7.19,-0.61L12,2 9.19,8.63 2,9.24l5.46,4.73L5.82,21z";

    public interface OnBool {
        void on(boolean v);
    }

    public interface OnClick {
        void run();
    }

    public static int dp(float v) {
        return AndroidUtilities.dp(v);
    }

    public static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    public static int mix(int a, int b, float k) {
        int r = (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * k);
        int g = (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * k);
        int bl = (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k);
        return Color.rgb(r, g, bl);
    }

    /** Стеклянная (или Material 3 Expressive) карточка. */
    public static GradientDrawable glass(float radiusDp) {
        if (org.telegram.messenger.TelegyouExpressive.design()) {
            boolean d = org.telegram.ui.ActionBar.Theme.isCurrentThemeDark();
            int surf = d
                    ? org.telegram.messenger.TelegyouExpressive.cardColor()
                    : org.telegram.messenger.TelegyouExpressive.surface(false);
            GradientDrawable g = new GradientDrawable();
            g.setColor(surf);
            g.setCornerRadius(dp(radiusDp));
            return g;
        }
        boolean gl = TelegyouTheme.glass();
        int[] cols = gl ? new int[]{0x30FFFFFF, 0x0CFFFFFF} : new int[]{0xFF222226, 0xFF18181B};
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, cols);
        g.setCornerRadius(dp(radiusDp));
        g.setStroke(Math.max(1, dp(1)), gl ? 0x38FFFFFF : 0x16FFFFFF);
        return g;
    }

    /** Контрастное поле ввода с тонкой M3 outline-границей. */
    public static GradientDrawable inputBackground(float radiusDp) {
        if (!org.telegram.messenger.TelegyouExpressive.design()) {
            return glass(radiusDp);
        }
        boolean dark = org.telegram.ui.ActionBar.Theme.isCurrentThemeDark();
        GradientDrawable g = new GradientDrawable();
        g.setColor(org.telegram.messenger.TelegyouExpressive.surfaceContainer(dark));
        g.setCornerRadius(dp(radiusDp));
        g.setStroke(Math.max(1, dp(1)), org.telegram.messenger.TelegyouExpressive.outlineVariant(dark));
        return g;
    }

    public static GradientDrawable accentGrad(float radiusDp) {
        if (org.telegram.messenger.TelegyouExpressive.design()) {
            boolean d = org.telegram.ui.ActionBar.Theme.isCurrentThemeDark();
            GradientDrawable g = new GradientDrawable();
            g.setColor(org.telegram.messenger.TelegyouExpressive.m3Accent(d));
            g.setCornerRadius(dp(radiusDp));
            return g;
        }
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{TelegyouTheme.accent(), TelegyouTheme.accent2()});
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    /** Accent roles shared by every custom Telegyou screen. */
    public static int accentColor() {
        return org.telegram.messenger.TelegyouExpressive.design()
                ? org.telegram.messenger.TelegyouExpressive.m3Accent(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark())
                : TelegyouTheme.accent();
    }

    public static int onAccentColor() {
        return org.telegram.messenger.TelegyouExpressive.design()
                ? org.telegram.messenger.TelegyouExpressive.onM3Accent(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark())
                : TelegyouTheme.onAccent();
    }

    public static int adaptColor(int color) {
        if (org.telegram.messenger.TelegyouExpressive.design()
                && !org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()) {
            if ((color & 0x00FFFFFF) == 0x00FFFFFF) {
                int a = (color >>> 24) & 0xFF;
                return a >= 0xCC
                        ? org.telegram.messenger.TelegyouExpressive.onSurface(false)
                        : org.telegram.messenger.TelegyouExpressive.onSurfaceVariant(false);
            }
        }
        return color;
    }

    public static GradientDrawable round(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private static final android.view.animation.DecelerateInterpolator PRESS_IN = new android.view.animation.DecelerateInterpolator();
    private static final OvershootInterpolator PRESS_SPRING = new OvershootInterpolator(1.4f);

    /** Лёгкое нажатие с учётом системной настройки анимаций. */
    public static void press(View v) {
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View x, MotionEvent e) {
                if (android.os.Build.VERSION.SDK_INT >= 26 && !ValueAnimator.areAnimatorsEnabled()) {
                    x.animate().cancel();
                    x.setScaleX(1f);
                    x.setScaleY(1f);
                    return false;
                }
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) {
                    x.animate().cancel();
                    x.animate().scaleX(0.975f).scaleY(0.975f).setDuration(95).setInterpolator(PRESS_IN).start();
                } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                    x.animate().cancel();
                    x.animate().scaleX(1f).scaleY(1f).setDuration(260)
                            .setInterpolator(PRESS_SPRING).start();
                }
                return false;
            }
        });
    }

    public static void tick(View v) {
        try {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        } catch (Throwable ignored) {
        }
    }

    public static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(adaptColor(color));
        t.setIncludeFontPadding(false);
        t.setTypeface(org.telegram.messenger.TelegyouExpressive.design()
                ? (bold ? M3_MEDIUM : M3_REGULAR)
                : (bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT));
        t.setGravity(Gravity.START);
        t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        t.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        t.setHorizontallyScrolling(false);
        return t;
    }

    /** Text for intentionally colored surfaces (accent buttons, image overlays, hero gradients). */
    public static TextView textRaw(Context c, String s, float sp, int color, boolean bold) {
        TextView t = text(c, s, sp, color, bold);
        t.setTextColor(color);
        return t;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    // ---------------------------------------------------------------- значок

    public static class Icon extends View {
        private Path path;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        public Icon(Context c, String data, int color) {
            this(c, data, color, true);
        }

        /** Set adapt=false when the icon sits on a deliberately colored surface. */
        public Icon(Context c, String data, int color, boolean adapt) {
            super(c);
            setPath(data);
            p.setColor(adapt ? adaptColor(color) : color);
        }

        public void setPath(String data) {
            try {
                path = PathParser.createPathFromPathData(data);
                path.setFillType(Path.FillType.EVEN_ODD);
            } catch (Throwable t) {
                path = null;
            }
            invalidate();
        }

        public void setTint(int color) {
            p.setColor(adaptColor(color));
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (path == null) {
                return;
            }
            float s = Math.min(getWidth() - getPaddingLeft() - getPaddingRight(),
                    getHeight() - getPaddingTop() - getPaddingBottom()) / 24f;
            canvas.save();
            canvas.translate((getWidth() - 24f * s) / 2f, (getHeight() - 24f * s) / 2f);
            canvas.scale(s, s);
            canvas.drawPath(path, p);
            canvas.restore();
        }
    }

    /** Квадратик с градиентом акцента (или M3 primaryContainer) и значком внутри. */
    public static View iconBox(Context c, String path, int sizeDp) {
        FrameLayout f = new FrameLayout(c);
        if (org.telegram.messenger.TelegyouExpressive.design()) {
            boolean d = org.telegram.ui.ActionBar.Theme.isCurrentThemeDark();
            f.setBackground(round(org.telegram.messenger.TelegyouExpressive.primaryContainer(d), sizeDp * 0.36f));
            Icon ic = new Icon(c, path, org.telegram.messenger.TelegyouExpressive.m3Accent(d));
            int in = (int) (sizeDp * 0.54f);
            f.addView(ic, new FrameLayout.LayoutParams(dp(in), dp(in), Gravity.CENTER));
            f.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
            return f;
        }
        f.setBackground(accentGrad(sizeDp * 0.3f));
        Icon ic = new Icon(c, path, TelegyouTheme.onAccent());
        int in = (int) (sizeDp * 0.54f);
        FrameLayout.LayoutParams l = new FrameLayout.LayoutParams(dp(in), dp(in), Gravity.CENTER);
        f.addView(ic, l);
        f.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return f;
    }

    // ---------------------------------------------------------------- переключатель

    public static class Sw extends View {
        private boolean checked;
        private float prog;
        private ValueAnimator anim;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        public Sw(Context c, boolean checked) {
            super(c);
            this.checked = checked;
            this.prog = checked ? 1f : 0f;
        }

        public boolean isChecked() {
            return checked;
        }

        public void setChecked(boolean v, boolean animate) {
            if (checked == v) {
                return;
            }
            checked = v;
            if (anim != null) {
                anim.cancel();
                anim = null;
            }
            if (!animate || !isAttachedToWindow()) {
                prog = v ? 1f : 0f;
                invalidate();
                return;
            }
            anim = ValueAnimator.ofFloat(prog, v ? 1f : 0f);
            anim.setDuration(240);
            anim.setInterpolator(new OvershootInterpolator(1.4f));
            anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator a) {
                    prog = (Float) a.getAnimatedValue();
                    invalidate();
                }
            });
            anim.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            if (anim != null) {
                anim.cancel();
                anim = null;
            }
            prog = checked ? 1f : 0f;
            super.onDetachedFromWindow();
        }

        @Override
        protected void onMeasure(int w, int h) {
            setMeasuredDimension(dp(52), dp(32));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (org.telegram.messenger.TelegyouExpressive.drawM3Switch(this, canvas, getWidth(), getHeight(), prog, org.telegram.ui.ActionBar.Theme.isCurrentThemeDark())) {
                return;
            }
            float k = Math.max(0f, Math.min(1f, prog));
            r.set(0, 0, getWidth(), getHeight());
            p.setStyle(Paint.Style.FILL);
            p.setColor(mix(0x40FFFFFF, TelegyouTheme.accent(), k) | 0xFF000000);
            if (k < 1f) {
                p.setColor(mix(0xFF3A3A40, TelegyouTheme.accent(), k));
            }
            canvas.drawRoundRect(r, getHeight() / 2f, getHeight() / 2f, p);
            float rad = getHeight() / 2f - dp(4);
            float x = getHeight() / 2f + prog * (getWidth() - getHeight());
            p.setColor(0x33000000);
            canvas.drawCircle(x, getHeight() / 2f + dp(1), rad + dp(1), p);
            p.setColor(0xFFFFFFFF);
            canvas.drawCircle(x, getHeight() / 2f, rad, p);
        }
    }

    // ---------------------------------------------------------------- строки

    public static class SwitchRow extends LinearLayout {
        private final Sw sw;
        private final OnBool cb;

        public SwitchRow(Context c, String title, String sub, boolean checked, OnBool cb) {
            super(c);
            this.cb = cb;
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(dp(20), dp(15), dp(18), dp(15));
            LinearLayout col = new LinearLayout(c);
            col.setOrientation(VERTICAL);
            col.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            TextView titleView = text(c, title, 17, 0xFFFFFFFF, true);
            titleView.setMaxLines(2);
            titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
            col.addView(titleView, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            if (sub != null && sub.length() > 0) {
                TextView s = text(c, sub, 13.5f, 0x99FFFFFF, false);
                s.setMaxLines(3);
                s.setEllipsize(android.text.TextUtils.TruncateAt.END);
                s.setPadding(0, dp(4), 0, 0);
                col.addView(s, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            addView(col, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (org.telegram.messenger.TelegyouExpressive.design()) {
                setMinimumHeight(dp(64));
                press(this);
            }
            sw = new Sw(c, checked);
            LayoutParams sl = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sl.leftMargin = dp(12);
            addView(sw, sl);
            setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    boolean now = !sw.isChecked();
                    sw.setChecked(now, true);
                    tick(v);
                    if (SwitchRow.this.cb != null) {
                        SwitchRow.this.cb.on(now);
                    }
                }
            });
        }

        public void setChecked(boolean v) {
            sw.setChecked(v, true);
        }

        public boolean isChecked() {
            return sw.isChecked();
        }
    }

    public static View arrowRow(Context c, String title, String value, final OnClick click) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(20), dp(17), dp(16), dp(17));
        if (org.telegram.messenger.TelegyouExpressive.design()) {
            row.setMinimumHeight(dp(64));
            press(row);
        }
        TextView titleView = text(c, title, 17, 0xFFFFFFFF, true);
        titleView.setMaxLines(2);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(titleView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (value != null) {
            TextView v = text(c, value, 15, withAlpha(TelegyouTheme.accent(), 255), true);
            v.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            v.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_END);
            v.setMaxLines(1);
            v.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            v.setMaxWidth(dp(110));
            LinearLayout.LayoutParams valueLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            valueLp.leftMargin = dp(8);
            row.addView(v, valueLp);
        }
        Icon ch = new Icon(c, CHEV, 0x80FFFFFF);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(dp(22), dp(22));
        cl.leftMargin = dp(4);
        row.addView(ch, cl);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tick(v);
                if (click != null) {
                    click.run();
                }
            }
        });
        return row;
    }

    public static LinearLayout card(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        if (org.telegram.messenger.TelegyouExpressive.design()) {
            l.setBackground(round(org.telegram.messenger.TelegyouExpressive.surfaceContainer(
                    org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()), 28));
            l.setClipToOutline(true);
            l.setElevation(0f);
        } else {
            l.setBackground(glass(24));
        }
        LinearLayout.LayoutParams p = matchWrap();
        p.leftMargin = dp(16);
        p.rightMargin = dp(16);
        l.setLayoutParams(p);
        return l;
    }

    public static View divider(Context c) {
        View v = new View(c);
        if (org.telegram.messenger.TelegyouExpressive.design()) {
            v.setBackgroundColor(org.telegram.messenger.TelegyouExpressive.surface());
            v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2)));
            return v;
        } else {
            v.setBackgroundColor(0x14FFFFFF);
        }
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.5f)));
        p.leftMargin = dp(20);
        p.rightMargin = dp(20);
        v.setLayoutParams(p);
        return v;
    }

    public static TextView section(Context c, String s) {
        int col = org.telegram.messenger.TelegyouExpressive.design()
                ? org.telegram.messenger.TelegyouExpressive.m3Accent(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark())
                : 0x99FFFFFF;
        TextView t = text(c, s, 14.5f, col, true);
        LinearLayout.LayoutParams p = matchWrap();
        p.leftMargin = dp(24);
        p.topMargin = dp(24);
        p.bottomMargin = dp(10);
        t.setLayoutParams(p);
        return t;
    }

    public static TextView note(Context c, String s) {
        TextView t = text(c, s, 13.5f, 0x80FFFFFF, false);
        t.setLineSpacing(0, 1.12f);
        LinearLayout.LayoutParams p = matchWrap();
        p.leftMargin = dp(24);
        p.rightMargin = dp(24);
        p.topMargin = dp(10);
        t.setLayoutParams(p);
        return t;
    }

    // ---------------------------------------------------------------- живой фон

    public static class Bg extends View {
        private final Paint base = new Paint();
        private final Paint blob = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheen = new Paint();
        private ValueAnimator anim;
        private float t;
        private RadialGradient shader;
        private int shaderColor;
        private int shaderR;
        private int shaderAlphaKind = -1;

        public Bg(Context c) {
            super(c);
        }

        public void refresh() {
            shader = null;
            if (org.telegram.messenger.TelegyouExpressive.design()) {
                stopAnimation();
            } else if (isAttachedToWindow()) {
                startAnimation();
            }
            invalidate();
        }

        private void startAnimation() {
            if (anim != null || org.telegram.messenger.TelegyouExpressive.design()) return;
            anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(26000);
            anim.setRepeatCount(ValueAnimator.INFINITE);
            anim.setInterpolator(new LinearInterpolator());
            anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator a) {
                    t = (Float) a.getAnimatedValue();
                    invalidate();
                }
            });
            anim.start();
        }

        private void stopAnimation() {
            if (anim != null) {
                anim.cancel();
                anim = null;
            }
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            startAnimation();
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            stopAnimation();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (org.telegram.messenger.TelegyouExpressive.design()) {
                canvas.drawColor(org.telegram.messenger.TelegyouExpressive.surfaceContainerLow());
                return;
            }
            int w = getWidth();
            int h = getHeight();
            base.setColor(TelegyouTheme.bgColor());
            canvas.drawRect(0, 0, w, h, base);
            boolean gl = TelegyouTheme.glass();
            int acc = TelegyouTheme.accent();
            int acc2 = TelegyouTheme.accent2();
            int rad = (int) (Math.max(w, h) * 0.62f);
            if (shader == null || shaderR != rad || shaderColor != acc) {
                shaderR = rad;
                shaderColor = acc;
                shader = new RadialGradient(0, 0, rad,
                        new int[]{0xFFFFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP);
            }
            double a = t * Math.PI * 2;
            int strength = gl ? 120 : 38;
            blob.setShader(shader);
            // три медленно плывущих цветных пятна, сквозь которые «светит» стекло
            drawBlob(canvas, w * (0.18f + 0.12f * (float) Math.sin(a)), h * (0.12f + 0.06f * (float) Math.cos(a)), acc, strength);
            drawBlob(canvas, w * (0.92f + 0.08f * (float) Math.cos(a * 2)), h * (0.48f + 0.10f * (float) Math.sin(a)), acc2, (int) (strength * 0.9f));
            drawBlob(canvas, w * (0.30f + 0.14f * (float) Math.sin(a * 3)), h * (0.92f + 0.05f * (float) Math.cos(a * 2)), acc, (int) (strength * 0.75f));
            if (gl) {
                // блик, медленно скользящий по экрану
                float x = (t * 2.2f - 0.6f) * w;
                sheen.setShader(new android.graphics.LinearGradient(x, 0, x + w * 0.5f, h * 0.4f,
                        new int[]{0x00FFFFFF, 0x0DFFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, w, h, sheen);
            }
        }

        private void drawBlob(Canvas canvas, float x, float y, int color, int alpha) {
            blob.setColorFilter(new android.graphics.PorterDuffColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN));
            blob.setAlpha(alpha);
            canvas.save();
            canvas.translate(x, y);
            canvas.drawCircle(0, 0, shaderR, blob);
            canvas.restore();
        }
    }
}

JAVAEOF
cat > "$UI/TelegyouPage.java" <<'JAVAEOF'
package org.telegram.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.TelegyouDesignSwitch;
import org.telegram.messenger.TelegyouExpressive;
import org.telegram.messenger.TelegyouTheme;
import org.telegram.messenger.TelegyouTranslate;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

/** Основа всех страниц мода: живой фон (или M3 Expressive), своя шапка со стрелкой, карточки. */
public abstract class TelegyouPage extends BaseFragment {

    protected FrameLayout root;
    protected LinearLayout list;
    protected TelegyouUi.Bg bg;
    protected ScrollView scroll;
    protected Context ctx;
    private FrameLayout backBtn;
    private TelegyouUi.Icon backArrow;
    private int builtVersion = -1;
    private int builtDesignVersion = -1;
    private int builtLangVersion = -1;
    private boolean builtDark;

    /** Заголовок страницы или null, если страница рисует шапку сама. */
    protected abstract String pageTitle();

    protected abstract void build(Context c, LinearLayout list);

    @Override
    public View createView(Context context) {
        ctx = context;
        actionBar.setAddToContainer(false);
        root = new FrameLayout(context);
        fragmentView = root;
        bg = new TelegyouUi.Bg(context);
        root.addView(bg, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setFillViewport(true);
        scroll.setNestedScrollingEnabled(true);
        list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        slp.topMargin = AndroidUtilities.statusBarHeight + TelegyouUi.dp(60);
        slp.bottomMargin = AndroidUtilities.navigationBarHeight;
        root.addView(scroll, slp);

        // Auto-download gaps in the mod's translation for Telegram's active language.
        TelegyouTranslate.ensureTelegramLanguage(currentAccount);

        // кнопка «назад» — стеклянный (или M3) кружок
        FrameLayout back = new FrameLayout(context);
        backBtn = back;
        back.setBackground(org.telegram.messenger.TelegyouExpressive.design() ? TelegyouUi.round(TelegyouExpressive.surfaceContainerLow(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()), 22) : TelegyouUi.glass(22));
        TelegyouUi.Icon arrow = new TelegyouUi.Icon(context, TelegyouUi.BACK, org.telegram.messenger.TelegyouExpressive.design() ? org.telegram.messenger.TelegyouExpressive.onSurface(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()) : Color.WHITE);
        backArrow = arrow;
        back.addView(arrow, new FrameLayout.LayoutParams(TelegyouUi.dp(22), TelegyouUi.dp(22), Gravity.CENTER));
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(TelegyouUi.dp(44), TelegyouUi.dp(44), Gravity.TOP | Gravity.LEFT);
        bl.leftMargin = TelegyouUi.dp(14);
        bl.topMargin = AndroidUtilities.statusBarHeight + TelegyouUi.dp(10);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TelegyouUi.tick(v);
                finishFragment();
            }
        });
        TelegyouUi.press(back);
        root.addView(back, bl);

        rebuild();
        return root;
    }

    protected void rebuild() {
        if (list == null) {
            return;
        }
        builtVersion = TelegyouTheme.version;
        builtDesignVersion = TelegyouDesignSwitch.version;
        builtLangVersion = TelegyouTranslate.version;
        builtDark = org.telegram.ui.ActionBar.Theme.isCurrentThemeDark();
        if (backBtn != null) {
            backBtn.setBackground(org.telegram.messenger.TelegyouExpressive.design() ? TelegyouUi.round(TelegyouExpressive.surfaceContainerLow(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()), 22) : TelegyouUi.glass(22));
        }
        if (backArrow != null) {
            backArrow.setTint(org.telegram.messenger.TelegyouExpressive.design() ? org.telegram.messenger.TelegyouExpressive.onSurface(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()) : Color.WHITE);
        }
        list.removeAllViews();
        list.setPadding(0, TelegyouUi.dp(8), 0, TelegyouUi.dp(28));
        String title = pageTitle();
        if (title != null) {
            TextView t = TelegyouUi.text(ctx, title, 34, org.telegram.messenger.TelegyouExpressive.design() ? org.telegram.messenger.TelegyouExpressive.onSurface(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()) : Color.WHITE, true);
            LinearLayout.LayoutParams p = TelegyouUi.matchWrap();
            p.leftMargin = TelegyouUi.dp(22);
            p.rightMargin = TelegyouUi.dp(22);
            p.bottomMargin = TelegyouUi.dp(14);
            list.addView(t, p);
        }
        if (bg != null) {
            bg.refresh();
        }
        build(ctx, list);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (builtVersion != TelegyouTheme.version
                || builtDesignVersion != TelegyouDesignSwitch.version
                || builtLangVersion != TelegyouTranslate.version
                || builtDark != org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()) {
            rebuild();
        }
    }

    @Override
    public boolean isLightStatusBar() {
        return org.telegram.messenger.TelegyouExpressive.design() && !org.telegram.ui.ActionBar.Theme.isCurrentThemeDark();
    }

    @Override
    public int getNavigationBarColor() {
        return TelegyouTheme.bgColor();
    }
}

JAVAEOF
cat > "$UI/TelegyouSettingsFragment.java" <<'JAVAEOF'
package org.telegram.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.GhostMode;
import org.telegram.messenger.TelegyouExpressive;
import org.telegram.messenger.TelegyouStyle;
import org.telegram.messenger.TelegyouTheme;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.Theme;

/** Главная страница настроек мода Telegyou. */
public class TelegyouSettingsFragment extends TelegyouPage {

    private static final String CHANNEL = "https://t.me/telegyoumod";
    private static final String[] GHOST_KEYS = {"no_online", "no_typing", "no_stories", "no_read"};

    private int taps = 0;
    private long lastTap = 0;
    private TelegyouPlaneView plane;

    @Override
    protected String pageTitle() {
        return null;
    }

    private int ghostCount() {
        int n = 0;
        for (int i = 0; i < GHOST_KEYS.length; i++) {
            if (GhostMode.get(GHOST_KEYS[i])) {
                n++;
            }
        }
        return n;
    }

    private LinearLayout tile(Context c, String icon, String title, String sub, final TelegyouUi.OnClick click) {
        LinearLayout t = new LinearLayout(c);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(18), TelegyouUi.dp(14), TelegyouUi.dp(18));
        t.setBackground(org.telegram.messenger.TelegyouExpressive.design() ? TelegyouUi.round(TelegyouExpressive.surfaceContainerLow(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()), 26) : TelegyouUi.glass(26));
        t.addView(TelegyouUi.iconBox(c, icon, 46));
        TextView tt = TelegyouUi.text(c, title, 18, org.telegram.messenger.TelegyouExpressive.design() ? org.telegram.messenger.TelegyouExpressive.onSurface(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()) : Color.WHITE, true);
        tt.setMaxLines(2);
        tt.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tl = TelegyouUi.matchWrap();
        tl.topMargin = TelegyouUi.dp(26);
        t.addView(tt, tl);
        TextView ts = TelegyouUi.text(c, sub, 13.5f, org.telegram.messenger.TelegyouExpressive.design() ? org.telegram.messenger.TelegyouExpressive.onSurfaceVariant(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()) : 0x99FFFFFF, false);
        ts.setMaxLines(3);
        ts.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams sl = TelegyouUi.matchWrap();
        sl.topMargin = TelegyouUi.dp(5);
        t.addView(ts, sl);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TelegyouUi.tick(v);
                click.run();
            }
        });
        TelegyouUi.press(t);
        return t;
    }

    private LinearLayout row2(Context c, View a, View b) {
        LinearLayout r = new LinearLayout(c);
        r.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        ap.rightMargin = TelegyouUi.dp(6);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        bp.leftMargin = TelegyouUi.dp(6);
        r.addView(a, ap);
        r.addView(b, bp);
        LinearLayout.LayoutParams rp = TelegyouUi.matchWrap();
        rp.leftMargin = TelegyouUi.dp(16);
        rp.rightMargin = TelegyouUi.dp(16);
        rp.topMargin = TelegyouUi.dp(12);
        r.setLayoutParams(rp);
        return r;
    }

    @Override
    protected void build(final Context c, LinearLayout list) {
        TelegyouTheme.touch();

        // ---- шапка: самолётик, название, версия
        LinearLayout hero = new LinearLayout(c);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);

        plane = new TelegyouPlaneView(c);
        hero.addView(plane, new LinearLayout.LayoutParams(TelegyouUi.dp(260), TelegyouUi.dp(210)));

        TextView name = TelegyouUi.text(c, "Telegyou", 38, org.telegram.messenger.TelegyouExpressive.design() ? org.telegram.messenger.TelegyouExpressive.onSurface(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()) : Color.WHITE, true);
        hero.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView ver = TelegyouUi.text(c, TelegyouTheme.VERSION, 16, org.telegram.messenger.TelegyouExpressive.design() ? org.telegram.messenger.TelegyouExpressive.onSurfaceVariant(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()) : 0xA0FFFFFF, false);
        ver.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(8), TelegyouUi.dp(18), TelegyouUi.dp(8));
        ver.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                long now = System.currentTimeMillis();
                taps = (now - lastTap < 1400) ? taps + 1 : 1;
                lastTap = now;
                TelegyouUi.tick(v);
                if (taps >= 5) {
                    taps = 0;
                    presentFragment(new TelegyouAdminFragment());
                }
            }
        });
        hero.addView(ver, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int streak = TelegyouTheme.streak();
        LinearLayout pill = new LinearLayout(c);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(TelegyouUi.dp(16), TelegyouUi.dp(11), TelegyouUi.dp(20), TelegyouUi.dp(11));
        pill.setBackground(org.telegram.messenger.TelegyouExpressive.design() ? TelegyouUi.round(TelegyouExpressive.surfaceContainerLow(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()), 26) : TelegyouUi.glass(26));
        TelegyouUi.Icon fire = new TelegyouUi.Icon(c, TelegyouUi.FIRE, streak >= 2 ? 0xFFFFB454 : 0x80FFFFFF);
        pill.addView(fire, new LinearLayout.LayoutParams(TelegyouUi.dp(20), TelegyouUi.dp(20)));
        String pt = streak >= 2 ? "Стрик: " + TelegyouTheme.daysWord(streak) : "Зайди завтра, чтобы начать стрик";
        TextView ptv = TelegyouUi.text(c, pt, 15, org.telegram.messenger.TelegyouExpressive.design() ? org.telegram.messenger.TelegyouExpressive.onSurface(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()) : Color.WHITE, true);
        LinearLayout.LayoutParams ppl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ppl.leftMargin = TelegyouUi.dp(8);
        pill.addView(ptv, ppl);
        pill.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TelegyouUi.tick(v);
                presentFragment(new TelegyouStatsFragment());
            }
        });
        TelegyouUi.press(pill);
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pl.topMargin = TelegyouUi.dp(8);
        hero.addView(pill, pl);

        list.addView(hero, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // ---- плитки
        View t1 = tile(c, TelegyouUi.GHOST, "Призрак", ghostCount() == 0 ? "Выключен" : "Включено: " + ghostCount() + " из 4", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouGhostFragment());
            }
        });
        View t2 = tile(c, TelegyouUi.TRASH, "Удалённые", GhostMode.get("keep_deleted") ? "Сохраняются" : "Выключено", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouDeletedFragment());
            }
        });
        list.addView(row2(c, t1, t2));

        View t3 = tile(c, TelegyouUi.PALETTE, "Внешний вид", TelegyouTheme.ACCENT_NAMES[TelegyouTheme.accentIndex()], new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouLookFragment());
            }
        });
        View t4 = tile(c, TelegyouUi.EYE, "Вид удалённых", "Прозрачность " + TelegyouStyle.dimPercent() + "%", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouMarksFragment());
            }
        });
        list.addView(row2(c, t3, t4));

        View t5 = tile(c, TelegyouUi.CHART, "Статистика", "Дней в моде: " + TelegyouTheme.totalDays(), new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouStatsFragment());
            }
        });
        View t6 = tile(c, TelegyouUi.SEND, "Наш канал", "t.me/telegyoumod", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                Browser.openUrl(getParentActivity(), CHANNEL);
            }
        });
        list.addView(row2(c, t5, t6));
    }
}

JAVAEOF
cat > "$UI/TelegyouGhostFragment.java" <<'JAVAEOF'
package org.telegram.ui;

import android.content.Context;
import android.widget.LinearLayout;

import org.telegram.messenger.GhostMode;

/** Режим призрака: что скрывать от собеседников. */
public class TelegyouGhostFragment extends TelegyouPage {

    private static final String[][] ITEMS = {
            {"no_online", "Скрывать статус онлайна", "Твой статус «в сети» не обновляется"},
            {"no_typing", "Скрывать «печатает»", "Собеседник не видит, что ты пишешь"},
            {"no_read", "Не читать сообщения", "Собеседник не увидит «прочитано»"},
            {"no_stories", "Скрывать просмотр историй", "Автор не узнает, что ты смотрел(а)"},
    };

    private TelegyouUi.SwitchRow master;
    private final java.util.ArrayList<TelegyouUi.SwitchRow> rows = new java.util.ArrayList<>();

    @Override
    protected String pageTitle() {
        return "Режим призрака";
    }

    private boolean anyOn() {
        for (int i = 0; i < ITEMS.length; i++) {
            if (GhostMode.get(ITEMS[i][0])) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected void build(Context c, LinearLayout list) {
        rows.clear();
        LinearLayout top = TelegyouUi.card(c);
        master = new TelegyouUi.SwitchRow(c, "Режим призрака", "Включает все функции ниже сразу", anyOn(), new TelegyouUi.OnBool() {
            @Override
            public void on(boolean v) {
                for (int i = 0; i < ITEMS.length; i++) {
                    GhostMode.set(ITEMS[i][0], v);
                    rows.get(i).setChecked(v);
                }
            }
        });
        top.addView(master);
        list.addView(top);

        list.addView(TelegyouUi.section(c, "Выбери, что скрывать"));
        LinearLayout card = TelegyouUi.card(c);
        for (int i = 0; i < ITEMS.length; i++) {
            final String key = ITEMS[i][0];
            TelegyouUi.SwitchRow r = new TelegyouUi.SwitchRow(c, ITEMS[i][1], ITEMS[i][2], GhostMode.get(key), new TelegyouUi.OnBool() {
                @Override
                public void on(boolean v) {
                    GhostMode.set(key, v);
                    master.setChecked(anyOn());
                }
            });
            rows.add(r);
            if (i > 0) {
                card.addView(TelegyouUi.divider(c));
            }
            card.addView(r);
        }
        list.addView(card);

        list.addView(TelegyouUi.note(c, "Заблокировано запросов: " + GhostMode.blocked()
                + ". Сообщения и истории работают как обычно, просто собеседник ничего не узнаёт."));
    }
}

JAVAEOF
cat > "$UI/TelegyouDeletedFragment.java" <<'JAVAEOF'
package org.telegram.ui;

import android.content.Context;
import android.widget.LinearLayout;

import org.telegram.messenger.GhostMode;
import org.telegram.messenger.TelegyouStyle;

/** Удалённые сообщения и сгорающие фото: что сохранять. */
public class TelegyouDeletedFragment extends TelegyouPage {

    @Override
    protected String pageTitle() {
        return "Удалённые";
    }

    @Override
    protected void build(final Context c, LinearLayout list) {
        LinearLayout card = TelegyouUi.card(c);
        card.addView(new TelegyouUi.SwitchRow(c, "Сохранять удалённые", "Что удалит собеседник, останется у тебя",
                GhostMode.get("keep_deleted"), new TelegyouUi.OnBool() {
            @Override
            public void on(boolean v) {
                GhostMode.set("keep_deleted", v);
            }
        }));
        card.addView(TelegyouUi.divider(c));
        card.addView(new TelegyouUi.SwitchRow(c, "Сгорающие не исчезают", "Фото и голосовые можно открывать много раз",
                GhostMode.get("keep_burn"), new TelegyouUi.OnBool() {
            @Override
            public void on(boolean v) {
                GhostMode.set("keep_burn", v);
            }
        }));
        list.addView(card);

        list.addView(TelegyouUi.section(c, "Как это выглядит"));
        LinearLayout card2 = TelegyouUi.card(c);
        card2.addView(TelegyouUi.arrowRow(c, "Вид удалённых", TelegyouStyle.dimPercent() + "%", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouMarksFragment());
            }
        }));
        list.addView(card2);
        list.addView(TelegyouUi.note(c, "Удалённое сообщение остаётся в чате с пометкой. Её значок и прозрачность выбираются на странице «Вид удалённых»."));
    }
}

JAVAEOF
cat > "$UI/TelegyouMarksFragment.java" <<'JAVAEOF'
package org.telegram.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import org.telegram.messenger.TelegyouStyle;
import org.telegram.messenger.TelegyouTheme;

import java.util.ArrayList;

/** Вид удалённых сообщений: пометка и прозрачность с живым предпросмотром. */
public class TelegyouMarksFragment extends TelegyouPage {

    private LinearLayout bubble;
    private TextView bubbleTime;
    private TextView dimValue;
    private final ArrayList<TextView> chips = new ArrayList<>();

    @Override
    protected String pageTitle() {
        return "Вид удалённых";
    }

    private void paintChips() {
        int sel = TelegyouStyle.labelStyle();
        for (int i = 0; i < chips.size(); i++) {
            TextView t = chips.get(i);
            if (i == sel) {
                t.setBackground(TelegyouUi.accentGrad(20));
                t.setTextColor(TelegyouUi.onAccentColor());
            } else {
                t.setBackground(TelegyouUi.glass(20));
                t.setTextColor(TelegyouUi.adaptColor(Color.WHITE));
            }
            t.setSelected(i == sel);
        }
    }

    private void paintPreview() {
        String l = TelegyouStyle.label();
        bubbleTime.setText((l.length() > 0 ? l + "  " : "") + "12:30");
        bubble.setAlpha(TelegyouStyle.dim());
        dimValue.setText(TelegyouStyle.dimPercent() + "%");
        paintChips();
    }

    @Override
    protected void build(final Context c, LinearLayout list) {
        chips.clear();

        // ---- предпросмотр
        FrameLayout stage = new FrameLayout(c);
        stage.setBackground(TelegyouUi.glass(26));
        LinearLayout.LayoutParams sp = TelegyouUi.matchWrap();
        sp.leftMargin = TelegyouUi.dp(16);
        sp.rightMargin = TelegyouUi.dp(16);
        stage.setLayoutParams(sp);

        bubble = new LinearLayout(c);
        bubble.setOrientation(LinearLayout.VERTICAL);
        bubble.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(12), TelegyouUi.dp(18), TelegyouUi.dp(10));
        bubble.setBackground(TelegyouUi.round(0xFF2B2B31, 20));
        TextView msg = TelegyouUi.text(c, "Привет! Так будет выглядеть удалённое сообщение.", 17, Color.WHITE, false);
        msg.setLineSpacing(0, 1.1f);
        bubble.addView(msg);
        bubbleTime = TelegyouUi.text(c, "12:30", 13, 0x99FFFFFF, false);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.topMargin = TelegyouUi.dp(6);
        bubble.addView(bubbleTime, tp);
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.LEFT | Gravity.CENTER_VERTICAL);
        bp.leftMargin = TelegyouUi.dp(18);
        bp.rightMargin = TelegyouUi.dp(40);
        bp.topMargin = TelegyouUi.dp(34);
        bp.bottomMargin = TelegyouUi.dp(34);
        stage.addView(bubble, bp);
        list.addView(stage);

        // ---- пометка
        list.addView(TelegyouUi.section(c, "Пометка"));
        LinearLayout card = TelegyouUi.card(c);
        HorizontalScrollView hs = new HorizontalScrollView(c);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout strip = new LinearLayout(c);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setPadding(TelegyouUi.dp(14), TelegyouUi.dp(16), TelegyouUi.dp(14), TelegyouUi.dp(16));
        String[] names = TelegyouStyle.labelNames();
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            TextView t = TelegyouUi.text(c, names[i], 18, Color.WHITE, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(TelegyouUi.dp(16), TelegyouUi.dp(11), TelegyouUi.dp(16), TelegyouUi.dp(11));
            t.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    TelegyouUi.tick(v);
                    TelegyouStyle.setLabelStyle(idx);
                    paintPreview();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = TelegyouUi.dp(8);
            strip.addView(t, lp);
            chips.add(t);
        }
        hs.addView(strip);
        card.addView(hs);
        list.addView(card);

        // ---- прозрачность
        list.addView(TelegyouUi.section(c, "Прозрачность"));
        LinearLayout card2 = TelegyouUi.card(c);
        LinearLayout head = new LinearLayout(c);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setPadding(TelegyouUi.dp(20), TelegyouUi.dp(16), TelegyouUi.dp(20), TelegyouUi.dp(0));
        head.addView(TelegyouUi.text(c, "Удалённое сообщение", 17, Color.WHITE, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        dimValue = TelegyouUi.text(c, "100%", 17, TelegyouTheme.accent(), true);
        head.addView(dimValue);
        card2.addView(head);
        SeekBar sb = new TelegyouSlider(c);
        sb.setMax(90);
        sb.setProgress(TelegyouStyle.dimPercent() - 10);
        sb.setProgressTintList(ColorStateList.valueOf(TelegyouTheme.accent()));
        sb.setThumbTintList(ColorStateList.valueOf(TelegyouTheme.accent()));
        sb.setPadding(TelegyouUi.dp(20), TelegyouUi.dp(14), TelegyouUi.dp(20), TelegyouUi.dp(18));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (user) {
                    TelegyouStyle.setDimPercent(p + 10);
                    paintPreview();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
            }
        });
        card2.addView(sb, TelegyouUi.matchWrap());
        list.addView(card2);
        list.addView(TelegyouUi.note(c, "Выбранная пометка появляется рядом со временем у сообщений, которые собеседник удалил, а прозрачность делает их бледнее."));
        paintPreview();
    }
}

JAVAEOF
cat > "$UI/TelegyouStatsFragment.java" <<'JAVAEOF'
package org.telegram.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.GhostMode;
import org.telegram.messenger.TelegyouTheme;

/** Статистика: стрик и счётчики мода. */
public class TelegyouStatsFragment extends TelegyouPage {

    @Override
    protected String pageTitle() {
        return "Статистика";
    }

    private LinearLayout stat(Context c, String title, String value) {
        LinearLayout r = new LinearLayout(c);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(TelegyouUi.dp(20), TelegyouUi.dp(18), TelegyouUi.dp(20), TelegyouUi.dp(18));
        r.addView(TelegyouUi.text(c, title, 17, Color.WHITE, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(TelegyouUi.text(c, value, 17, TelegyouTheme.accent(), true));
        return r;
    }

    @Override
    protected void build(Context c, LinearLayout list) {
        TelegyouTheme.touch();
        LinearLayout hero = new LinearLayout(c);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        TelegyouPlaneView plane = new TelegyouPlaneView(c);
        hero.addView(plane, new LinearLayout.LayoutParams(TelegyouUi.dp(260), TelegyouUi.dp(200)));
        int s = TelegyouTheme.streak();
        hero.addView(TelegyouUi.text(c, s > 0 ? TelegyouTheme.daysWord(s) : "Нет стрика", 34, org.telegram.messenger.TelegyouExpressive.design() ? org.telegram.messenger.TelegyouExpressive.onSurface(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()) : Color.WHITE, true));
        TextView sub = TelegyouUi.text(c, s >= 2 ? "Самолётик летит, пока ты заходишь каждый день"
                : "Заходи в Telegram каждый день, и самолётик полетит", 14.5f, org.telegram.messenger.TelegyouExpressive.design() ? org.telegram.messenger.TelegyouExpressive.onSurfaceVariant(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()) : 0x99FFFFFF, false);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(TelegyouUi.dp(30), TelegyouUi.dp(8), TelegyouUi.dp(30), 0);
        hero.addView(sub);
        list.addView(hero, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        list.addView(TelegyouUi.section(c, "Дни"));
        LinearLayout card = TelegyouUi.card(c);
        card.addView(stat(c, "Текущий стрик", TelegyouTheme.daysWord(s)));
        card.addView(TelegyouUi.divider(c));
        card.addView(stat(c, "Лучший стрик", TelegyouTheme.daysWord(TelegyouTheme.bestStreak())));
        card.addView(TelegyouUi.divider(c));
        card.addView(stat(c, "Всего дней в моде", String.valueOf(TelegyouTheme.totalDays())));
        list.addView(card);

        list.addView(TelegyouUi.section(c, "Мод"));
        LinearLayout card2 = TelegyouUi.card(c);
        card2.addView(stat(c, "Заблокировано запросов", String.valueOf(GhostMode.blocked())));
        list.addView(card2);
    }
}

JAVAEOF
cat > "$UI/TelegyouLookFragment.java" <<'JAVAEOF'
package org.telegram.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import org.telegram.messenger.TelegyouTheme;
import org.telegram.messenger.TelegyouLang;

/** Внешний вид: цвета, иконка, тема и остальные настройки оформления. */
public class TelegyouLookFragment extends TelegyouPage {

    @Override
    protected String pageTitle() {
        return "Внешний вид";
    }

    private void apply() {
        final int y = scroll != null ? scroll.getScrollY() : 0;
        org.telegram.ui.ActionBar.Theme.refreshThemeColors();
        if (getParentLayout() != null) {
            getParentLayout().rebuildAllFragmentViews(false, false);
        }
        rebuild();
        if (scroll != null) {
            scroll.post(new Runnable() {
                @Override
                public void run() {
                    scroll.scrollTo(0, y);
                }
            });
        }
    }

    private View swatch(Context c, final int index, int size, boolean showName) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout sw = new FrameLayout(c);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{TelegyouTheme.ACCENTS[index], TelegyouUi.mix(TelegyouTheme.ACCENTS[index], Color.BLACK, 0.35f)});
        g.setCornerRadius(TelegyouUi.dp(20));
        sw.setBackground(g);
        boolean sel = !TelegyouTheme.accentAuto() && index == TelegyouTheme.accentIndex();
        if (sel) {
            g.setStroke(TelegyouUi.dp(3), Color.WHITE);
            TelegyouUi.Icon ck = new TelegyouUi.Icon(c, TelegyouUi.CHECK,
                    TelegyouUi.mix(TelegyouTheme.ACCENTS[index], Color.WHITE, 0.0f) == Color.WHITE ? Color.BLACK : Color.WHITE);
            sw.addView(ck, new FrameLayout.LayoutParams(TelegyouUi.dp(26), TelegyouUi.dp(26), Gravity.CENTER));
        }
        box.addView(sw, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, TelegyouUi.dp(size)));
        if (showName) {
            TextView n = TelegyouUi.text(c, TelegyouTheme.ACCENT_NAMES[index], 13, sel ? Color.WHITE : 0x99FFFFFF, sel);
            n.setGravity(Gravity.CENTER);
            n.setSingleLine(true);
            n.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams np = TelegyouUi.matchWrap();
            np.topMargin = TelegyouUi.dp(7);
            box.addView(n, np);
        }
        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TelegyouUi.tick(v);
                TelegyouTheme.setAccentIndex(index);
                apply();
            }
        });
        TelegyouUi.press(box);
        return box;
    }

    private View bgSwatch(Context c, final int index) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout sw = new FrameLayout(c);
        GradientDrawable g = new GradientDrawable();
        g.setColor(TelegyouTheme.BGS[index]);
        g.setCornerRadius(TelegyouUi.dp(18));
        boolean sel = index == TelegyouTheme.bgIndex();
        g.setStroke(TelegyouUi.dp(sel ? 3 : 1), sel ? TelegyouTheme.accent() : 0x40FFFFFF);
        sw.setBackground(g);
        if (sel) {
            sw.addView(new TelegyouUi.Icon(c, TelegyouUi.CHECK, TelegyouTheme.accent()),
                    new FrameLayout.LayoutParams(TelegyouUi.dp(22), TelegyouUi.dp(22), Gravity.CENTER));
        }
        box.addView(sw, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, TelegyouUi.dp(58)));
        TextView n = TelegyouUi.text(c, TelegyouTheme.BG_NAMES[index], 12.5f, sel ? Color.WHITE : 0x99FFFFFF, sel);
        n.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams np = TelegyouUi.matchWrap();
        np.topMargin = TelegyouUi.dp(6);
        box.addView(n, np);
        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TelegyouUi.tick(v);
                TelegyouTheme.setBgIndex(index);
                apply();
            }
        });
        TelegyouUi.press(box);
        return box;
    }

    private LinearLayout grid(Context c, int cols, int count, boolean bgMode) {
        LinearLayout holder = new LinearLayout(c);
        holder.setOrientation(LinearLayout.VERTICAL);
        holder.setPadding(TelegyouUi.dp(14), TelegyouUi.dp(14), TelegyouUi.dp(14), TelegyouUi.dp(6));
        LinearLayout row = null;
        for (int i = 0; i < count; i++) {
            if (i % cols == 0) {
                row = new LinearLayout(c);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rp = TelegyouUi.matchWrap();
                rp.bottomMargin = TelegyouUi.dp(12);
                holder.addView(row, rp);
            }
            View s = bgMode ? bgSwatch(c, i) : swatch(c, i, 62, true);
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            sp.leftMargin = TelegyouUi.dp(5);
            sp.rightMargin = TelegyouUi.dp(5);
            row.addView(s, sp);
        }
        return holder;
    }

    private TextView seg(Context c, String label, boolean on, final boolean glass) {
        TextView t = on
                ? TelegyouUi.textRaw(c, label, 17, TelegyouUi.onAccentColor(), true)
                : TelegyouUi.text(c, label, 17, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, TelegyouUi.dp(14), 0, TelegyouUi.dp(14));
        t.setBackground(on ? TelegyouUi.accentGrad(20) : TelegyouUi.round(0x00000000, 20));
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TelegyouUi.tick(v);
                TelegyouTheme.setGlass(glass);
                apply();
            }
        });
        return t;
    }

    @Override
    protected void build(Context c, LinearLayout list) {
        list.addView(TelegyouUi.section(c, TelegyouLang.t("Дополнительная настройка оформления")));
        LinearLayout designCard = TelegyouUi.card(c);
        designCard.addView(TelegyouUi.arrowRow(c,
                TelegyouLang.t("Дизайн, снег и размытие"),
                TelegyouLang.t("Стиль чатов, скорость снега и плавность эффектов"),
                new TelegyouUi.OnClick() {
                    @Override public void run() {
                        presentFragment(new TelegyouDesignFragment());
                    }
                }));
        list.addView(designCard);

        // ---- иконка приложения
        list.addView(TelegyouUi.section(c, TelegyouLang.t("Иконка приложения")));
        LinearLayout iconCard = TelegyouUi.card(c);
        iconCard.addView(TelegyouUi.arrowRow(c, "Сменить иконку",
                TelegyouIconFragment.name(TelegyouIconFragment.currentIndex(c)),
                new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouIconFragment());
            }
        }));
        list.addView(iconCard);

        // ---- предпросмотр цвета
        LinearLayout prev = new LinearLayout(c);
        prev.setOrientation(LinearLayout.VERTICAL);
        prev.setGravity(Gravity.CENTER_HORIZONTAL);
        prev.setPadding(0, TelegyouUi.dp(14), 0, TelegyouUi.dp(22));
        prev.setBackground(TelegyouUi.accentGrad(32));
        TelegyouPlaneView plane = new TelegyouPlaneView(c);
        prev.addView(plane, new LinearLayout.LayoutParams(TelegyouUi.dp(200), TelegyouUi.dp(150)));
        int on = TelegyouUi.onAccentColor();
        prev.addView(TelegyouUi.textRaw(c, "Telegyou", 30, on, true));
        TextView nm = TelegyouUi.textRaw(c, TelegyouTheme.ACCENT_NAMES[TelegyouTheme.accentIndex()], 17, TelegyouUi.withAlpha(on, 210), true);
        nm.setPadding(0, TelegyouUi.dp(6), 0, TelegyouUi.dp(12));
        prev.addView(nm);
        TextView pill = TelegyouUi.textRaw(c, "Так выглядит твой цвет", 15, on, true);
        pill.setPadding(TelegyouUi.dp(20), TelegyouUi.dp(11), TelegyouUi.dp(20), TelegyouUi.dp(11));
        pill.setBackground(TelegyouUi.round(TelegyouUi.withAlpha(on, 38), 22));
        prev.addView(pill);
        LinearLayout.LayoutParams pp = TelegyouUi.matchWrap();
        pp.leftMargin = TelegyouUi.dp(16);
        pp.rightMargin = TelegyouUi.dp(16);
        list.addView(prev, pp);

        // ---- цвет
        list.addView(TelegyouUi.section(c, "Цвет"));
        LinearLayout colors = TelegyouUi.card(c);
        colors.addView(grid(c, 3, TelegyouTheme.ACCENTS.length, false));
        list.addView(colors);

        // ---- фон
        list.addView(TelegyouUi.section(c, "Фон"));
        LinearLayout modes = TelegyouUi.card(c);
        LinearLayout segRow = new LinearLayout(c);
        segRow.setOrientation(LinearLayout.HORIZONTAL);
        segRow.setPadding(TelegyouUi.dp(8), TelegyouUi.dp(8), TelegyouUi.dp(8), TelegyouUi.dp(8));
        boolean gl = TelegyouTheme.glass();
        segRow.addView(seg(c, "Тёмный", !gl, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        segRow.addView(seg(c, "Стекло", gl, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        modes.addView(segRow);
        list.addView(modes);

        list.addView(TelegyouUi.section(c, "Цвет фона"));
        LinearLayout bgs = TelegyouUi.card(c);
        int bgCols = c.getResources().getDisplayMetrics().widthPixels < TelegyouUi.dp(380) ? 3 : 4;
        bgs.addView(grid(c, bgCols, TelegyouTheme.BGS.length, true));
        list.addView(bgs);
        list.addView(TelegyouUi.note(c, "«Стекло» делает карточки полупрозрачными, а фон живым: цветные пятна медленно плывут и переливаются."));

        // ---- расположение уведомлений (печатает / достижения)
        list.addView(TelegyouUi.section(c, TelegyouLang.t("Расположение уведомлений")));
        LinearLayout notifCard = TelegyouUi.card(c);
        LinearLayout notifRow = new LinearLayout(c);
        notifRow.setOrientation(LinearLayout.HORIZONTAL);
        notifRow.setPadding(TelegyouUi.dp(8), TelegyouUi.dp(8), TelegyouUi.dp(8), TelegyouUi.dp(8));
        boolean top = TelegyouTheme.notifTop();
        notifRow.addView(segNotif(c, TelegyouLang.t("Снизу"), !top, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        notifRow.addView(segNotif(c, TelegyouLang.t("Сверху"), top, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        notifCard.addView(notifRow);
        list.addView(notifCard);
        list.addView(TelegyouUi.note(c, TelegyouLang.t("Где показывать уведомления о печатании и достижениях.")));

        // ---- снег (только во Внешнем виде)
        list.addView(TelegyouUi.section(c, TelegyouLang.t("Снег")));
        LinearLayout snowCard = TelegyouUi.card(c);
        snowCard.addView(new TelegyouUi.SwitchRow(c,
                TelegyouLang.t("Показывать снег"),
                TelegyouLang.t("Снежинки по экрану и сугроб у поля ввода"),
                TelegyouSnow.isOn(), new TelegyouUi.OnBool() {
                    @Override public void on(boolean v) { TelegyouSnow.setOn(v); apply(); }
                }));
        snowCard.addView(TelegyouUi.divider(c));
        snowCard.addView(new TelegyouUi.SwitchRow(c,
                TelegyouLang.t("Снег на чатах"),
                TelegyouLang.t("Насыпается на чаты и осыпается при пролистывании и входе"),
                TelegyouSnow.snowAccumulate(), new TelegyouUi.OnBool() {
                    @Override public void on(boolean v) { TelegyouSnow.setSnowAccumulate(v); }
                }));
        snowCard.addView(TelegyouUi.divider(c));
        snowCard.addView(sliderRow(c, TelegyouLang.t("Скорость снега"),
                Math.round((TelegyouSnow.snowSpeed() - 0.25f) / 2.25f * 100),
                p -> { float v = 0.25f + p * 2.25f / 100f; TelegyouSnow.setSnowSpeed(v); return String.format(java.util.Locale.getDefault(), "%.1f×", v); }));
        snowCard.addView(TelegyouUi.divider(c));
        snowCard.addView(sliderRow(c, TelegyouLang.t("Размер снежинок"),
                Math.round((TelegyouSnow.snowSize() - 0.5f) / 1.7f * 100),
                p -> { float v = 0.5f + p * 1.7f / 100f; TelegyouSnow.setSnowSize(v); return String.format(java.util.Locale.getDefault(), "%.1f×", v); }));
        snowCard.addView(TelegyouUi.divider(c));
        snowCard.addView(sliderRow(c, TelegyouLang.t("Интенсивность снега"),
                Math.round((TelegyouSnow.snowIntensity() - 15f) / 105f * 100),
                p -> { int v = Math.round(15 + p * 105f / 100f); TelegyouSnow.setSnowIntensity(v); return String.valueOf(v); }));
        list.addView(snowCard);

        // ---- гирлянда (только во Внешнем виде)
        list.addView(TelegyouUi.section(c, TelegyouLang.t("Гирлянда")));
        LinearLayout garCard = TelegyouUi.card(c);
        garCard.addView(new TelegyouUi.SwitchRow(c,
                TelegyouLang.t("Показывать гирлянду"),
                TelegyouLang.t("Огоньки над нижней панелью, в шапке и в списке чатов"),
                TelegyouGarland.isOn(), new TelegyouUi.OnBool() {
                    @Override public void on(boolean v) { TelegyouGarland.setOn(v); }
                }));
        garCard.addView(TelegyouUi.divider(c));
        garCard.addView(TelegyouUi.arrowRow(c,
                TelegyouLang.t("Цвета лампочек"),
                TelegyouLang.t(TelegyouGarland.PALETTE_NAMES[TelegyouGarland.paletteIndex()]),
                new TelegyouUi.OnClick() {
                    @Override public void run() {
                        TelegyouGarland.setPaletteIndex((TelegyouGarland.paletteIndex() + 1) % TelegyouGarland.PALETTE_NAMES.length);
                        apply();
                    }
                }));
        garCard.addView(TelegyouUi.divider(c));
        garCard.addView(TelegyouUi.arrowRow(c,
                TelegyouLang.t("Повесить гирлянду"),
                TelegyouLang.t("Добавить, растянуть и закрепить свои гирлянды"),
                new TelegyouUi.OnClick() {
                    @Override public void run() {
                        TelegyouGarland.openHangEditor(TelegyouLookFragment.this);
                    }
                }));
        list.addView(garCard);

        // ---- секунды везде
        list.addView(TelegyouUi.section(c, TelegyouLang.t("Время")));
        LinearLayout secCard = TelegyouUi.card(c);
        secCard.addView(new TelegyouUi.SwitchRow(c,
                TelegyouLang.t("Секунды везде"),
                TelegyouLang.t("Показывать секунды во времени отправки и прочтения сообщений"),
                TelegyouTheme.showSeconds(), new TelegyouUi.OnBool() {
                    @Override public void on(boolean v) { TelegyouTheme.setShowSeconds(v); }
                }));
        list.addView(secCard);
    }

    private interface SliderVal { String on(int progress); }

    private LinearLayout sliderRow(Context c, final String title, int initProgress, final SliderVal cb) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(14), TelegyouUi.dp(18), TelegyouUi.dp(12));
        final TextView lbl = TelegyouUi.text(c, title + ": " + cb.on(initProgress), 14.5f, Color.WHITE, true);
        box.addView(lbl);
        SeekBar sb = new TelegyouSlider(c);
        sb.setMax(100);
        sb.setProgress(Math.max(0, Math.min(100, initProgress)));
        sb.setProgressTintList(ColorStateList.valueOf(TelegyouTheme.accent()));
        sb.setThumbTintList(ColorStateList.valueOf(TelegyouTheme.accent()));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (user) {
                    lbl.setText(title + ": " + cb.on(p));
                }
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        box.addView(sb, TelegyouUi.matchWrap());
        return box;
    }

    private TextView segNotif(Context c, String label, boolean on, final boolean top) {
        TextView t = on
                ? TelegyouUi.textRaw(c, label, 17, TelegyouUi.onAccentColor(), true)
                : TelegyouUi.text(c, label, 17, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, TelegyouUi.dp(14), 0, TelegyouUi.dp(14));
        t.setBackground(on ? TelegyouUi.accentGrad(20) : TelegyouUi.round(0x00000000, 20));
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TelegyouUi.tick(v);
                TelegyouTheme.setNotifTop(top);
                apply();
            }
        });
        return t;
    }
}

JAVAEOF
cat > "$UI/TelegyouAdminFragment.java" <<'JAVAEOF'
package org.telegram.ui;

import android.content.Context;
import android.graphics.Color;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.GhostMode;
import org.telegram.messenger.TelegyouTheme;
import org.telegram.messenger.UserConfig;

import java.security.MessageDigest;

/** Скрытая страница: 5 нажатий на версию, потом ключ. */
public class TelegyouAdminFragment extends TelegyouPage {

    // хранится только хеш ключа
    private static final String KEY_HASH = "705239730c1a1c1cc55ce916b4fdee6de5af24be5aee717af330d51b26f2a39e";

    private static boolean unlocked = false;
    private EditText input;
    private TextView error;

    @Override
    protected String pageTitle() {
        return unlocked ? "Панель мода" : "Ключ мода";
    }

    private static String sha256(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(s.getBytes("UTF-8"));
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < d.length; i++) {
                b.append(String.format("%02x", d[i] & 0xff));
            }
            return b.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    private void tryKey() {
        String k = input.getText().toString().trim();
        if (sha256(k).equals(KEY_HASH)) {
            unlocked = true;
            TelegyouUi.tick(input);
            rebuild();
        } else {
            error.setText("Неверный ключ");
            TelegyouUi.tick(input);
        }
    }

    @Override
    protected void build(Context c, LinearLayout list) {
        if (!unlocked) {
            LinearLayout card = TelegyouUi.card(c);
            card.setPadding(TelegyouUi.dp(20), TelegyouUi.dp(20), TelegyouUi.dp(20), TelegyouUi.dp(20));
            TextView hint = TelegyouUi.text(c, "Введи ключ, чтобы открыть панель мода", 16, 0xB3FFFFFF, false);
            card.addView(hint);
            input = new EditText(c);
            input.setSingleLine(true);
            input.setTextColor(org.telegram.messenger.TelegyouExpressive.design()
                    ? org.telegram.messenger.TelegyouExpressive.onSurface(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()) : Color.WHITE);
            input.setHintTextColor(org.telegram.messenger.TelegyouExpressive.design()
                    ? org.telegram.messenger.TelegyouExpressive.onSurfaceVariant(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()) : 0x66FFFFFF);
            input.setHint("Ключ");
            input.setTextSize(18);
            input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            input.setImeOptions(EditorInfo.IME_ACTION_DONE);
            input.setPadding(TelegyouUi.dp(16), TelegyouUi.dp(14), TelegyouUi.dp(16), TelegyouUi.dp(14));
            input.setBackground(TelegyouUi.round(org.telegram.messenger.TelegyouExpressive.design()
                    ? org.telegram.messenger.TelegyouExpressive.surfaceContainerHigh(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()) : 0x22FFFFFF, 16));
            LinearLayout.LayoutParams ip = TelegyouUi.matchWrap();
            ip.topMargin = TelegyouUi.dp(16);
            card.addView(input, ip);
            input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
                @Override
                public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent e) {
                    tryKey();
                    return true;
                }
            });
            error = TelegyouUi.text(c, "", 14, 0xFFFF6B6B, true);
            LinearLayout.LayoutParams ep = TelegyouUi.matchWrap();
            ep.topMargin = TelegyouUi.dp(10);
            card.addView(error, ep);
            TextView ok = TelegyouUi.text(c, "Открыть", 17, TelegyouTheme.onAccent(), true);
            ok.setGravity(Gravity.CENTER);
            ok.setPadding(0, TelegyouUi.dp(14), 0, TelegyouUi.dp(14));
            ok.setBackground(TelegyouUi.accentGrad(20));
            ok.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    tryKey();
                }
            });
            TelegyouUi.press(ok);
            LinearLayout.LayoutParams op = TelegyouUi.matchWrap();
            op.topMargin = TelegyouUi.dp(14);
            card.addView(ok, op);
            list.addView(card);
            return;
        }

        long myId = 0;
        try {
            myId = UserConfig.getInstance(currentAccount).getClientUserId();
        } catch (Throwable ignored) {
        }
        list.addView(TelegyouUi.section(c, "Это устройство"));
        LinearLayout card = TelegyouUi.card(c);
        card.addView(row(c, "Telegram ID", String.valueOf(myId)));
        card.addView(TelegyouUi.divider(c));
        card.addView(row(c, "Версия мода", TelegyouTheme.VERSION));
        card.addView(TelegyouUi.divider(c));
        card.addView(row(c, "Дней в моде", String.valueOf(TelegyouTheme.totalDays())));
        card.addView(TelegyouUi.divider(c));
        card.addView(row(c, "Стрик / лучший", TelegyouTheme.streak() + " / " + TelegyouTheme.bestStreak()));
        card.addView(TelegyouUi.divider(c));
        card.addView(row(c, "Заблокировано запросов", String.valueOf(GhostMode.blocked())));
        list.addView(card);

        list.addView(TelegyouUi.section(c, "Кто заходил в мод"));
        LinearLayout card2 = TelegyouUi.card(c);
        card2.setPadding(TelegyouUi.dp(20), TelegyouUi.dp(18), TelegyouUi.dp(20), TelegyouUi.dp(18));
        card2.addView(TelegyouUi.text(c, "Список заходов собирает сервер. Он пока не подключён, поэтому здесь видны только данные этого устройства.", 15, 0xB3FFFFFF, false));
        list.addView(card2);
    }

    private LinearLayout row(Context c, String k, String v) {
        LinearLayout r = new LinearLayout(c);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(TelegyouUi.dp(20), TelegyouUi.dp(16), TelegyouUi.dp(20), TelegyouUi.dp(16));
        r.addView(TelegyouUi.text(c, k, 16, Color.WHITE, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(TelegyouUi.text(c, v, 16, TelegyouTheme.accent(), true));
        return r;
    }
}

JAVAEOF
python3 - <<'PY'
import glob, os, sys
sys.path.insert(0, "mod")
from _ascii import to_ascii
for d in ("TMessagesProj/src/main/java/org/telegram/ui", "TMessagesProj/src/main/java/org/telegram/messenger"):
    for p in glob.glob(d + "/Telegyou*.java"):
        with open(p, encoding="utf-8") as source:
            content = source.read()
        with open(p, "w", encoding="ascii") as target:
            target.write(to_ascii(content))
print("Telegyou UI: новый дизайн установлен")
PY

python3 - <<'PY'
p = "TMessagesProj/src/main/java/org/telegram/ui/LaunchActivity.java"
s = open(p, encoding="utf-8").read()
k = "protected void onResume() {\n"
i = s.find(k)
if i < 0 or "TelegyouTheme.touch()" in s:
    print("WARNING: LaunchActivity.onResume не пропатчен")
else:
    j = i + len(k)
    s = s[:j] + "        try { org.telegram.messenger.TelegyouTheme.touch(); } catch (Throwable ignored) {}\n" + s[j:]
    open(p, "w", encoding="utf-8").write(s)
    print("LaunchActivity: учёт дней и стрика подключён")
PY

