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
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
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
    private static final ArrayList<CustomWire> CUSTOM_WIRES = new ArrayList<>();
    private static boolean customLoaded;
    private static final Path CUSTOM_PATH = new Path();
    private static final Paint CUSTOM_WIRE_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint CUSTOM_BULB_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final class CustomWire {
        float x1, y1, x2, y2;
        int colorSlot;
        long anchorDialogId;
        CustomWire(float x1, float y1, float x2, float y2, int colorSlot, long anchorDialogId) {
            this.x1 = x1; this.y1 = y1; this.x2 = x2; this.y2 = y2;
            this.colorSlot = Math.floorMod(colorSlot, 3); this.anchorDialogId = anchorDialogId;
        }
    }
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
    private static volatile int[] customColors;
    private static volatile long activeChatDialogId;
    private static volatile long lastChatDialogId;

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

    public static void setActiveChat(long dialogId) {
        activeChatDialogId = dialogId;
        if (dialogId != 0) lastChatDialogId = dialogId;
    }

    public static long lastChatDialogId() { return lastChatDialogId; }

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

    private static int[] colors() {
        int[] cached = customColors;
        if (cached == null) {
            synchronized (TelegyouGarland.class) {
                cached = customColors;
                if (cached == null) {
                    cached = new int[3];
                    try {
                        SharedPreferences p = prefs();
                        for (int i = 0; i < 3; i++) cached[i] = p.getInt("bulb_color_" + i, COLORS[i]);
                    } catch (Throwable ignored) {
                        System.arraycopy(COLORS, 0, cached, 0, 3);
                    }
                    customColors = cached;
                }
            }
        }
        return cached;
    }

    public static int bulbColor(int slot) {
        return colors()[Math.floorMod(slot, 3)];
    }

    public static void setBulbColor(int slot, int color) {
        int index = Math.floorMod(slot, 3);
        colors()[index] = color;
        try { prefs().edit().putInt("bulb_color_" + index, color).apply(); } catch (Throwable ignored) { }
        synchronized (STRIPS) {
            for (View host : STRIPS.keySet()) if (host != null) host.invalidate();
        }
    }

    private static void loadCustomWires() {
        if (customLoaded) return;
        synchronized (CUSTOM_WIRES) {
            if (customLoaded) return;
            try {
                JSONArray array = new JSONArray(prefs().getString("custom_garlands_v1", "[]"));
                for (int i = 0; i < Math.min(8, array.length()); i++) {
                    JSONObject o = array.optJSONObject(i);
                    if (o == null) continue;
                    long anchor = o.has("anchor") ? o.optLong("anchor", 0) : (o.optBoolean("pinned", true) ? 0 : lastChatDialogId);
                    CUSTOM_WIRES.add(new CustomWire((float) o.optDouble("x1", 0.15), (float) o.optDouble("y1", 0.25),
                            (float) o.optDouble("x2", 0.75), (float) o.optDouble("y2", 0.25), o.optInt("slot", 0), anchor));
                }
            } catch (Throwable ignored) { }
            customLoaded = true;
        }
    }

    private static void saveCustomWires() {
        loadCustomWires();
        JSONArray array = new JSONArray();
        synchronized (CUSTOM_WIRES) {
            for (CustomWire wire : CUSTOM_WIRES) {
                JSONObject o = new JSONObject();
                try {
                    o.put("x1", wire.x1); o.put("y1", wire.y1); o.put("x2", wire.x2); o.put("y2", wire.y2);
                    o.put("slot", wire.colorSlot); o.put("pinned", wire.anchorDialogId == 0); o.put("anchor", wire.anchorDialogId);
                    array.put(o);
                } catch (Throwable ignored) { }
            }
        }
        try { prefs().edit().putString("custom_garlands_v1", array.toString()).apply(); } catch (Throwable ignored) { }
    }

    public static int customWireCount() {
        loadCustomWires();
        synchronized (CUSTOM_WIRES) { return CUSTOM_WIRES.size(); }
    }

    public static float[] customWire(int index) {
        loadCustomWires();
        synchronized (CUSTOM_WIRES) {
            if (index < 0 || index >= CUSTOM_WIRES.size()) return null;
            CustomWire w = CUSTOM_WIRES.get(index);
            return new float[]{w.x1, w.y1, w.x2, w.y2, w.colorSlot, w.anchorDialogId == 0 ? 1f : 0f};
        }
    }

    public static long customWireDialogId(int index) {
        loadCustomWires();
        synchronized (CUSTOM_WIRES) { return index >= 0 && index < CUSTOM_WIRES.size() ? CUSTOM_WIRES.get(index).anchorDialogId : 0; }
    }

    public static int addCustomWire() {
        loadCustomWires();
        synchronized (CUSTOM_WIRES) {
            if (CUSTOM_WIRES.size() >= 8) return -1;
            CUSTOM_WIRES.add(new CustomWire(0.18f, 0.28f + CUSTOM_WIRES.size() * 0.06f, 0.82f, 0.28f + CUSTOM_WIRES.size() * 0.06f, 0, 0));
        }
        saveCustomWires();
        return customWireCount() - 1;
    }

    public static void updateCustomWire(int index, float x1, float y1, float x2, float y2, int slot, boolean pinned, boolean save) {
        updateCustomWireAnchored(index, x1, y1, x2, y2, slot, pinned ? 0 : lastChatDialogId, save);
    }

    public static void updateCustomWireAnchored(int index, float x1, float y1, float x2, float y2, int slot, long anchorDialogId, boolean save) {
        loadCustomWires();
        synchronized (CUSTOM_WIRES) {
            if (index < 0 || index >= CUSTOM_WIRES.size()) return;
            CustomWire w = CUSTOM_WIRES.get(index);
            w.x1 = clamp01(x1); w.y1 = clamp01(y1); w.x2 = clamp01(x2); w.y2 = clamp01(y2);
            w.colorSlot = Math.floorMod(slot, 3); w.anchorDialogId = anchorDialogId;
        }
        if (save) saveCustomWires();
    }

    public static boolean anchorCustomWireToLastChat(int index) {
        long id = lastChatDialogId;
        if (id == 0) return false;
        float[] wire = customWire(index);
        if (wire == null) return false;
        updateCustomWireAnchored(index, wire[0], wire[1], wire[2], wire[3], (int) wire[4], id, true);
        return true;
    }

    public static void anchorCustomWireToScreen(int index) {
        float[] wire = customWire(index);
        if (wire != null) updateCustomWireAnchored(index, wire[0], wire[1], wire[2], wire[3], (int) wire[4], 0, true);
    }

    public static void removeCustomWire(int index) {
        loadCustomWires();
        synchronized (CUSTOM_WIRES) { if (index >= 0 && index < CUSTOM_WIRES.size()) CUSTOM_WIRES.remove(index); }
        saveCustomWires();
    }

    private static float clamp01(float value) { return Math.max(0f, Math.min(1f, value)); }

    /** Draw user-placed screen-pinned wires using normalized positions; a small bounded count keeps it cheap. */
    public static void drawCustomWires(Canvas canvas, int width, int height, boolean preview) {
        if (canvas == null || width <= 0 || height <= 0 || !isOn()) return;
        loadCustomWires();
        synchronized (CUSTOM_WIRES) {
            CUSTOM_WIRE_PAINT.setStyle(Paint.Style.STROKE);
            CUSTOM_WIRE_PAINT.setStrokeWidth(dp(preview ? 1.6f : 1.1f));
            CUSTOM_WIRE_PAINT.setStrokeCap(Paint.Cap.ROUND);
            CUSTOM_WIRE_PAINT.setColor(0xFF40513A);
            for (int i = 0; i < CUSTOM_WIRES.size(); i++) {
                CustomWire wire = CUSTOM_WIRES.get(i);
                if (!preview && wire.anchorDialogId != 0 && wire.anchorDialogId != activeChatDialogId) continue;
                float x1 = wire.x1 * width, y1 = wire.y1 * height;
                float x2 = wire.x2 * width, y2 = wire.y2 * height;
                float sag = Math.max(dp(8), Math.abs(x2 - x1) * 0.08f);
                CUSTOM_PATH.reset();
                CUSTOM_PATH.moveTo(x1, y1);
                CUSTOM_PATH.quadTo((x1 + x2) * 0.5f, (y1 + y2) * 0.5f + sag, x2, y2);
                canvas.drawPath(CUSTOM_PATH, CUSTOM_WIRE_PAINT);
                int bulbs = Math.max(3, Math.min(12, Math.round(Math.abs(x2 - x1) / Math.max(dp(26), 1))));
                CUSTOM_BULB_PAINT.setStyle(Paint.Style.FILL);
                CUSTOM_BULB_PAINT.setColor(bulbColor(wire.colorSlot));
                for (int b = 0; b <= bulbs; b++) {
                    float u = b / (float) bulbs;
                    float x = x1 + (x2 - x1) * u;
                    float y = (1-u)*(1-u)*y1 + 2*(1-u)*u*((y1+y2)*0.5f+sag) + u*u*y2;
                    float radius = dp(preview ? 3.2f : 2f);
                    canvas.drawCircle(x, y + radius, radius, CUSTOM_BULB_PAINT);
                }
            }
        }
    }

    static int color(int i, float t) {
        if (MODE == 4) {
            int k = (int) Math.floor(t * 1.5f + i * 0.34f);
            return bulbColor((k % 3 + 3) % 3);
        }
        return bulbColor(i % 3);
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
