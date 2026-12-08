package org.telegram.ui;

import android.content.Context;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import java.util.Random;

/**
 * Telegyou: живой фон предпросмотра иконки.
 * Лето — тёплые блики и листья, Осень — опадающая листва, Весна — цветущие ветви, Зима — снег и иней;
 * Снежная — тихий снегопад, Тропики — пальмовые листья, Пушистик — пушинки, Яркая — искры,
 * Неон — бегущие линии, Капля — капли и круги, Глянец — блик, Полночь — звёзды, Классика — пузырьки.
 */
public class TelegyouIconFx extends View {

    private String key = "classic";
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float[][] pts = new float[60][5];
    private long start = SystemClock.uptimeMillis();
    private float fade = 1f;

    public TelegyouIconFx(Context c) {
        super(c);
        glow.setMaskFilter(new BlurMaskFilter(TelegyouUi.dp(6), BlurMaskFilter.Blur.NORMAL));
        setLayerType(LAYER_TYPE_SOFTWARE, null);
        seed();
    }

    public void setKey(String k) {
        if (k == null || k.equals(key)) {
            return;
        }
        key = k;
        fade = 0f;
        seed();
        invalidate();
    }

    private void seed() {
        Random r = new Random(key.hashCode());
        for (float[] a : pts) {
            a[0] = r.nextFloat();
            a[1] = r.nextFloat();
            a[2] = 0.3f + r.nextFloat() * 0.7f;
            a[3] = r.nextFloat() * 6.28f;
            a[4] = r.nextFloat();
        }
        start = SystemClock.uptimeMillis();
    }

    private float dp(float v) {
        return TelegyouUi.dp(v);
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        float t = (SystemClock.uptimeMillis() - start) / 1000f;
        if (fade < 1f) {
            fade = Math.min(1f, fade + 0.05f);
        }
        int a255 = (int) (255 * fade);
        switch (key) {
            case "spring":
                branch(c, 0, h * 0.22f, 1, t, a255);
                branch(c, w, h * 0.58f, -1, t + 1.3f, a255);
                branch(c, 0, h * 0.82f, 1, t + 2.1f, a255);
                petals(c, w, h, t, a255);
                break;
            case "summer":
                summer(c, w, h, t, a255);
                break;
            case "autumn":
                autumn(c, w, h, t, a255);
                break;
            case "winter":
                snow(c, w, h, t, a255);
                frost(c, w, h, t, a255);
                break;
            case "snow":
                snow(c, w, h, t, a255);
                break;
            case "tropic":
                palm(c, 0, 0, 1, t, a255);
                palm(c, w, 0, -1, t + 0.8f, a255);
                palm(c, w, h, -1, t + 1.6f, a255, true);
                break;
            case "fluffy":
                fluff(c, w, h, t, a255);
                break;
            case "bright":
                sparkles(c, w, h, t, a255, 0xFFFFFFFF);
                break;
            case "neon":
                neon(c, w, h, t, a255);
                break;
            case "drop":
                drops(c, w, h, t, a255);
                break;
            case "gloss":
                gloss(c, w, h, t, a255);
                sparkles(c, w, h, t, a255 / 2, 0xFFFFFFFF);
                break;
            case "midnight":
                stars(c, w, h, t, a255);
                break;
            default:
                bubbles(c, w, h, t, a255);
                break;
        }
        postInvalidateOnAnimation();
    }

    // ---------- эффекты ----------

    /** Веточка выезжает сбоку и покачивается; листья — овалы. */
    private void branch(Canvas c, float x, float y, int dir, float t, int a) {
        float grow = Math.min(1f, t / 1.2f);
        float len = dp(110) * grow;
        float sway = (float) Math.sin(t * 1.4f) * 7f;
        c.save();
        c.translate(x, y);
        c.rotate(sway * dir);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(dp(3.2f));
        p.setColor(0x6B4A2F);
        p.setAlpha(a);
        path.reset();
        path.moveTo(0, 0);
        path.quadTo(dir * len * 0.5f, -dp(14), dir * len, dp(4));
        c.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
        for (int i = 1; i <= 5; i++) {
            float k = i / 5.5f;
            if (k > grow) {
                break;
            }
            float lx = dir * len * k;
            float ly = -dp(14) * 2 * k * (1 - k) + dp(4) * k * k;
            float leaf = (float) Math.sin(t * 2.2f + i) * 12f;
            for (int s = -1; s <= 1; s += 2) {
                c.save();
                c.translate(lx, ly);
                c.rotate(s * 40 * dir + leaf - (dir < 0 ? 180 : 0));
                p.setColor(i % 2 == 0 ? 0x7DD87A : 0xA6E89A);
                p.setAlpha(a);
                c.drawOval(0, -dp(5), dp(18), dp(5), p);
                c.restore();
            }
        }
        p.setColor(0xFFF2B8E0);
        p.setAlpha(a);
        c.drawCircle(dir * len, dp(4), dp(5) * grow, p);
        c.restore();
    }

    private void petals(Canvas c, float w, float h, float t, int a) {
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 14; i++) {
            float[] q = pts[i];
            float y = ((q[1] + t * 0.06f * q[2]) % 1f) * h;
            float x = q[0] * w + (float) Math.sin(t + q[3]) * dp(14);
            p.setColor(i % 3 == 0 ? 0xFFFFC7E8 : 0xFFB9F2A9);
            p.setAlpha((int) (a * 0.8f));
            c.save();
            c.translate(x, y);
            c.rotate((t * 60 + q[3] * 57) % 360);
            c.drawOval(-dp(4), -dp(2), dp(4), dp(2), p);
            c.restore();
        }
    }

    /** Тёплые солнечные блики, лёгкие листья и порхающие семена для «Лета». */
    private void summer(Canvas c, float w, float h, float t, int a) {
        float pulse = 0.5f + 0.5f * (float) Math.sin(t * 1.1f);
        float sx = w * 0.82f;
        float sy = h * 0.20f;
        glow.setStyle(Paint.Style.FILL);
        glow.setColor(0xFFFFE99A);
        glow.setAlpha((int) (a * (0.18f + pulse * 0.18f)));
        c.drawCircle(sx, sy, dp(28 + pulse * 8), glow);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFE7A1);
        p.setAlpha((int) (a * 0.88f));
        c.drawCircle(sx, sy, dp(13 + pulse * 2), p);
        branch(c, 0, h * 0.76f, 1, t, a);
        branch(c, w, h * 0.46f, -1, t + 1.1f, a);
        for (int i = 0; i < 7; i++) {
            float[] q = pts[i];
            float y = ((q[1] + t * 0.055f * q[2]) % 1f) * h;
            float x = q[0] * w + (float) Math.sin(t * 1.5f + q[3]) * dp(12);
            float flap = (float) Math.sin(t * 5f + q[3]);
            c.save();
            c.translate(x, y);
            c.rotate(flap * 24f);
            p.setColor(i % 2 == 0 ? 0xFFFFF5C1 : 0xFFFFD77A);
            p.setAlpha((int) (a * 0.72f));
            c.drawOval(-dp(4), -dp(2), dp(4), dp(2), p);
            c.drawCircle(-dp(4), 0, dp(1), p);
            c.restore();
        }
    }

    /** Опадающие золотистые листья с вращением и лёгким боковым ветром. */
    private void autumn(Canvas c, float w, float h, float t, int a) {
        int[] palette = {0xFFE98A35, 0xFFD85C35, 0xFFF2B94B, 0xFFB64C47, 0xFFDB793B};
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 18; i++) {
            float[] q = pts[i];
            float speed = 0.045f + q[2] * 0.045f;
            float y = ((q[1] + t * speed) % 1f) * (h + dp(18)) - dp(9);
            float x = q[0] * w + (float) Math.sin(t * 0.85f + q[3]) * dp(20);
            float angle = (float) Math.sin(t * 1.6f + q[3]) * 48f + (t * (q[4] > 0.5f ? 24f : -20f));
            float size = dp(3.5f + q[2] * 3.5f);
            c.save();
            c.translate(x, y);
            c.rotate(angle);
            p.setColor(palette[i % palette.length]);
            p.setAlpha((int) (a * (0.55f + q[2] * 0.35f)));
            path.reset();
            path.moveTo(0, -size * 1.6f);
            path.quadTo(size * 1.8f, -size * 0.7f, 0, size * 1.6f);
            path.quadTo(-size * 1.8f, -size * 0.7f, 0, -size * 1.6f);
            c.drawPath(path, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(dp(0.6f), size * 0.12f));
            p.setColor(0x99FFF1C2);
            c.drawLine(0, -size * 1.25f, 0, size * 1.25f, p);
            p.setStyle(Paint.Style.FILL);
            c.restore();
        }
    }

    /** Тонкие мерцающие снежинки поверх тихого зимнего снегопада. */
    private void frost(Canvas c, float w, float h, float t, int a) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(dp(0.9f));
        for (int i = 0; i < 7; i++) {
            float[] q = pts[i + 20];
            float twinkle = 0.35f + 0.65f * (0.5f + 0.5f * (float) Math.sin(t * 1.4f + q[3]));
            float x = q[0] * w + (float) Math.sin(t * 0.35f + q[3]) * dp(5);
            float y = q[1] * h;
            float r = dp(3.5f + q[2] * 2.5f);
            p.setColor(0xFFEAF7FF);
            p.setAlpha((int) (a * twinkle * 0.72f));
            c.save();
            c.rotate(30f, x, y);
            for (int arm = 0; arm < 3; arm++) {
                c.drawLine(x - r, y, x + r, y, p);
                c.rotate(60f, x, y);
            }
            c.restore();
        }
        p.setStyle(Paint.Style.FILL);
    }

    private void snow(Canvas c, float w, float h, float t, int a) {
        p.setStyle(Paint.Style.FILL);
        for (float[] q : pts) {
            float y = ((q[1] + t * 0.08f * q[2]) % 1f) * (h + dp(10)) - dp(5);
            float x = q[0] * w + (float) Math.sin(t * 0.9f + q[3]) * dp(12);
            p.setColor(0xFFFFFFFF);
            p.setAlpha((int) (a * (0.5f + q[2] * 0.5f)));
            c.drawCircle(x, y, dp(1.5f + q[2] * 2.2f), p);
        }
        // сугроб внизу
        p.setColor(0xFFFFFFFF);
        p.setAlpha((int) (a * 0.85f));
        path.reset();
        path.moveTo(0, h);
        path.lineTo(0, h - dp(16));
        path.quadTo(w * 0.25f, h - dp(30), w * 0.5f, h - dp(16));
        path.quadTo(w * 0.75f, h - dp(4), w, h - dp(20));
        path.lineTo(w, h);
        path.close();
        c.drawPath(path, p);
    }

    private void palm(Canvas c, float x, float y, int dir, float t, int a) {
        palm(c, x, y, dir, t, a, false);
    }

    private void palm(Canvas c, float x, float y, int dir, float t, int a, boolean up) {
        c.save();
        c.translate(x, y);
        c.rotate((float) Math.sin(t * 1.1f) * 6f * dir + (up ? 180 : 0));
        p.setStyle(Paint.Style.FILL);
        for (int l = 0; l < 3; l++) {
            float ang = (20 + l * 25) * (up ? -dir : dir);
            c.save();
            c.rotate(ang);
            p.setColor(0xFF1E5B3A);
            p.setAlpha((int) (a * 0.75f));
            float len = dp(95 - l * 12);
            for (int i = 0; i < 9; i++) {
                float k = i / 9f;
                float lx = (up ? -dir : dir) * len * k;
                c.save();
                c.translate(lx, len * 0.25f * k);
                c.rotate(60 * (up ? -dir : dir) + (float) Math.sin(t * 2 + i) * 5);
                c.drawOval(0, -dp(3), dp(26) * (1 - k * 0.5f), dp(3), p);
                c.rotate(-120 * (up ? -dir : dir));
                c.drawOval(0, -dp(3), dp(26) * (1 - k * 0.5f), dp(3), p);
                c.restore();
            }
            c.restore();
        }
        c.restore();
    }

    private void fluff(Canvas c, float w, float h, float t, int a) {
        for (int i = 0; i < 18; i++) {
            float[] q = pts[i];
            float y = h - ((q[1] + t * 0.05f * q[2]) % 1f) * (h + dp(20));
            float x = q[0] * w + (float) Math.sin(t * 0.7f + q[3]) * dp(18);
            glow.setColor(0xFFFFFFFF);
            glow.setAlpha((int) (a * 0.55f));
            c.drawCircle(x, y, dp(4 + q[2] * 6), glow);
        }
    }

    private void sparkles(Canvas c, float w, float h, float t, int a, int color) {
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 22; i++) {
            float[] q = pts[i];
            float k = (float) Math.max(0, Math.sin(t * (1.2f + q[2]) + q[3]));
            float r = dp(3 + q[2] * 6) * k;
            if (r < 0.5f) {
                continue;
            }
            float x = q[0] * w, y = q[1] * h;
            p.setColor(color);
            p.setAlpha((int) (a * k));
            path.reset();
            path.moveTo(x, y - r);
            path.quadTo(x, y, x + r, y);
            path.quadTo(x, y, x, y + r);
            path.quadTo(x, y, x - r, y);
            path.quadTo(x, y, x, y - r);
            c.drawPath(path, p);
        }
    }

    private void neon(Canvas c, float w, float h, float t, int a) {
        int[] cols = {0xFFB34DFF, 0xFF4DD2FF, 0xFFFF4DB8};
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 6; i++) {
            float[] q = pts[i];
            float pos = ((t * 0.25f * (0.6f + q[2])) + q[0]) % 1.4f - 0.2f;
            float y = q[1] * h;
            float x = pos * (w + dp(120)) - dp(60);
            int col = cols[i % 3];
            glow.setStyle(Paint.Style.STROKE);
            glow.setStrokeWidth(dp(6));
            glow.setColor(col);
            glow.setAlpha((int) (a * 0.7f));
            c.drawLine(x, y, x + dp(70), y - dp(28), glow);
            p.setStrokeWidth(dp(2));
            p.setColor(0xFFFFFFFF);
            p.setAlpha(a);
            c.drawLine(x, y, x + dp(70), y - dp(28), p);
        }
        glow.setStyle(Paint.Style.FILL);
    }

    private void drops(Canvas c, float w, float h, float t, int a) {
        for (int i = 0; i < 8; i++) {
            float[] q = pts[i];
            float period = 2.4f + q[2] * 1.5f;
            float ph = ((t + q[3]) % period) / period;
            float x = q[0] * w;
            float yEnd = h * (0.55f + q[1] * 0.4f);
            if (ph < 0.6f) {
                float y = yEnd * (ph / 0.6f);
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFFE6F4FF);
                p.setAlpha((int) (a * 0.85f));
                path.reset();
                path.moveTo(x, y - dp(9));
                path.quadTo(x + dp(5), y, x, y + dp(4));
                path.quadTo(x - dp(5), y, x, y - dp(9));
                c.drawPath(path, p);
            } else {
                float k = (ph - 0.6f) / 0.4f;
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(1.6f));
                p.setColor(0xFFFFFFFF);
                p.setAlpha((int) (a * (1 - k) * 0.8f));
                c.drawOval(x - dp(28) * k, yEnd - dp(8) * k, x + dp(28) * k, yEnd + dp(8) * k, p);
            }
        }
    }

    private void gloss(Canvas c, float w, float h, float t, int a) {
        float ph = (t % 3.2f) / 3.2f;
        float x = -w * 0.6f + ph * w * 2.2f;
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(x, 0, x + w * 0.35f, h, new int[]{0x00FFFFFF, 0x55FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
        p.setAlpha(a);
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
    }

    private void stars(Canvas c, float w, float h, float t, int a) {
        p.setStyle(Paint.Style.FILL);
        for (float[] q : pts) {
            float k = 0.35f + 0.65f * (float) Math.abs(Math.sin(t * (0.6f + q[2]) + q[3]));
            p.setColor(0xFFFFFFFF);
            p.setAlpha((int) (a * k));
            c.drawCircle(q[0] * w, q[1] * h, dp(0.8f + q[4] * 1.6f), p);
        }
        float ph = (t % 4.5f) / 4.5f;
        if (ph < 0.25f) {
            float k = ph / 0.25f;
            float sx = w * (0.9f - k * 0.8f), sy = h * (0.08f + k * 0.4f);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2));
            p.setShader(new LinearGradient(sx, sy, sx + dp(60), sy - dp(30), 0xFFFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            p.setAlpha((int) (a * (1 - k)));
            c.drawLine(sx, sy, sx + dp(60), sy - dp(30), p);
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
        }
    }

    private void bubbles(Canvas c, float w, float h, float t, int a) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(1.5f));
        for (int i = 0; i < 14; i++) {
            float[] q = pts[i];
            float y = h - ((q[1] + t * 0.06f * q[2]) % 1f) * (h + dp(30));
            float x = q[0] * w + (float) Math.sin(t + q[3]) * dp(10);
            p.setColor(0xFFFFFFFF);
            p.setAlpha((int) (a * 0.45f));
            c.drawCircle(x, y, dp(5 + q[2] * 9), p);
        }
    }
}
