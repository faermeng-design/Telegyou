package org.telegram.messenger;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** Reusable static M3 streak pill for chat-list rows. */
public final class TelegyouStreakPill {
    private static final android.graphics.Typeface LABEL_TYPEFACE = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD);
    private static final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint planePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path plane = new Path();
    private static final RectF rect = new RectF();

    static {
        plane.moveTo(39, 11);
        plane.lineTo(9, 23.5f);
        plane.lineTo(21, 27.5f);
        plane.lineTo(25, 39);
        plane.close();
    }

    private TelegyouStreakPill() {}

    /** Compatibility with the legacy 074 patch; the final 089 module uses draw(). */
    public static Path path() {
        return plane;
    }

    public static Paint paint() {
        return planePaint;
    }

    public static void draw(Canvas canvas, float x, float y, int days, int accent, float density) {
        if (days <= 0) return;
        float h = 18f * density;
        float icon = 11f * density;
        float textSize = 10.5f * density;
        String value = String.valueOf(days);

        textPaint.setTextSize(textSize);
        textPaint.setTypeface(LABEL_TYPEFACE);
        float width = 8f * density + icon + 4f * density + textPaint.measureText(value) + 7f * density;
        rect.set(x, y, x + width, y + h);
        bg.setColor((accent & 0x00FFFFFF) | 0x22000000);
        bg.setStyle(Paint.Style.FILL);
        canvas.drawRoundRect(rect, h / 2f, h / 2f, bg);

        canvas.save();
        canvas.translate(x + 5f * density, y + 3.5f * density);
        canvas.scale(icon / 48f, icon / 48f);
        planePaint.setColor(accent);
        planePaint.setStyle(Paint.Style.FILL);
        canvas.drawPath(plane, planePaint);
        planePaint.setStyle(Paint.Style.STROKE);
        planePaint.setStrokeWidth(3.5f);
        canvas.drawPath(plane, planePaint);
        canvas.restore();

        textPaint.setColor(accent);
        canvas.drawText(value, x + 5f * density + icon + 4f * density,
                y + h / 2f - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint);
    }
}
