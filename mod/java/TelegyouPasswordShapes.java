package org.telegram.messenger;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.GetChars;
import android.text.Spanned;
import android.text.method.PasswordTransformationMethod;
import android.text.style.ReplacementSpan;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import java.util.Random;

/** Telegyou: случайные фигуры Material 3 Expressive вместо обычных точек при вводе скрытого пароля. */
public class TelegyouPasswordShapes {

    private static final int SHAPE_COUNT = TelegyouContours.RADII.length;
    private static final Random RNG = new Random();

    private static final int POINTS = TelegyouContours.POINTS;
    private static final float[] COS = new float[POINTS], SIN = new float[POINTS];
    private static final float[][] RADII = TelegyouContours.RADII;
    private static final ThreadLocal<Path> MORPH_PATH = new ThreadLocal<Path>() {
        @Override protected Path initialValue() { return new Path(); }
    };
    static {
        for (int i = 0; i < POINTS; i++) {
            double angle = 2 * Math.PI * i / POINTS - Math.PI / 2;
            COS[i] = (float) Math.cos(angle);
            SIN[i] = (float) Math.sin(angle);
        }
    }

    public static void drawShape(Canvas c, float cx, float cy, float r, int type, Paint p) {
        drawMorph(c, cx, cy, r, type, 1f, p);
    }

    private static void drawMorph(Canvas c, float cx, float cy, float r, int type, float progress, Paint p) {
        int t = ((type % SHAPE_COUNT) + SHAPE_COUNT) % SHAPE_COUNT;
        float v = Math.max(0f, Math.min(1f, progress));
        float k = 1f - (1f - v) * (1f - v) * (1f - v);
        drawContour(c, cx, cy, r, -1, t, k, p);
    }

    static void drawContour(Canvas c, float cx, float cy, float r, int from, int to, float k, Paint p) {
        float[] origin = from < 0 ? null : RADII[from];
        float[] target = RADII[to];
        Path path = MORPH_PATH.get();
        path.rewind();
        int last = POINTS - 1;
        float prev = r * ((origin == null ? 1f : origin[last]) * (1f-k) + target[last] * k);
        float x = cx + COS[last] * prev, y = cy + SIN[last] * prev;
        for (int i = 0; i <= POINTS; i++) {
            int j = i == POINTS ? 0 : i;
            float radius = r * ((origin == null ? 1f : origin[j]) * (1f-k) + target[j] * k);
            float nx = cx + COS[j] * radius, ny = cy + SIN[j] * radius;
            if (i == 0) path.moveTo((x+nx)*.5f, (y+ny)*.5f);
            else path.quadTo(x, y, (x+nx)*.5f, (y+ny)*.5f);
            x = nx;
            y = ny;
        }
        path.close();
        c.drawPath(path,p);
    }

    private static float motionProgress(View view, long start) {
        if (start <= 0 || view == null || !view.isAttachedToWindow() || !view.isShown()
                || (android.os.Build.VERSION.SDK_INT >= 26 && !android.animation.ValueAnimator.areAnimatorsEnabled())) return 1f;
        float p = Math.min(1f, (android.os.SystemClock.uptimeMillis() - start) / 240f);
        if (p < 1f) view.postInvalidateOnAnimation();
        return p;
    }

    public static void apply(EditText editText) {
        if (editText == null) {
            return;
        }
        if (TelegyouExpressive.design()) {
            editText.setTransformationMethod(new Transformation());
        } else {
            editText.setTransformationMethod(PasswordTransformationMethod.getInstance());
        }
    }

    public static void stylePinDot(TextView tv) {
        if (tv == null || !TelegyouExpressive.design()) {
            return;
        }
        final int shape = RNG.nextInt(SHAPE_COUNT);
        tv.setText("");
        tv.setBackground(new Drawable() {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            private long appearedAt;
            private boolean hidden = true;

            @Override
            public void draw(Canvas canvas) {
                p.setColor(tv.getCurrentTextColor());
                float cx = getBounds().exactCenterX();
                float cy = getBounds().exactCenterY();
                float r = Math.min(getBounds().width(), getBounds().height()) * 0.20f;
                if (tv.getAlpha() < .05f) hidden = true;
                else if (hidden) { appearedAt = android.os.SystemClock.uptimeMillis(); hidden = false; }
                drawMorph(canvas, cx, cy, r, shape, motionProgress(tv, appearedAt), p);
            }

            @Override public void setAlpha(int alpha) { p.setAlpha(alpha); }
            @Override public void setColorFilter(ColorFilter cf) { p.setColorFilter(cf); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        });
    }

    private static final class ShapeSpan extends ReplacementSpan {
        final int pos;
        final int shape;
        final long appearedAt;
        final java.lang.ref.WeakReference<View> owner;

        ShapeSpan(int pos, int shape, long appearedAt, java.lang.ref.WeakReference<View> owner) {
            this.pos = pos;
            this.shape = shape;
            this.appearedAt = appearedAt;
            this.owner = owner;
        }

        @Override
        public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
            return Math.max(1, Math.round(paint.measureText("\u2022") * 1.35f));
        }

        @Override
        public void draw(Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom, Paint paint) {
            float w = Math.max(1f, paint.measureText("\u2022") * 1.35f);
            float r = Math.max(AndroidUtilities.dpf2(3.5f), paint.getTextSize() * 0.23f);
            float cx = x + w * 0.5f;
            float cy = y + (paint.ascent() + paint.descent()) * 0.5f;
            Paint.Style oldStyle = paint.getStyle();
            paint.setStyle(Paint.Style.FILL);
            drawMorph(canvas, cx, cy, r, shape, motionProgress(owner.get(), appearedAt), paint);
            paint.setStyle(oldStyle);
        }
    }

    private static final class Transformation extends PasswordTransformationMethod {
        private final int seed = RNG.nextInt(10000);

        @Override
        public CharSequence getTransformation(CharSequence source, View view) {
            CharSequence base = super.getTransformation(source, view);
            return new ShapeCharSequence(base, seed, view);
        }
    }

    private static final class ShapeCharSequence implements CharSequence, GetChars, Spanned {
        private final CharSequence base;
        private final int seed;
        private final java.lang.ref.WeakReference<View> owner;
        private int lastMasked = -1;
        private long lastAppeared;

        ShapeCharSequence(CharSequence base, int seed, View view) {
            this.base = base;
            this.seed = seed;
            this.owner = new java.lang.ref.WeakReference<>(view);
        }

        @Override public int length() { return base.length(); }
        @Override public char charAt(int index) { return base.charAt(index); }
        @Override public CharSequence subSequence(int start, int end) { return base.subSequence(start, end); }
        @Override public String toString() { return base.toString(); }

        @Override
        public void getChars(int start, int end, char[] dest, int destoff) {
            if (base instanceof GetChars) {
                ((GetChars) base).getChars(start, end, dest, destoff);
            } else {
                for (int i = start; i < end; i++) {
                    dest[destoff + i - start] = base.charAt(i);
                }
            }
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T[] getSpans(int start, int end, Class<T> type) {
            if (type == ReplacementSpan.class || type == android.text.style.MetricAffectingSpan.class || type == android.text.style.CharacterStyle.class) {
                java.util.ArrayList<ShapeSpan> list = new java.util.ArrayList<>();
                int last = base.length() - 1;
                if (last >= 0 && base.charAt(last) == '\u2022' && last != lastMasked) {
                    lastMasked = last;
                    lastAppeared = android.os.SystemClock.uptimeMillis();
                } else if (last < lastMasked) {
                    lastMasked = -1;
                    lastAppeared = 0L;
                }
                for (int i = start; i < end && i < base.length(); i++) {
                    if (base.charAt(i) == '\u2022') {
                        int shape = Math.abs((seed + i * 37) ^ (i * 13)) % SHAPE_COUNT;
                        list.add(new ShapeSpan(i, shape, i == lastMasked ? lastAppeared : 0L, owner));
                    }
                }
                T[] arr = (T[]) java.lang.reflect.Array.newInstance(type, list.size());
                return list.toArray(arr);
            }
            return (T[]) java.lang.reflect.Array.newInstance(type, 0);
        }

        @Override
        public int getSpanStart(Object tag) {
            return tag instanceof ShapeSpan ? ((ShapeSpan) tag).pos : -1;
        }

        @Override
        public int getSpanEnd(Object tag) {
            return tag instanceof ShapeSpan ? ((ShapeSpan) tag).pos + 1 : -1;
        }

        @Override public int getSpanFlags(Object tag) { return Spanned.SPAN_EXCLUSIVE_EXCLUSIVE; }

        @Override
        public int nextSpanTransition(int start, int limit, Class type) {
            if (type == null || type == ReplacementSpan.class || type == Object.class) {
                for (int i = start; i < limit && i < base.length(); i++) {
                    if (base.charAt(i) == '\u2022') {
                        return i + 1;
                    }
                }
            }
            return limit;
        }
    }
}

