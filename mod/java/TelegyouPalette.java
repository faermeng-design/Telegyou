package org.telegram.ui;

import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import androidx.core.graphics.ColorUtils;
import org.telegram.messenger.TelegyouExpressive;
import android.widget.TextView;
import org.telegram.ui.ActionBar.Theme;
import static org.telegram.messenger.AndroidUtilities.dp;

/** Shared by both profile modes and the server-backed collection screens. */
public final class TelegyouPalette {
    private TelegyouPalette() {}
    private static int color(int light, int dark) {
        return Theme.isCurrentThemeDark() ? dark : light;
    }
    private static int tint(float weight) {
        return ColorUtils.blendARGB(background(), primary(), weight);
    }
    public static int background() { return Theme.getColor(Theme.key_windowBackgroundWhite); }
    public static int surface() { return tint(Theme.isCurrentThemeDark() ? .09f : .05f); }
    public static int high() { return tint(Theme.isCurrentThemeDark() ? .16f : .10f); }
    public static int track() { return tint(.21f); }
    public static int primary() { return TelegyouExpressive.m3Accent(Theme.isCurrentThemeDark()); }
    public static int onPrimary() { return TelegyouExpressive.onM3Accent(Theme.isCurrentThemeDark()); }
    public static int tonal() { return tint(Theme.isCurrentThemeDark() ? .26f : .16f); }
    public static int onTonal() { return ColorUtils.blendARGB(ink(),primary(),.22f); }
    public static int ink() { return Theme.getColor(Theme.key_windowBackgroundWhiteBlackText); }
    public static int muted() { return ColorUtils.blendARGB(ink(),background(),.27f); }
    public static int outline() { return tint(.25f); }
    public static int sage() { return color(0xffe3efe8, 0xff25332a); }
    public static int onSage() { return color(0xff4a6b57, 0xff9ec4ab); }
    public static int warning() { return color(0xfff6e4e4, 0xff362426); }
    public static int onWarning() { return color(0xff8c5353, 0xffd9a7a7); }

    public static GradientDrawable card(boolean first, boolean last, boolean selected) {
        float t = dp(first ? 24 : 10), b = dp(last ? 24 : 10);
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadii(new float[]{t,t,t,t,b,b,b,b});
        d.setColor(selected ? high() : surface());
        d.setStroke(dp(1), selected ? primary() : outline());
        return d;
    }

    static void pill(TextView label, boolean success) {
        label.setGravity(Gravity.CENTER);
        label.setTextAlignment(TextView.TEXT_ALIGNMENT_GRAVITY);
        label.setTextColor(success ? onSage() : onTonal());
        label.setBackground(Theme.createRoundRectDrawable(dp(24), success ? sage() : tonal()));
        label.setPadding(dp(10), dp(5), dp(10), dp(5));
    }
}
