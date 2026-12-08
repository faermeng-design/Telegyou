package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;

import org.telegram.messenger.AndroidUtilities;

import java.util.Random;
import java.util.WeakHashMap;

/**
 * Telegyou: новогодняя гирлянда.
 *  - вокруг названия «Telegyou» в списке чатов (провод обвивает слово, по бокам свисают петли);
 *  - над нижней панелью, вверху страниц настроек мода и под шапкой чата (провисающие «волны»).
 * Лампочки красные, зелёные и синие, светятся и переливаются, петли покачиваются.
 * При каждом запуске приложения выбирается новый режим свечения.
 *
 * Как убрать: удалить файлы mod/zz-zzzzzzzzzzzzzz-n-newyear.sh и mod/java/TelegyouGarland.java.
 */
public class TelegyouGarland extends View {

    /** 0 бегущие огни, 1 мерцание, 2 дыхание, 3 по очереди, 4 волна цвета, 5 вспышки. */
    public static final int MODE = new Random().nextInt(6);
    private static final WeakHashMap<View, Strip> STRIPS = new WeakHashMap<>();
    private static final int[] COLORS = {0xFFFF3B3B, 0xFF33E06A, 0xFF3D7BFF};
    private static final float[] RND = new float[97];
    private static final long FRAME = 33;

    static {
        Random r = new Random();
        for (int i = 0; i < RND.length; i++) {
            RND[i] = r.nextFloat();
        }
    }

    public static final int EDGE_TOP = 0;
    public static final int EDGE_BOTTOM = 1;

    private static volatile Boolean enabled;

    private static SharedPreferences prefs() {
        return org.telegram.messenger.ApplicationLoader.applicationContext.getSharedPreferences("telegyou_newyear", Context.MODE_PRIVATE);
    }

    public static boolean isOn() {
        Boolean e = enabled;
        if (e == null) {
            try {
                e = prefs().getBoolean("garland", true);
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
            prefs().edit().putBoolean("garland", on).apply();
        } catch (Throwable ignored) {
        }
    }

    // ---------- общий рисовальщик ----------

    private static final class Painter {
        final Paint wire = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint bulb = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        final float[] pos = new float[2];

        Painter() {
            wire.setStyle(Paint.Style.STROKE);
            wire.setStrokeCap(Paint.Cap.ROUND);
            wire.setStrokeWidth(dp(1.4f));
            wire.setColor(0xFF2E4A2E);
        }

        void wire(Canvas c, Path p, int alpha) {
            wire.setAlpha((int) (alpha * 0.9f));
            c.drawPath(p, wire);
        }

        int bulbs(Canvas c, Path path, int idx, float t, int alpha, float step, float scale) {
            PathMeasure pm = new PathMeasure(path, false);
            do {
                float len = pm.getLength();
                for (float d = step * 0.5f; d < len; d += step) {
                    pm.getPosTan(d, pos, null);
                    one(c, pos[0], pos[1], idx, t, alpha, scale);
                    idx++;
                }
            } while (pm.nextContour());
            return idx;
        }

        void one(Canvas c, float x, float y, int idx, float t, int alpha, float scale) {
            int col = color(idx, t);
            float lv = level(idx, t);
            float r = dp(2.6f) * scale;
            float gr = dp(9) * scale * (0.6f + lv * 0.6f);
            float cy = y + r;
            glow.setShader(new RadialGradient(x, cy, gr, (col & 0x00FFFFFF) | ((int) (150 * lv) << 24), col & 0x00FFFFFF, Shader.TileMode.CLAMP));
            glow.setAlpha(alpha);
            c.drawCircle(x, cy, gr, glow);
            bulb.setColor(col);
            bulb.setAlpha((int) (alpha * (0.45f + 0.55f * lv)));
            c.drawOval(x - r * 0.8f, y, x + r * 0.8f, y + r * 2.2f, bulb);
            bulb.setColor(0xFFFFFFFF);
            bulb.setAlpha((int) (alpha * 0.8f * lv));
            c.drawCircle(x - r * 0.25f, y + r * 0.7f, r * 0.35f, bulb);
        }
    }

    private static float dp(float v) {
        return AndroidUtilities.dp(v);
    }

    private static float now() {
        return SystemClock.uptimeMillis() / 1000f;
    }

    /** Яркость лампочки i (0..1) в момент t по текущему режиму. */
    static float level(int i, float t) {
        float rr = RND[i % RND.length];
        switch (MODE) {
            case 0: {
                int n = 24;
                float head = (t * 6f) % n;
                float d = Math.abs((i % n) - head);
                d = Math.min(d, n - d);
                return Math.max(0.25f, 1f - d / 3f);
            }
            case 1:
                return 0.35f + 0.65f * (float) Math.abs(Math.sin(t * (1.5f + rr * 3f) + RND[(i + 7) % RND.length] * 6f));
            case 2:
                return 0.35f + 0.65f * (0.5f + 0.5f * (float) Math.sin(t * 2f));
            case 3:
                return ((int) (t * 2f) % 3) == i % 3 ? 1f : 0.3f;
            case 5: {
                float ph = (t * 1.3f + rr) % 1f;
                return ph < 0.15f ? 1f : 0.3f + 0.2f * (float) Math.sin(t * 3 + i);
            }
            default:
                return 0.85f;
        }
    }

    static int color(int i, float t) {
        if (MODE == 4) {
            int k = (int) Math.floor(t * 1.5f + i * 0.34f);
            return COLORS[((k % 3) + 3) % 3];
        }
        return COLORS[i % 3];
    }

    // ---------- 1. вокруг названия ----------

    /** Гирлянда вокруг вида target (например, логотипа «Telegyou»), добавляется в parent. textWidthDp = 0 — ширина слова «Telegyou». */
    public static void title(ViewGroup parent, View target, float textWidthDp) {
        try {
            if (parent == null || target == null) {
                return;
            }
            for (int i = 0; i < parent.getChildCount(); i++) {
                if (parent.getChildAt(i) instanceof TelegyouGarland) {
                    return;
                }
            }
            parent.addView(new TelegyouGarland(parent.getContext(), target, textWidthDp), new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } catch (Throwable ignored) {
        }
    }

    private final View target;
    private final float textW;
    private final Painter painter = new Painter();
    private final Path back = new Path();
    private final Path front = new Path();
    private final Path loop1 = new Path();
    private final Path loop2 = new Path();

    public TelegyouGarland(Context c, View target, float textWidthDp) {
        super(c);
        this.target = target;
        if (textWidthDp > 0) {
            this.textW = dp(textWidthDp);
        } else {
            Paint m = new Paint(Paint.ANTI_ALIAS_FLAG);
            m.setTypeface(AndroidUtilities.bold());
            m.setTextSize(dp(20));
            this.textW = m.measureText("Telegyou");
        }
        setClickable(false);
        setFocusable(false);
        setWillNotDraw(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.getSize(heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas c) {
        if (!isOn()) {
            postInvalidateDelayed(1000);
            return;
        }
        View tv = target;
        if (tv == null || tv.getVisibility() != VISIBLE || tv.getAlpha() < 0.05f || tv.getWidth() == 0) {
            postInvalidateDelayed(300);
            return;
        }
        float ox = 0, oy = 0;
        View v = tv;
        View me = (View) getParent();
        while (v != null && v != me) {
            ox += v.getLeft() + v.getTranslationX();
            oy += v.getTop() + v.getTranslationY();
            v = v.getParent() instanceof View ? (View) v.getParent() : null;
        }
        float w = Math.min(textW, tv.getWidth() * tv.getScaleX()) + dp(8);
        float left = ox - dp(4);
        float top = oy - dp(5);
        float t = now();
        int alpha = (int) (255 * tv.getAlpha());

        // низкая «волна» строго над словом
        front.reset();
        int waves = 3;
        float seg = w / waves;
        front.moveTo(left, top);
        for (int k = 0; k < waves; k++) {
            float x0 = left + seg * k;
            float sway = (float) Math.sin(t * 1.5f + k * 1.4f) * dp(1);
            front.quadTo(x0 + seg / 2f + sway, top + dp(4), x0 + seg, top);
        }
        painter.wire(c, front, alpha);
        painter.bulbs(c, front, 0, t, alpha, dp(12), 0.6f);
        postInvalidateDelayed(FRAME);
    }

    // ---------- 2. провисающая гирлянда вдоль края ----------

    /**
     * Гирлянда «волнами» вдоль края вида host (рисуется поверх содержимого, нажатиям не мешает).
     * edge: EDGE_TOP — висит от верхнего края вниз, EDGE_BOTTOM — у нижнего края.
     * offsetPx — отступ от края (например, высота статус-бара), sagDp — глубина провиса.
     */
    public static void strip(final View host, int edge, int offsetPx, float sagDp, float scale) {
        try {
            if (host == null) {
                return;
            }
            final Strip d;
            synchronized (STRIPS) {
                Strip existing = STRIPS.get(host);
                if (existing != null) {
                    existing.setBounds(0, 0, host.getWidth(), host.getHeight());
                    return;
                }
                d = new Strip(edge, offsetPx, sagDp, scale);
                STRIPS.put(host, d);
            }
            host.getOverlay().add(d);
            d.setBounds(0, 0, host.getWidth(), host.getHeight());
            host.addOnLayoutChangeListener(new OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                    d.setBounds(0, 0, r - l, b - t);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static final class Strip extends Drawable {
        private final int edge;
        private final int offset;
        private final float sag;
        private final float scale;
        private final Painter painter = new Painter();
        private final Path path = new Path();
        private int alpha = 255;
        private final Runnable tick = new Runnable() {
            @Override
            public void run() {
                invalidateSelf();
            }
        };

        Strip(int edge, int offset, float sagDp, float scale) {
            this.edge = edge;
            this.offset = offset;
            this.sag = dp(sagDp);
            this.scale = scale;
        }

        @Override
        public void draw(Canvas c) {
            if (!isOn()) {
                scheduleSelf(tick, SystemClock.uptimeMillis() + 1000);
                return;
            }
            float W = getBounds().width(), H = getBounds().height();
            if (W <= 0 || H <= 0) {
                return;
            }
            float t = now();
            int n = Math.max(3, Math.round(W / dp(120)));
            float seg = W / n;
            float y0 = edge == EDGE_TOP ? offset + dp(2) : H - offset - sag - dp(6) * scale;
            path.reset();
            for (int i = 0; i < n; i++) {
                float x0 = seg * i;
                float sway = (float) Math.sin(t * 1.4f + i * 1.3f) * dp(5);
                float deep = sag * (0.85f + 0.15f * (float) Math.sin(t * 1.1f + i));
                path.moveTo(x0, y0);
                path.quadTo(x0 + seg / 2f + sway, y0 + deep * 2f, x0 + seg, y0); // нижняя точка = y0 + deep
            }
            painter.wire.setStrokeWidth(dp(1.2f) * scale);
            painter.wire(c, path, alpha);
            int idx = 0;
            idx = painter.bulbs(c, path, idx, t, alpha, dp(17) * scale, scale);
            // «узелки» в точках крепления
            for (int i = 1; i < n; i++) {
                painter.one(c, seg * i, y0 - dp(2), idx++, t, alpha, scale * 0.8f);
            }
            scheduleSelf(tick, SystemClock.uptimeMillis() + FRAME);
        }

        @Override
        public void setAlpha(int a) {
            alpha = a;
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
