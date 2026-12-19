package org.telegram.messenger;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

import androidx.core.graphics.PathParser;

/** Small SVG-path mark used in deleted-message timestamps; no emoji glyphs or fonts. */
public final class TelegyouMarkDrawable extends Drawable {
    private static final String[][] ICON_PATHS = {
            {"M4 7h16", "M10 11v6", "M14 11v6", "M5 7l1 14h12l1-14", "M9 7V4h6v3", "M3 7h18"},
            {"M6 6l12 12", "M18 6L6 18"},
            {"M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18", "M8 10h.01", "M16 10h.01", "M8 15c1.2 1.3 2.5 2 4 2s2.8-.7 4-2"},
            {"M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18", "M5.6 5.6l12.8 12.8"},
            {"M7 3h10l4 4v10l-4 4H7l-4-4V7z"},
            {"M12 3L2.8 20h18.4L12 3z", "M12 9v5", "M12 17h.01"}
    };

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path[] paths;
    private final float size;

    public TelegyouMarkDrawable(int index, int color, float size) {
        this.size = size;
        int icon = Math.max(0, Math.min(ICON_PATHS.length - 1, index));
        paths = new Path[ICON_PATHS[icon].length];
        for (int i = 0; i < paths.length; i++) {
            paths[i] = PathParser.createPathFromPathData(ICON_PATHS[icon][i]);
        }
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.8f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    @Override
    public void draw(Canvas canvas) {
        android.graphics.Rect b = getBounds();
        if (b.isEmpty()) return;
        int save = canvas.save();
        canvas.translate(b.left, b.top);
        canvas.scale(b.width() / 24f, b.height() / 24f);
        for (Path path : paths) canvas.drawPath(path, paint);
        canvas.restoreToCount(save);
    }

    @Override
    public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
    @Override
    public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
    @Override
    public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    @Override
    public int getIntrinsicWidth() { return Math.round(size); }
    @Override
    public int getIntrinsicHeight() { return Math.round(size); }
}
