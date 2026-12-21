package org.telegram.ui;

import android.animation.StateListAnimator;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import androidx.core.graphics.ColorUtils;
import org.telegram.messenger.TelegyouExpressive;
import org.telegram.ui.ActionBar.Theme;

public final class TelegyouMotion {
    private static final int[] DOWN = {android.R.attr.state_pressed};
    private static final int[] REST = {};
    private static int tint(float amount) {
        boolean dark = Theme.isCurrentThemeDark();
        return ColorUtils.blendARGB(TelegyouExpressive.surfaceContainerLow(dark),
                TelegyouExpressive.m3Accent(dark), amount);
    }
    static GradientDrawable panel(int radius) {
        return TelegyouUi.round(tint(radius == 28 ? .17f : .055f), radius);
    }
    // Use drawable state so scrolling, cancellation and keyboard presses all reset.
    public static final class Shape extends GradientDrawable {
        private float fraction;
        private final int color;
        private View icon;
        Shape(int color, View owner) {
            this.color = color;
            icon = findIcon(owner);
            update(0);
        }
        private static View findIcon(View v) {
            if (v instanceof TelegyouUi.Icon || v instanceof android.widget.ImageView) return v;
            if (v instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) v;
                for (int i = 0; i < group.getChildCount(); i++) {
                    View child = group.getChildAt(i);
                    if (child.isClickable()) continue;
                    View found = findIcon(child);
                    if (found != null) return found;
                }
            }
            return null;
        }
        private void update(float f) {
            fraction = f;
            if (icon != null) {
                icon.setRotation(-11f * f);
                icon.setScaleX(1f + .12f * f);
                icon.setScaleY(1f + .12f * f);
            }
            setCornerRadius(TelegyouUi.dp(24 - 12 * f));
            setColor(ColorUtils.setAlphaComponent(color, Math.round(45 * f)));
        }
        private android.animation.ValueAnimator transition(float target) {
            android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(0, 1);
            a.setDuration(target == 0 ? 260 : 110);
            a.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationStart(android.animation.Animator animation) {
                    a.setFloatValues(fraction, target);
                }
            });
            a.addUpdateListener(frame -> update((Float) frame.getAnimatedValue()));
            return a;
        }
    }
    static void style(View v) {
        if (!TelegyouExpressive.design()) return;
        visit(v, TelegyouExpressive.m3Accent(Theme.isCurrentThemeDark()));
    }
    private static void visit(View v, int accent) {
        if (v.isClickable() && v.getForeground() == null && v.getStateListAnimator() == null
                && !(v instanceof android.widget.EditText) && !(v instanceof android.widget.SeekBar)) {
            Shape shape = new Shape(accent, v);
            v.setForeground(shape);
            StateListAnimator states = new StateListAnimator();
            states.addState(DOWN, shape.transition(1));
            states.addState(REST, shape.transition(0));
            v.setStateListAnimator(states);
        }
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)v;
            for (int i = 0; i < group.getChildCount(); i++) visit(group.getChildAt(i), accent);
        }
    }
}
