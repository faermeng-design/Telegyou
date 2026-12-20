package org.telegram.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.widget.SeekBar;
import org.telegram.messenger.TelegyouExpressive;

/** Keep SeekBar touch, keyboard, accessibility and progress handling. */
public final class TelegyouSlider extends SeekBar {
    public TelegyouSlider(Context context) {
        super(context);
        setMinimumHeight(org.telegram.messenger.AndroidUtilities.dp(48));
    }

    @Override
    protected synchronized void onDraw(Canvas canvas) {
        int min = android.os.Build.VERSION.SDK_INT >= 26 ? getMin() : 0;
        int range = getMax() - min;
        if (range > 0 && TelegyouExpressive.design()) {
            float left = getPaddingLeft(), right = getWidth() - getPaddingRight();
            float x = left + (right - left) * (getProgress() - min) / range;
            int save = canvas.save();
            if (getLayoutDirection() == LAYOUT_DIRECTION_RTL) canvas.scale(-1f, 1f, (left + right) / 2f, 0f);
            boolean drawn = TelegyouExpressive.drawM3Slider(canvas, left, right, getHeight() * .5f, x, isPressed());
            canvas.restoreToCount(save);
            if (drawn) return;
        }
        super.onDraw(canvas);
    }
}
