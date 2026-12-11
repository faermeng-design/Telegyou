package org.telegram.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.TelegyouLang;
import org.telegram.messenger.TelegyouQuests;
import org.telegram.ui.ActionBar.Theme;

/**
 * Telegyou: окошко «Выполнен квест» снизу экрана в стиле Material 3
 * (скруглённая тональная карточка, иконка-медаль, справа нарисована награда).
 */
public class TelegyouQuestToast {

    private static View current;

    private static int dp(float v) {
        return AndroidUtilities.dp(v);
    }

    private static int accent() {
        try {
            return org.telegram.messenger.TelegyouTheme.accent();
        } catch (Throwable t) {
            return 0xFF7C6CF2;
        }
    }

    private static int mix(int a, int b, float k) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return 0xFF000000
                | ((int) (ar + (br - ar) * k) << 16)
                | ((int) (ag + (bg - ag) * k) << 8)
                | (int) (ab + (bb - ab) * k);
    }

    public static void show(String questTitle, TelegyouQuests.Reward reward) {
        String detail = reward == null || reward.label == null ? "" : reward.label;
        TelegyouTyping.showAchievement(questTitle, detail);
    }

    /** Значок для шапки профиля: кубок (уважает цвет иконок шапки). */
    public static Drawable profileIcon() {
        return new CupDrawable();
    }

    private static class CupDrawable extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        CupDrawable() {
            p.setColor(0xFFFFFFFF);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2));
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        public void draw(Canvas canvas) {
            android.graphics.Rect b = getBounds();
            float s = Math.min(b.width(), b.height()) / 24f;
            float ox = b.centerX() - 12 * s, oy = b.centerY() - 12 * s;
            path.rewind();
            // чаша
            path.moveTo(ox + 7 * s, oy + 4 * s);
            path.lineTo(ox + 17 * s, oy + 4 * s);
            path.lineTo(ox + 17 * s, oy + 9 * s);
            path.cubicTo(ox + 17 * s, oy + 12.5f * s, ox + 14.8f * s, oy + 14.5f * s, ox + 12 * s, oy + 14.5f * s);
            path.cubicTo(ox + 9.2f * s, oy + 14.5f * s, ox + 7 * s, oy + 12.5f * s, ox + 7 * s, oy + 9 * s);
            path.close();
            // ручки
            path.moveTo(ox + 7 * s, oy + 6 * s);
            path.lineTo(ox + 4.5f * s, oy + 6 * s);
            path.cubicTo(ox + 4.5f * s, oy + 9.5f * s, ox + 6 * s, oy + 10.5f * s, ox + 7.4f * s, oy + 10.6f * s);
            path.moveTo(ox + 17 * s, oy + 6 * s);
            path.lineTo(ox + 19.5f * s, oy + 6 * s);
            path.cubicTo(ox + 19.5f * s, oy + 9.5f * s, ox + 18 * s, oy + 10.5f * s, ox + 16.6f * s, oy + 10.6f * s);
            // ножка и подставка
            path.moveTo(ox + 12 * s, oy + 14.5f * s);
            path.lineTo(ox + 12 * s, oy + 18 * s);
            path.moveTo(ox + 8.5f * s, oy + 20 * s);
            path.lineTo(ox + 15.5f * s, oy + 20 * s);
            canvas.drawPath(path, p);
        }

        @Override
        public void setAlpha(int alpha) {
            p.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
            p.setColorFilter(cf);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }

        @Override
        public int getIntrinsicWidth() {
            return dp(24);
        }

        @Override
        public int getIntrinsicHeight() {
            return dp(24);
        }
    }

    /** Медаль: тональный круг, внутри звезда. */
    private static class MedalDrawable extends Drawable {
        private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path star = new Path();

        MedalDrawable(int bgColor, int fgColor) {
            bg.setColor(bgColor);
            fg.setColor(fgColor);
        }

        @Override
        public void draw(Canvas canvas) {
            android.graphics.Rect b = getBounds();
            float cx = b.exactCenterX(), cy = b.exactCenterY();
            float r = Math.min(b.width(), b.height()) / 2f;
            canvas.drawCircle(cx, cy, r, bg);
            star.rewind();
            float ro = r * 0.52f, ri = ro * 0.45f;
            for (int i = 0; i < 10; i++) {
                double ang = -Math.PI / 2 + i * Math.PI / 5;
                float rr = (i % 2 == 0) ? ro : ri;
                float x = cx + (float) Math.cos(ang) * rr;
                float y = cy + (float) Math.sin(ang) * rr;
                if (i == 0) {
                    star.moveTo(x, y);
                } else {
                    star.lineTo(x, y);
                }
            }
            star.close();
            canvas.drawPath(star, fg);
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /** Рисунок награды: цвет ника — кружок цвета, остальное — значок награды в круге. */
    private static class RewardDrawable extends Drawable {
        private final TelegyouQuests.Reward r;
        private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        RewardDrawable(TelegyouQuests.Reward r, int tonal) {
            this.r = r;
            bg.setColor(tonal);
            tp.setTextAlign(Paint.Align.CENTER);
        }

        @Override
        public void draw(Canvas canvas) {
            android.graphics.Rect b = getBounds();
            float cx = b.exactCenterX(), cy = b.exactCenterY();
            float rad = Math.min(b.width(), b.height()) / 2f;
            if (r.type == TelegyouQuests.TYPE_COLOR) {
                int col = 0xFF888888;
                try {
                    col = android.graphics.Color.parseColor(r.value);
                } catch (Throwable ignored) {
                }
                canvas.drawCircle(cx, cy, rad, bg);
                Paint cp = new Paint(Paint.ANTI_ALIAS_FLAG);
                cp.setColor(col);
                canvas.drawCircle(cx, cy, rad * 0.62f, cp);
                return;
            }
            rect.set(b);
            canvas.drawRoundRect(rect, rad * 0.6f, rad * 0.6f, bg);
            String icon = r.icon != null && r.icon.length() > 0 ? r.icon : "\u2b50";
            tp.setTextSize(rad * 1.1f);
            Paint.FontMetrics fm = tp.getFontMetrics();
            canvas.drawText(icon, cx, cy - (fm.ascent + fm.descent) / 2f, tp);
        }

        @Override
        public void setAlpha(int alpha) {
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
