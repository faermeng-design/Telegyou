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

    private static final int SHAPE_COUNT = 7;
    private static final Random RNG = new Random();

    public static void drawShape(Canvas c, float cx, float cy, float r, int type, Paint p) {
        int t = ((type % SHAPE_COUNT) + SHAPE_COUNT) % SHAPE_COUNT;
        Path path = new Path();
        switch (t) {
            case 0: // круг
                c.drawCircle(cx, cy, r, p);
                return;
            case 1: { // squircle / скруглённый квадрат
                RectF rf = new RectF(cx - r, cy - r, cx + r, cy + r);
                c.drawRoundRect(rf, r * 0.45f, r * 0.45f, p);
                return;
            }
            case 2: // ромб
                path.moveTo(cx, cy - r * 1.15f);
                path.lineTo(cx + r * 1.15f, cy);
                path.lineTo(cx, cy + r * 1.15f);
                path.lineTo(cx - r * 1.15f, cy);
                path.close();
                c.drawPath(path, p);
                return;
            case 3: { // 4-лучевая звезда M3 Expressive
                float inner = r * 0.44f;
                float outer = r * 1.22f;
                for (int i = 0; i < 8; i++) {
                    double ang = i * Math.PI / 4.0 - Math.PI / 2.0;
                    float rad = (i % 2 == 0) ? outer : inner;
                    float x = cx + (float) (Math.cos(ang) * rad);
                    float y = cy + (float) (Math.sin(ang) * rad);
                    if (i == 0) path.moveTo(x, y);
                    else path.lineTo(x, y);
                }
                path.close();
                c.drawPath(path, p);
                return;
            }
            case 4: // треугольник
                for (int i = 0; i < 3; i++) {
                    double ang = i * 2.0 * Math.PI / 3.0 - Math.PI / 2.0;
                    float x = cx + (float) (Math.cos(ang) * r * 1.18f);
                    float y = cy + (float) (Math.sin(ang) * r * 1.18f);
                    if (i == 0) path.moveTo(x, y);
                    else path.lineTo(x, y);
                }
                path.close();
                c.drawPath(path, p);
                return;
            case 5: // шестиугольник
                for (int i = 0; i < 6; i++) {
                    double ang = i * Math.PI / 3.0;
                    float x = cx + (float) (Math.cos(ang) * r * 1.1f);
                    float y = cy + (float) (Math.sin(ang) * r * 1.1f);
                    if (i == 0) path.moveTo(x, y);
                    else path.lineTo(x, y);
                }
                path.close();
                c.drawPath(path, p);
                return;
            default: { // клевер / цветок
                float off = r * 0.46f;
                float sr = r * 0.62f;
                c.drawCircle(cx - off, cy, sr, p);
                c.drawCircle(cx + off, cy, sr, p);
                c.drawCircle(cx, cy - off, sr, p);
                c.drawCircle(cx, cy + off, sr, p);
            }
        }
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

            @Override
            public void draw(Canvas canvas) {
                p.setColor(tv.getCurrentTextColor());
                float cx = getBounds().exactCenterX();
                float cy = getBounds().exactCenterY();
                float r = Math.min(getBounds().width(), getBounds().height()) * 0.20f;
                drawShape(canvas, cx, cy, r, shape, p);
            }

            @Override public void setAlpha(int alpha) { p.setAlpha(alpha); }
            @Override public void setColorFilter(ColorFilter cf) { p.setColorFilter(cf); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        });
    }

    private static final class ShapeSpan extends ReplacementSpan {
        final int pos;
        final int shape;

        ShapeSpan(int pos, int shape) {
            this.pos = pos;
            this.shape = shape;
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
            drawShape(canvas, cx, cy, r, shape, paint);
            paint.setStyle(oldStyle);
        }
    }

    private static final class Transformation extends PasswordTransformationMethod {
        private final int seed = RNG.nextInt(10000);

        @Override
        public CharSequence getTransformation(CharSequence source, View view) {
            CharSequence base = super.getTransformation(source, view);
            return new ShapeCharSequence(base, seed);
        }
    }

    private static final class ShapeCharSequence implements CharSequence, GetChars, Spanned {
        private final CharSequence base;
        private final int seed;

        ShapeCharSequence(CharSequence base, int seed) {
            this.base = base;
            this.seed = seed;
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
                for (int i = start; i < end && i < base.length(); i++) {
                    if (base.charAt(i) == '\u2022') {
                        int shape = Math.abs((seed + i * 37) ^ (i * 13)) % SHAPE_COUNT;
                        list.add(new ShapeSpan(i, shape));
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
