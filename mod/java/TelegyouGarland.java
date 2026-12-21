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
 * Как убрать: удалить файлы mod/059-holiday-garland.sh и mod/java/TelegyouGarland.java.
 */
public class TelegyouGarland extends View {

    /** 0 бегущие огни, 1 мерцание, 2 дыхание, 3 по очереди, 4 волна цвета, 5 вспышки. */
    public static final int MODE = new Random().nextInt(6);
    private static final WeakHashMap<View, Strip> STRIPS = new WeakHashMap<>();
    public static final String[] PALETTE_NAMES = {
            "Классика", "Тёплый золотой", "Холодный неон", "Пастель", "Белый"
    };
    private static final int[][] PALETTES = {
            {0xFFFF3B3B, 0xFF33E06A, 0xFF3D7BFF},
            {0xFFFFD54F, 0xFFFFB300, 0xFFFFF176},
            {0xFF38BDF8, 0xFFA855F7, 0xFF2DD4BF},
            {0xFFFF8FAB, 0xFFA0E7E5, 0xFFFBE7C6},
            {0xFFFFFFFF, 0xFFE2E8F0, 0xFFCBD5E1}
    };
    private static final int[] WIRE_COLORS = {
            0xFF2E4A2E, 0xFF1F1F24, 0xFFFFFFFF, 0xFFB45309, 0xFF3B82F6, 0xFFEC4899
    };
    private static final float[] RND = new float[97];
    private static final long FRAME = 66;

    static {
        Random r = new Random();
        for (int i = 0; i < RND.length; i++) {
            RND[i] = r.nextFloat();
        }
    }

    public static final int EDGE_TOP = 0;
    public static final int EDGE_BOTTOM = 1;

    private static volatile Boolean enabled;
    private static volatile Integer palIdx;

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
        refreshOverlay();
        synchronized (STRIPS) {
            for (Strip strip : STRIPS.values()) strip.invalidateSelf();
        }
        try {
            prefs().edit().putBoolean("garland", on).apply();
        } catch (Throwable ignored) {
        }
    }

    public static int paletteIndex() {
        Integer p = palIdx;
        if (p == null) {
            try {
                p = Math.max(0, Math.min(PALETTES.length - 1, prefs().getInt("garland_pal", 0)));
            } catch (Throwable t) {
                p = 0;
            }
            palIdx = p;
        }
        return p;
    }

    public static void setPaletteIndex(int idx) {
        int clamped = Math.max(0, Math.min(PALETTES.length - 1, idx));
        palIdx = clamped;
        refreshOverlay();
        try {
            prefs().edit().putInt("garland_pal", clamped).apply();
        } catch (Throwable ignored) {
        }
    }

    // ---------- общий рисовальщик ----------

    private static final class Painter {
        final Paint wire = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint bulb = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        final float[] pos = new float[2];
        final PathMeasure pm = new PathMeasure();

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
            return bulbs(c, path, idx, t, alpha, step, scale, -1);
        }

        int bulbs(Canvas c, Path path, int idx, float t, int alpha, float step, float scale, int overridePal) {
            pm.setPath(path, false);
            do {
                float len = pm.getLength();
                for (float d = step * 0.5f; d < len; d += step) {
                    pm.getPosTan(d, pos, null);
                    one(c, pos[0], pos[1], idx, t, alpha, scale, overridePal);
                    idx++;
                }
            } while (pm.nextContour());
            return idx;
        }

        void one(Canvas c, float x, float y, int idx, float t, int alpha, float scale, int overridePal) {
            int col = overridePal >= 0 ? colorForPalette(overridePal, idx, t) : color(idx, t);
            float lv = level(idx, t);
            float r = dp(2.6f) * scale;
            float gr = dp(7.5f) * scale * (0.65f + lv * 0.45f);
            float cy = y + r;
            glow.setColor(col);
            glow.setAlpha((int) (alpha * 0.24f * lv));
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
        return colorForPalette(paletteIndex(), i, t);
    }

    static int colorForPalette(int palIdx, int i, float t) {
        int[] pal = PALETTES[Math.max(0, Math.min(PALETTES.length - 1, palIdx))];
        if (MODE == 4) {
            int k = (int) Math.floor(t * 1.5f + i * 0.34f);
            return pal[((k % 3) + 3) % 3];
        }
        return pal[i % 3];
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
        if (!isOn() || !isShown() || getWindowVisibility() != VISIBLE) return;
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
        if (android.os.Build.VERSION.SDK_INT < 26 || android.animation.ValueAnimator.areAnimatorsEnabled()) postInvalidateDelayed(TelegyouSnow.busy() ? 180L : FRAME);
    }

    // ---------- 2. провисающая гирлянда вдоль края ----------

    /**
     * Гирлянда «волнами» вдоль края вида host (рисуется поверх содержимого, нажатиям не мешает).
     * edge: EDGE_TOP — висит от верхнего края вниз, EDGE_BOTTOM — у нижнего края.
     * offsetPx — отступ от края (например, высота статус-бара), sagDp — глубина провиса.
     */
    public static void abovePanel(View host, View panel) {
        tabsRef = new java.lang.ref.WeakReference<>(panel);
        attachStrip(host, EDGE_BOTTOM, 0, 5, .85f, panel);
    }

    public static void strip(final View host, int edge, int offsetPx, float sagDp, float scale) {
        attachStrip(host, edge, offsetPx, sagDp, scale, null);
    }

    private static void attachStrip(final View host, int edge, int offsetPx, float sagDp, float scale, View panel) {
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
                d = new Strip(host, panel, edge, offsetPx, sagDp, scale);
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
                scheduled = false;
                invalidateSelf();
            }
        };

        private final java.lang.ref.WeakReference<View> hostRef, panelRef;
        private final int[] hostXY = new int[2], panelXY = new int[2];
        private boolean scheduled;
        Strip(View host, View panel, int edge, int offset, float sagDp, float scale) {
            hostRef = new java.lang.ref.WeakReference<>(host);
            panelRef = panel == null ? null : new java.lang.ref.WeakReference<>(panel);
            this.edge = edge;
            this.offset = offset;
            this.sag = dp(sagDp);
            this.scale = scale;
        }

        @Override
        public void draw(Canvas c) {
            View host = hostRef.get();
            if (host == null || !host.isShown() || !host.isAttachedToWindow()
                    || host.getWindowVisibility() != View.VISIBLE) return;
            boolean motion = android.os.Build.VERSION.SDK_INT < 26 || android.animation.ValueAnimator.areAnimatorsEnabled();
            if (!isOn()) return;
            float W = getBounds().width(), H = getBounds().height();
            if (W <= 0 || H <= 0) {
                return;
            }
            float t = now();
            int n = Math.max(3, Math.round(W / dp(120)));
            float seg = W / n;
            float y0 = edge == EDGE_TOP ? offset + dp(2) : H - offset - sag - dp(6) * scale;
            int saved = c.save();
            if (panelRef != null) {
                View panel = panelRef.get();
                if (panel == null || !panel.isShown() || panel.getAlpha() <= .05f || panel.getHeight() == 0) {
                    c.restoreToCount(saved);
                    return;
                }
                host.getLocationInWindow(hostXY);
                panel.getLocationInWindow(panelXY);
                float panelTop = Math.min(H, panelXY[1] - hostXY[1]);
                float limit = panelTop - dp(5);
                if (limit <= dp(16)) {
                    c.restoreToCount(saved);
                    return;
                }
                c.clipRect(0, 0, W, limit);
                y0 = limit - sag - dp(10) * scale;
            }
            if (!motion) t = 0;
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
                painter.one(c, seg * i, y0 - dp(2), idx++, t, alpha, scale * 0.8f, -1);
            }
            c.restoreToCount(saved);
            if (motion && !scheduled && host.isAttachedToWindow()) {
                scheduled = true;
                scheduleSelf(tick, SystemClock.uptimeMillis() + (TelegyouSnow.busy() ? 180L : FRAME));
            }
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

    // ---------- 3. пользовательские гирлянды («Повесить гирлянду») ----------

    private static final class CustomItem {
        float x1, y1, x2, y2;
        int wireIdx;
        int palIdx;
        boolean anchored;
        long dialogId;
    }

    private static final java.util.ArrayList<CustomItem> CUSTOM = new java.util.ArrayList<>();
    private static boolean customLoaded;
    private static java.lang.ref.WeakReference<CustomOverlay> overlayRef = new java.lang.ref.WeakReference<>(null);
    private static java.lang.ref.WeakReference<View> tabsRef = new java.lang.ref.WeakReference<>(null);

    private static boolean motionEnabled() {
        return android.os.Build.VERSION.SDK_INT < 26 || android.animation.ValueAnimator.areAnimatorsEnabled();
    }

    private static void refreshOverlay() {
        CustomOverlay overlay = overlayRef.get();
        if (overlay != null) overlay.postInvalidate();
    }

    private static SharedPreferences customPrefs() {
        return org.telegram.messenger.ApplicationLoader.applicationContext.getSharedPreferences("telegyou_garlands", Context.MODE_PRIVATE);
    }

    private static synchronized void loadCustom() {
        if (customLoaded) {
            return;
        }
        customLoaded = true;
        CUSTOM.clear();
        try {
            org.json.JSONArray arr = new org.json.JSONArray(customPrefs().getString("items", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o = arr.getJSONObject(i);
                CustomItem it = new CustomItem();
                it.x1 = (float) o.optDouble("x1", 0.2);
                it.y1 = (float) o.optDouble("y1", 0.25);
                it.x2 = (float) o.optDouble("x2", 0.8);
                it.y2 = (float) o.optDouble("y2", 0.25);
                it.wireIdx = o.optInt("w", 0);
                it.palIdx = o.optInt("p", -1);
                it.anchored = o.optBoolean("a", false);
                it.dialogId = o.optLong("d", 0);
                CUSTOM.add(it);
            }
        } catch (Throwable ignored) {
        }
    }

    private static synchronized void saveCustom() {
        try {
            org.json.JSONArray arr = new org.json.JSONArray();
            for (CustomItem it : CUSTOM) {
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("x1", it.x1);
                o.put("y1", it.y1);
                o.put("x2", it.x2);
                o.put("y2", it.y2);
                o.put("w", it.wireIdx);
                o.put("p", it.palIdx);
                o.put("a", it.anchored);
                o.put("d", it.dialogId);
                arr.put(o);
            }
            customPrefs().edit().putString("items", arr.toString()).apply();
        } catch (Throwable ignored) {
        }
        refreshOverlay();
    }

    public static View customOverlay(Context c) {
        loadCustom();
        CustomOverlay overlay = new CustomOverlay(c);
        overlayRef = new java.lang.ref.WeakReference<>(overlay);
        return overlay;
    }

    private static final class CustomOverlay extends View {
        private final Painter painter = new Painter();
        private final Path path = new Path();

        private final int[] overlayPos = new int[2], tabsPos = new int[2];

        CustomOverlay(Context c) {
            super(c);
            setClickable(false);
            setFocusable(false);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override
        protected void onDraw(Canvas c) {
            loadCustom();
            if (!isOn() || CUSTOM.isEmpty()) {
                return;
            }
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            long curDialog = 0;
            try {
                org.telegram.ui.ActionBar.BaseFragment f = LaunchActivity.getSafeLastFragment();
                if (f instanceof ChatActivity) {
                    curDialog = ((ChatActivity) f).getDialogId();
                }
            } catch (Throwable ignored) {
            }
            if (!isShown() || getWindowVisibility() != VISIBLE) return;
            int saved = c.save();
            View panel = tabsRef.get();
            if (panel != null && panel.isShown() && panel.getHeight() > 0 && panel.getAlpha() > .05f
                    && panel.getRootView() == getRootView()) {
                getLocationInWindow(overlayPos);
                panel.getLocationInWindow(tabsPos);
                c.clipRect(0, 0, w, Math.max(0, tabsPos[1] - overlayPos[1] - dp(3)));
            }
            boolean motion = motionEnabled();
            float t = motion ? now() : 0f;
            boolean drew = false;
            for (int i = 0; i < CUSTOM.size(); i++) {
                CustomItem it = CUSTOM.get(i);
                if (it.anchored && it.dialogId != 0 && it.dialogId != curDialog) {
                    continue;
                }
                drew = true;
                float px1 = it.x1 * w, py1 = it.y1 * h;
                float px2 = it.x2 * w, py2 = it.y2 * h;
                float cx = (px1 + px2) * 0.5f;
                float cy = (py1 + py2) * 0.5f + dp(24);
                path.reset();
                path.moveTo(px1, py1);
                path.quadTo(cx, cy, px2, py2);
                painter.wire.setColor(WIRE_COLORS[Math.max(0, Math.min(WIRE_COLORS.length - 1, it.wireIdx))]);
                painter.wire(c, path, 255);
                painter.bulbs(c, path, i * 17, t, 255, dp(18), 0.9f, it.palIdx);
            }
            c.restoreToCount(saved);
            if (drew && motion) {
                postInvalidateDelayed(TelegyouSnow.busy() ? 180L : FRAME);
            }
        }
    }

    private static final Object HANG_EDITOR_TAG = new Object();

    public static void openHangEditor(final org.telegram.ui.ActionBar.BaseFragment fragment) {
        android.app.Activity a = LaunchActivity.instance;
        if (a == null || a.getWindow() == null) {
            return;
        }
        final ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        if (decor == null || decor.findViewWithTag(HANG_EDITOR_TAG) != null) {
            return;
        }
        loadCustom();
        final android.widget.FrameLayout editor = new android.widget.FrameLayout(a);
        editor.setTag(HANG_EDITOR_TAG);
        editor.setClickable(true);
        editor.setBackgroundColor(0x55000000);
        final int[] sel = {CUSTOM.isEmpty() ? -1 : CUSTOM.size() - 1};
        final Painter ep = new Painter();
        final Path epath = new Path();
        final Paint handleP = new Paint(Paint.ANTI_ALIAS_FLAG);

        final View canvasView = new View(a) {
            int dragIdx = -1;
            int dragEnd = 0;

            @Override
            protected void onDraw(Canvas c) {
                int w = getWidth(), h = getHeight();
                if (w <= 0 || h <= 0) {
                    return;
                }
                float t = now();
                for (int i = 0; i < CUSTOM.size(); i++) {
                    CustomItem it = CUSTOM.get(i);
                    float px1 = it.x1 * w, py1 = it.y1 * h;
                    float px2 = it.x2 * w, py2 = it.y2 * h;
                    epath.reset();
                    epath.moveTo(px1, py1);
                    epath.quadTo((px1 + px2) * 0.5f, (py1 + py2) * 0.5f + dp(24), px2, py2);
                    ep.wire.setColor(WIRE_COLORS[Math.max(0, Math.min(WIRE_COLORS.length - 1, it.wireIdx))]);
                    ep.wire(c, epath, 255);
                    ep.bulbs(c, epath, i * 17, t, 255, dp(18), 0.9f, it.palIdx);
                    if (i == sel[0]) {
                        handleP.setColor(0xFFFFFFFF);
                        c.drawCircle(px1, py1, dp(10), handleP);
                        c.drawCircle(px2, py2, dp(10), handleP);
                        handleP.setColor(it.anchored ? 0xFF38BDF8 : 0xFF9B5CFF);
                        c.drawCircle(px1, py1, dp(6), handleP);
                        c.drawCircle(px2, py2, dp(6), handleP);
                    }
                }
                if (motionEnabled() && !CUSTOM.isEmpty()) postInvalidateDelayed(TelegyouSnow.busy() ? 180L : FRAME);
            }

            @Override
            public boolean onTouchEvent(android.view.MotionEvent ev) {
                int w = Math.max(1, getWidth()), h = Math.max(1, getHeight());
                float x = ev.getX(), y = ev.getY();
                switch (ev.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        dragIdx = -1;
                        dragEnd = 0;
                        float best = dp(34);
                        for (int i = CUSTOM.size() - 1; i >= 0; i--) {
                            CustomItem it = CUSTOM.get(i);
                            float d1 = (float) Math.hypot(x - it.x1 * w, y - it.y1 * h);
                            float d2 = (float) Math.hypot(x - it.x2 * w, y - it.y2 * h);
                            if (d1 < best) {
                                best = d1; dragIdx = i; dragEnd = 1; sel[0] = i;
                            }
                            if (d2 < best) {
                                best = d2; dragIdx = i; dragEnd = 2; sel[0] = i;
                            }
                        }
                        invalidate();
                        return true; // Consume taps between handles so settings underneath stay inactive.
                    case android.view.MotionEvent.ACTION_MOVE:
                        if (dragIdx >= 0 && dragIdx < CUSTOM.size()) {
                            CustomItem it = CUSTOM.get(dragIdx);
                            float nx = Math.max(0.03f, Math.min(0.97f, x / w));
                            float ny = Math.max(0.06f, Math.min(0.90f, y / h));
                            if (dragEnd == 1) {
                                it.x1 = nx; it.y1 = ny;
                            } else {
                                it.x2 = nx; it.y2 = ny;
                            }
                            invalidate();
                        }
                        return true;
                    case android.view.MotionEvent.ACTION_UP:
                    case android.view.MotionEvent.ACTION_CANCEL:
                        dragIdx = -1;
                        return true;
                }
                return super.onTouchEvent(ev);
            }
        };
        editor.addView(canvasView, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        android.widget.LinearLayout bar = new android.widget.LinearLayout(a);
        bar.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        bar.setGravity(android.view.Gravity.CENTER);
        bar.setPadding((int) dp(12), (int) dp(10), (int) dp(12), (int) dp(10));
        android.graphics.drawable.GradientDrawable barBg = new android.graphics.drawable.GradientDrawable();
        barBg.setColor(0xEE1A1724);
        barBg.setCornerRadius(dp(28));
        bar.setBackground(barBg);

        String[] icons = {"+", "\u2693", "\uD83C\uDFA8", "\uD83D\uDDD1", "\u2713"};
        for (int b = 0; b < icons.length; b++) {
            final int act = b;
            android.widget.TextView btn = new android.widget.TextView(a);
            btn.setText(icons[b]);
            btn.setTextSize(19);
            btn.setTextColor(0xFFFFFFFF);
            btn.setGravity(android.view.Gravity.CENTER);
            btn.setPadding((int) dp(14), (int) dp(8), (int) dp(14), (int) dp(8));
            btn.setOnClickListener(v -> {
                if (act == 0) {
                    CustomItem it = new CustomItem();
                    it.x1 = 0.25f; it.y1 = 0.35f;
                    it.x2 = 0.75f; it.y2 = 0.35f;
                    it.palIdx = paletteIndex();
                    CUSTOM.add(it);
                    sel[0] = CUSTOM.size() - 1;
                    canvasView.invalidate();
                } else if (act == 1 && sel[0] >= 0 && sel[0] < CUSTOM.size()) {
                    CustomItem it = CUSTOM.get(sel[0]);
                    it.anchored = !it.anchored;
                    if (it.anchored && fragment instanceof ChatActivity) {
                        it.dialogId = ((ChatActivity) fragment).getDialogId();
                    } else if (!it.anchored) {
                        it.dialogId = 0;
                    }
                    canvasView.invalidate();
                } else if (act == 2 && sel[0] >= 0 && sel[0] < CUSTOM.size()) {
                    CustomItem it = CUSTOM.get(sel[0]);
                    it.wireIdx = (it.wireIdx + 1) % WIRE_COLORS.length;
                    it.palIdx = ((it.palIdx < 0 ? 0 : it.palIdx) + 1) % PALETTES.length;
                    canvasView.invalidate();
                } else if (act == 3 && sel[0] >= 0 && sel[0] < CUSTOM.size()) {
                    CUSTOM.remove(sel[0]);
                    sel[0] = CUSTOM.size() - 1;
                    canvasView.invalidate();
                } else if (act == 4) {
                    saveCustom();
                    if (editor.getParent() instanceof ViewGroup) {
                        ((ViewGroup) editor.getParent()).removeView(editor);
                    }
                }
            });
            bar.addView(btn);
        }
        android.widget.FrameLayout.LayoutParams blp = new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                android.view.Gravity.BOTTOM | android.view.Gravity.CENTER_HORIZONTAL);
        blp.bottomMargin = (int) dp(24) + AndroidUtilities.navigationBarHeight;
        editor.addView(bar, blp);
        decor.addView(editor, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }
}
