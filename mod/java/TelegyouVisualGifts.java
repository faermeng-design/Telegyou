package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import org.telegram.messenger.ApplicationLoader;

/** Local-only visual profile decoration. It is never uploaded to Telegram. */
public final class TelegyouVisualGifts {
    private static final String PREFS = "telegyou_visual_gifts";
    private static final Paint PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF RECT = new RectF();

    private TelegyouVisualGifts() {}

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static void save(String title, String description, String placement) {
        prefs().edit().putString("title", title).putString("description", description)
                .putString("placement", placement).apply();
    }

    public static void clear() {
        prefs().edit().clear().apply();
    }

    public static String title() { return prefs().getString("title", ""); }
    public static String description() { return prefs().getString("description", ""); }
    public static String placement() { return prefs().getString("placement", "name"); }
    public static boolean enabled() { return title().length() > 0; }

    public static String profileLabel() {
        if (!enabled() || !"name".equals(placement())) return "";
        String d = description();
        return d.length() == 0 ? title() : title() + " · " + d;
    }

    public static void drawAvatar(Canvas canvas, int width, int height) {
        if (!enabled() || !"avatar".equals(placement()) || width <= 0 || height <= 0) return;
        float inset = Math.max(2f, Math.min(width, height) * .035f);
        RECT.set(inset, inset, width - inset, height - inset);
        PAINT.setStyle(Paint.Style.STROKE);
        PAINT.setStrokeWidth(Math.max(2f, Math.min(width, height) * .035f));
        PAINT.setColor(0xFFFFC857);
        canvas.drawRoundRect(RECT, Math.min(width, height) * .48f, Math.min(width, height) * .48f, PAINT);
    }
}
