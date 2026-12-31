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

import org.telegram.ui.ActionBar.Theme;
import java.util.WeakHashMap;

/**
 * Telegyou: новогодняя гирлянда.
 *  - вокруг названия «Telegyou» в списке чатов (провод обвивает слово, по бокам свисают петли);
 *  - над нижней панелью, вверху страниц настроек мода и под шапкой чата (провисающие «волны»).
 */
public class TelegyouGarland extends View {

    private static final WeakHashMap<View, Strip> STRIPS = new WeakHashMap<>();
    public static final String[] PALETTE_NAMES = {
            "Классика", "Тёплый золотой", "Холодный неон", "Пастель", "Белый", "Динамическая", "Монохром"
    };
    private static final int[][] PALETTES = {
            {0xFFF5C878, 0xFF7EE0C3, 0xFFF29CB8, 0xFF8EC5FC},
            {0xFFFFD54F, 0xFFFFB300, 0xFFFFF176},
            {0xFF38BDF8, 0xFFA855F7, 0xFF2DD4BF},
            {0xFFFF8FAB, 0xFFA0E7E5, 0xFFFBE7C6},
            {0xFFFFFFFF, 0xFFE2E8F0, 0xFFCBD5E1},
            {0xFFD4C1EF, 0xFFEFB8C8, 0xFF8A76AB}, {0xFFE6D7FB, 0xFFC8A8F0, 0xFF8A76AB}
    };
    private static final RadialGradient[][] HALOS = new RadialGradient[PALETTES.length][];
    static {
        for (int i=0;i<PALETTES.length;i++) {
            HALOS[i] = new RadialGradient[PALETTES[i].length];
            for (int j=0;j<PALETTES[i].length;j++) {
                int color = PALETTES[i][j];
                HALOS[i][j] = new RadialGradient(0,25,38,color,color & 0x00ffffff,Shader.TileMode.CLAMP);
            }
        }
    }
    private static final int[] WIRE_COLORS = {
            0xFF4A4357, 0xFF1F1F24, 0xFFFFFFFF, 0xFFB45309, 0xFF3B82F6, 0xFFEC4899
    };
    private static final long FRAME = 42;
    private static final WeakHashMap<TelegyouGarland, Boolean> TITLES = new WeakHashMap<>();
    private static boolean editing;

    private static volatile int animation = -1;
    public static int animation() {
        if (animation < 0) {
            try { animation = Math.max(0, Math.min(3, prefs().getInt("animation", 0))); }
            catch (ClassCastException stale) { animation = 0; }
        }
        return animation;
    }
    public static void setAnimation(int mode) {
        animation = Math.max(0, Math.min(3, mode));
        prefs().edit().putInt("animation", animation).apply();
        refreshOverlay();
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

        try {
            prefs().edit().putBoolean("garland", on).apply();
        } catch (Throwable ignored) {
        }
    }

    public static int paletteIndex() {
        Integer p = palIdx;
        if (p == null) {
            try {
                p = Math.max(0, Math.min(PALETTES.length - 1, prefs().getInt("garland_pal", 5)));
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
            wire.setColor(0xFF4A4357);
        }

        void wire(Canvas c, Path p, int alpha) {
            if (wire.getColor() == 0xFF4A4357 || wire.getColor() == 0xFFCFC5DB) wire.setColor(Theme.isCurrentThemeDark() ? 0xFFCFC5DB : 0xFF4A4357);
            wire.setAlpha((int) (alpha * 0.9f));
            c.drawPath(p, wire);
            wire.setAlpha(255);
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

        final Path drop = new Path();
        final Paint filament = new Paint(Paint.ANTI_ALIAS_FLAG);
        {
            drop.moveTo(0,8);
            drop.cubicTo(8,8,14,19,14,27);
            drop.cubicTo(14,35.5f,7.8f,42,0,42);
            drop.cubicTo(-7.8f,42,-14,35.5f,-14,27);
            drop.cubicTo(-14,19,-8,8,0,8);
            filament.setStyle(Paint.Style.STROKE);
            filament.setStrokeWidth(1.7f);

        }

        void one(Canvas c, float x, float y, int idx, float t, int alpha, float scale, int overridePal) {
            int pal = overridePal < 0 ? paletteIndex() : Math.min(overridePal,PALETTES.length-1);
            int slot = idx % PALETTES[pal].length;
            int col = PALETTES[pal][slot];
            glow.setShader(HALOS[pal][slot]);
            float lv = level(idx, t);
            int shape = idx % 3;
            float unit = dp(10) * scale / 44f;
            int saved = c.save();
            c.translate(x, y);
            c.scale(unit, unit);
            if (t != 0) c.rotate((idx % 2 == 0 ? -4.5f : 4.2f) * (float)Math.cos((t + idx*.42f)*1.65347));
            glow.setAlpha((int)(alpha * lv * .62f));
            c.drawCircle(0,25,38,glow);
            bulb.setColor(col);
            bulb.setAlpha((int)(alpha * lv));
            if (shape == 0) c.drawRoundRect(-11,8,11,44,11,11,bulb);
            else if (shape == 1) c.drawRoundRect(-13.5f,8,13.5f,38,10.5f,10.5f,bulb);
            else c.drawPath(drop,bulb);
            filament.setColor(0xFFFFFFFF);
            filament.setAlpha((int)(alpha * lv * .65f));
            c.drawArc(-3,11,3,27,0,180,false,filament);
            bulb.setColor(0xFFFFFFFF);
            bulb.setAlpha((int)(alpha * lv * .7f));
            c.drawRoundRect(-8,14,-4,26,2,2,bulb);
            bulb.setColor(0xFF36343B);
            bulb.setAlpha(alpha);
            c.drawRoundRect(-6.5f,0,6.5f,9,3.5f,3.5f,bulb);
            c.restoreToCount(saved);
        }
    }

    private static float dp(float v) {
        return AndroidUtilities.dp(v);
    }

    private static float now() {
        return SystemClock.uptimeMillis() / 1000f;
    }

    /** Яркость лампочки i (0..1) в момент t по текущему режиму. */
    private static final float[][] TIMES = {{0,.5f,1},{0,.3f,.6f,1},{0,.14f,.22f,.56f,.66f,1}};
    private static final float[][] LIGHT = {{.42f,1,.42f},{.28f,1,.52f,.28f},{.3f,1,.4f,.96f,.25f,.3f}};
    static float level(int i, float t) {
        int m = animation();
        if (m < 0 || m >= 3 || t == 0) return 1;
        float phase = m == 0 ? (t+i*.35f)/3.2f : m == 1 ? (t+i*.21f)/2.1f
                : (t+(i*.63f)%2.4f)/(1.7f+i%3*.55f);
        phase -= (float)Math.floor(phase);
        float[] times = TIMES[m], levels = LIGHT[m];
        int k = 1;
        while (k < times.length-1 && phase > times[k]) k++;
        float f = (phase-times[k-1])/(times[k]-times[k-1]);
        return levels[k-1]+(levels[k]-levels[k-1])*f*f*(3-2*f);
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
    private final Path front = new Path();

    public TelegyouGarland(Context c, View target, float textWidthDp) {
        super(c);
        this.target = target;
        TITLES.put(this, Boolean.TRUE);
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
            if (motionEnabled()) postInvalidateDelayed(300);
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
        float t = motionEnabled() ? now() : 0;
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
        if (motionEnabled()) postInvalidateDelayed(TelegyouSnow.busy() ? 180L : FRAME);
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

    public static void belowHeader(View host,View header) {
        if(header!=null)attachStrip(host,EDGE_TOP,0,4,.75f,header);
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
            boolean motion = motionEnabled();
            if (!isOn()) return;
            float W = getBounds().width(), H = getBounds().height();
            if (W <= 0 || H <= 0) {
                return;
            }
            float t = motion ? now() : 0;
            int n = Math.max(3, Math.round(W / dp(120)));
            float seg = W / n;
            float y0 = edge == EDGE_TOP ? offset + dp(2) : H - offset - sag - dp(11) * scale;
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
                if(edge==EDGE_TOP){
                    y0=panelTop+panel.getHeight()+dp(3);
                    c.clipRect(0,y0-dp(2),W,H);
                }else{
                float limit = panelTop - dp(5);
                if (limit <= dp(16)) {
                    c.restoreToCount(saved);
                    return;
                }
                c.clipRect(0, 0, W, limit);
                y0 = limit - sag - dp(10) * scale;
                }
            }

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
        float sag = .18f;

        private final Path curve = new Path();
        private float[] points = new float[48];
        private float startX, startY, endX, endY, bend;
        private int count;

        // Both editor and live overlay use normalized endpoints and the same gravity curve.
        void draw(Canvas c, Painter painter, int w, int h, int index, float t) {
            float ax=x1*w, ay=y1*h, bx=x2*w, by=y2*h;
            if (ax!=startX || ay!=startY || bx!=endX || by!=endY || bend!=sag) {
                startX=ax; startY=ay; endX=bx; endY=by; bend=sag;
                float span=(float)Math.hypot(bx-ax, by-ay);
                float depth=Math.min(span*.38f,dp(120))*sag;
                // Gravity pulls down. Near-vertical strands bow sideways to avoid doubling back.
                float sideways = span > 0 ? Math.abs(by-ay)/span : 0;
                float cx=(ax+bx)*.5f, cy=(ay+by)*.5f;
                float horizontalSpace = Math.max(0, Math.max(cx,w-cx)-dp(10));
                float downSpace = Math.max(0,h-Math.max(ay,by)-dp(12));
                float offX = Math.min(depth*sideways, horizontalSpace) * (cx > w*.5f ? -1 : 1);
                float offY = Math.min(depth*(1-sideways),downSpace);
                curve.rewind();
                curve.moveTo(ax,ay);
                curve.quadTo(cx+2*offX,cy+2*offY,bx,by);
                painter.pm.setPath(curve,false);
                float length=painter.pm.getLength();
                count=length < dp(4) ? 0 : Math.max(1,Math.round(length/dp(23)));
                if (count*2>points.length) points=new float[count*2+32];
                for (int i=0;i<count;i++) {
                    painter.pm.getPosTan((i+.5f)*length/count,painter.pos,null);
                    points[i*2]=painter.pos[0];
                    points[i*2+1]=painter.pos[1];
                }
            }
            if (count == 0) return;
            painter.wire.setColor(WIRE_COLORS[Math.max(0, Math.min(WIRE_COLORS.length-1, wireIdx))]);
            painter.wire(c,curve,255);
            for (int i=0;i<count;i++) {
                painter.one(c,points[i*2],points[i*2+1],index*17+i,t,255,1.08f,palIdx);
            }
        }

        boolean hit(float x, float y) {
            float r = dp(20);
            for (int i=0;i<count;i++) {
                float dx=points[i*2]-x, dy=points[i*2+1]-y;
                if (dx*dx+dy*dy < r*r) return true;
            }
            return false;
        }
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
        return animation() != 3 && (android.os.Build.VERSION.SDK_INT < 26 || android.animation.ValueAnimator.areAnimatorsEnabled());
    }

    private static void refreshOverlay() {
        synchronized (STRIPS) {
            for (Strip strip : STRIPS.values()) strip.invalidateSelf();
        }
        for (TelegyouGarland title : TITLES.keySet()) title.postInvalidate();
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
                it.sag = Math.max(0, Math.min(1, (float)o.optDouble("sag", .18)));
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
                o.put("sag", it.sag);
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
            if (editing || !isOn() || CUSTOM.isEmpty()) {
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
                it.draw(c,painter,w,h,i,t);
            }
            c.restoreToCount(saved);
            if (drew && motion) {
                postInvalidateDelayed(TelegyouSnow.busy() ? 180L : FRAME);
            }
        }
    }

    private static final Object HANG_EDITOR_TAG = new Object();

    static boolean closeEditor(boolean commit) {
        android.app.Activity a = LaunchActivity.instance;
        if (!editing || a == null || a.getWindow() == null) return false;
        View editor = a.getWindow().getDecorView().findViewWithTag(HANG_EDITOR_TAG);
        if (editor == null) return false;
        if (commit) {
            saveCustom();
            if (editor.getParent() instanceof ViewGroup) ((ViewGroup) editor.getParent()).removeView(editor);
        }
        return true;
    }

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
        editor.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            public void onViewAttachedToWindow(View v) { editing = true; refreshOverlay(); }
            public void onViewDetachedFromWindow(View v) { editing = false; refreshOverlay(); }
        });
        editor.setClickable(true);
        editor.setBackgroundColor(0x55000000);
        final int[] sel = {CUSTOM.isEmpty() ? -1 : CUSTOM.size() - 1};
        final android.widget.SeekBar tension = new android.widget.SeekBar(a);
        tension.setMax(100);
        tension.setContentDescription(org.telegram.messenger.TelegyouLang.t("Натяжение гирлянды"));
        final android.widget.ImageButton[] pin = new android.widget.ImageButton[1];
        final Runnable sync = () -> {
            if (pin[0] != null) {
                boolean locked = sel[0] >= 0 && CUSTOM.get(sel[0]).anchored;
                pin[0].setColorFilter(locked ? 0xFF7EE0C3 : 0xFFE6D7FB);
                pin[0].setContentDescription(org.telegram.messenger.TelegyouLang.t(locked ? "Открепить" : "Закрепить"));
            }
            tension.setEnabled(sel[0] >= 0);
            tension.setProgress(sel[0] < 0 ? 82 : Math.round(100 * (1 - CUSTOM.get(sel[0]).sag)));
        };
        sync.run();
        final Painter ep = new Painter();

        final Paint handleP = new Paint(Paint.ANTI_ALIAS_FLAG);

        final View canvasView = new View(a) {
            int dragIdx = -1;
            int dragEnd = 0;
            float lastX, lastY;

            @Override
            protected void onDraw(Canvas c) {
                int w = getWidth(), h = getHeight();
                if (w <= 0 || h <= 0) {
                    return;
                }
                float t = motionEnabled() ? now() : 0;
                for (int i = 0; i < CUSTOM.size(); i++) {
                    CustomItem it = CUSTOM.get(i);
                    float px1 = it.x1 * w, py1 = it.y1 * h;
                    float px2 = it.x2 * w, py2 = it.y2 * h;
                    it.draw(c,ep,w,h,i,t);
                    if (i == sel[0]) {
                        handleP.setColor(0xFFFFFFFF);
                        c.drawCircle(px1, py1, dp(10), handleP);
                        c.drawCircle(px2, py2, dp(10), handleP);
                        handleP.setColor(it.anchored ? 0xFF38BDF8 : 0xFF9B5CFF);
                        c.drawCircle(px1, py1, dp(6), handleP);
                        c.drawCircle(px2, py2, dp(6), handleP);
                    }
                }
                if (isShown() && getWindowVisibility() == VISIBLE && motionEnabled() && !CUSTOM.isEmpty()) postInvalidateDelayed(TelegyouSnow.busy() ? 180L : FRAME);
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
                        if (dragIdx < 0) {
                            for (int i=CUSTOM.size()-1;i>=0;i--) {
                                if (!CUSTOM.get(i).hit(x,y)) continue;
                                sel[0]=dragIdx=i;
                                dragEnd=3;
                                lastX=x; lastY=y;
                                break;
                            }
                        }
                        sync.run();
                        invalidate();
                        return true; // Consume taps between handles so settings underneath stay inactive.
                    case android.view.MotionEvent.ACTION_MOVE:
                        if (dragIdx >= 0 && dragIdx < CUSTOM.size()) {
                            CustomItem it = CUSTOM.get(dragIdx);
                            if (it.anchored) return true;
                            float nx = Math.max(0.03f, Math.min(0.97f, x / w));
                            float ny = Math.max(0.06f, Math.min(0.90f, y / h));
                            if (dragEnd == 3) {
                                float dx=Math.max(.03f-Math.min(it.x1,it.x2),Math.min(.97f-Math.max(it.x1,it.x2),(x-lastX)/w));
                                float dy=Math.max(.06f-Math.min(it.y1,it.y2),Math.min(.90f-Math.max(it.y1,it.y2),(y-lastY)/h));
                                it.x1+=dx; it.x2+=dx; it.y1+=dy; it.y2+=dy;
                                lastX=x; lastY=y;
                            } else if (dragEnd == 1) {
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


        tension.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(android.widget.SeekBar bar) {}
            public void onStopTrackingTouch(android.widget.SeekBar bar) {}
            public void onProgressChanged(android.widget.SeekBar bar, int value, boolean user) {
                if (!user || sel[0] < 0 || sel[0] >= CUSTOM.size()) return;
                CUSTOM.get(sel[0]).sag = 1 - value / 100f;
                canvasView.invalidate();
            }
        });
        int[] icons = {org.telegram.messenger.R.drawable.tgy_light_add, org.telegram.messenger.R.drawable.tgy_light_pin,
                org.telegram.messenger.R.drawable.tgy_light_palette, org.telegram.messenger.R.drawable.tgy_light_delete,
                org.telegram.messenger.R.drawable.tgy_light_done};
        String[] labels = {"Добавить", "Закрепить", "Цвета лампочек", "Удалить", "Готово"};
        for (int b = 0; b < icons.length; b++) {
            final int act = b;
            android.widget.ImageButton btn = new android.widget.ImageButton(a);
            btn.setImageResource(icons[b]);
            if (b == 1) pin[0] = btn;
            btn.setBackgroundColor(0);
            btn.setContentDescription(org.telegram.messenger.TelegyouLang.t(labels[b]));
            btn.setOnClickListener(v -> {
                if (act == 0) {
                    CustomItem it = new CustomItem();
                    if (!isOn()) setOn(true);
                    it.x1 = 0.18f; it.y1 = 0.20f + (CUSTOM.size() % 6) * .085f;
                    it.x2 = 0.82f; it.y2 = it.y1;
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
                    closeEditor(true);
                }
                sync.run();
            });
            bar.addView(btn, new android.widget.LinearLayout.LayoutParams(0,(int)dp(48),1));

        }
        sync.run();
        android.widget.FrameLayout.LayoutParams blp = new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                android.view.Gravity.BOTTOM | android.view.Gravity.CENTER_HORIZONTAL);
        blp.bottomMargin = (int) dp(24) + AndroidUtilities.navigationBarHeight;
        android.widget.LinearLayout controls = new android.widget.LinearLayout(a);
        controls.setOrientation(android.widget.LinearLayout.VERTICAL);
        controls.setBackground(barBg);
        android.widget.TextView caption = new android.widget.TextView(a);
        caption.setText(tension.getContentDescription());
        caption.setTextColor(0xFFE6D7FB);
        caption.setGravity(android.view.Gravity.CENTER);
        caption.setPadding(0,(int)dp(10),0,0);
        controls.addView(caption);
        controls.addView(tension,-1,(int)dp(38));
        controls.addView(bar,-1,-2);
        blp.width = Math.min((int)dp(320),a.getResources().getDisplayMetrics().widthPixels - (int)dp(20));
        editor.addView(controls, blp);
        decor.addView(editor, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }
}
