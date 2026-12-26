package org.telegram.ui;

import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.TextView;
import org.telegram.ui.ActionBar.Theme;
import static org.telegram.messenger.AndroidUtilities.dp;

/** Shared by both profile modes and the server-backed collection screens. */
public final class TelegyouPalette {
    private TelegyouPalette() {}
    private static int color(int light, int dark) {
        return Theme.isCurrentThemeDark() ? dark : light;
    }
    public static int background() { return color(0xfffcf9fe, 0xff151218); }
    public static int surface() { return color(0xfff3edf7, 0xff1f1b25); }
    public static int high() { return color(0xffece4f2, 0xff26202e); }
    public static int track() { return color(0xffe5dceb, 0xff2f283a); }
    public static int primary() { return color(0xff6d5a88, 0xffd4c1ef); }
    public static int onPrimary() { return color(0xffffffff, 0xff2b1f3d); }
    public static int tonal() { return color(0xffebe1f7, 0xff433756); }
    public static int onTonal() { return color(0xff2f2242, 0xfff2eafc); }
    public static int ink() { return color(0xff3a3342, 0xffe8e1ee); }
    public static int muted() { return color(0xff6f667a, 0xffa99fb5); }
    public static int outline() { return color(0xffe2d8ea, 0xff3a3246); }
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
