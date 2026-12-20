package org.telegram.ui;

import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.TelegyouLang;
import org.telegram.messenger.TelegyouExpressive;
import org.telegram.messenger.TelegyouTheme;
import org.telegram.ui.ActionBar.BaseFragment;

/** Telegyou: всплывающие сообщения в стиле страниц мода (тёмная карточка M3, значок, кнопка). */
public class TelegyouNotice {

    private static final String PUZZLE = "M20.5,11H19V7c0,-1.1 -0.9,-2 -2,-2h-4V3.5C13,2.12 11.88,1 10.5,1S8,2.12 8,3.5V5H4c-1.1,0 -1.99,0.9 -1.99,2v3.8H3.5c1.49,0 2.7,1.21 2.7,2.7s-1.21,2.7 -2.7,2.7H2V20c0,1.1 0.9,2 2,2h3.8v-1.5c0,-1.49 1.21,-2.7 2.7,-2.7 1.49,0 2.7,1.21 2.7,2.7V22H17c1.1,0 2,-0.9 2,-2v-4h1.5c1.38,0 2.5,-1.12 2.5,-2.5S21.88,11 20.5,11z";

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("telegyou_plugins", Context.MODE_PRIVATE);
    }

    /** При входе в «Плагины»: предупреждение о тестовой функции. */
    public static void pluginsBeta(BaseFragment f) {
        try {
            if (f == null || f.getParentActivity() == null || prefs().getBoolean("beta_hide", false)) {
                return;
            }
            show(f, PUZZLE, TelegyouLang.t("Тестовая функция"),
                    TelegyouLang.t("Плагины в Telegyou это тестовая функция, на данный момент могут быть ошибки в работе плагинов и их совместимости с этим модом."),
                    TelegyouLang.t("Больше не показывать"), new Runnable() {
                        @Override
                        public void run() {
                            prefs().edit().putBoolean("beta_hide", true).apply();
                        }
                    });
        } catch (Throwable ignored) {
        }
    }

    public static void show(BaseFragment f, String iconPath, String title, String text, String secondary, final Runnable onSecondary) {
        Context c = f.getParentActivity();
        final Dialog d = new Dialog(c);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(24), AndroidUtilities.dp(24), AndroidUtilities.dp(18));
        boolean m3 = TelegyouExpressive.design();
        boolean dark = org.telegram.ui.ActionBar.Theme.isCurrentThemeDark();
        GradientDrawable bg;
        if (m3) {
            bg = new GradientDrawable();
            bg.setColor(TelegyouExpressive.surfaceContainerHigh(dark));
            bg.setStroke(Math.max(1, AndroidUtilities.dp(1)), TelegyouExpressive.outlineVariant(dark));
        } else {
            bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{TelegyouUi.mix(0xFF1C1B22, TelegyouTheme.accent(), 0.22f), 0xFF17161C});
            bg.setStroke(Math.max(1, AndroidUtilities.dp(1)), 0x22FFFFFF);
        }
        bg.setCornerRadius(AndroidUtilities.dp(28));
        card.setBackground(bg);
        if (m3) card.setElevation(AndroidUtilities.dp(3));

        View icon = TelegyouUi.iconBox(c, iconPath, 56);
        card.addView(icon);

        TextView t = TelegyouUi.text(c, title, 20, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tp = TelegyouUi.matchWrap();
        tp.topMargin = AndroidUtilities.dp(16);
        card.addView(t, tp);

        TextView m = TelegyouUi.text(c, text, 15, 0xCCFFFFFF, false);
        m.setGravity(Gravity.CENTER);
        m.setLineSpacing(AndroidUtilities.dp(2), 1f);
        LinearLayout.LayoutParams mp = TelegyouUi.matchWrap();
        mp.topMargin = AndroidUtilities.dp(10);
        card.addView(m, mp);

        TextView ok = TelegyouUi.textRaw(c, TelegyouLang.t("Понятно"), 16, TelegyouUi.onAccentColor(), true);
        ok.setGravity(Gravity.CENTER);
        ok.setPadding(0, AndroidUtilities.dp(13), 0, AndroidUtilities.dp(13));
        ok.setBackground(TelegyouUi.accentGrad(24));
        ok.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
            }
        });
        TelegyouUi.press(ok);
        LinearLayout.LayoutParams op = TelegyouUi.matchWrap();
        op.topMargin = AndroidUtilities.dp(22);
        card.addView(ok, op);

        if (secondary != null) {
            TextView no = TelegyouUi.text(c, secondary, 14, 0xB3FFFFFF, true);
            no.setGravity(Gravity.CENTER);
            no.setPadding(0, AndroidUtilities.dp(12), 0, AndroidUtilities.dp(6));
            no.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (onSecondary != null) {
                        onSecondary.run();
                    }
                    d.dismiss();
                }
            });
            LinearLayout.LayoutParams np = TelegyouUi.matchWrap();
            np.topMargin = AndroidUtilities.dp(4);
            card.addView(no, np);
        }

        d.setContentView(card);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setDimAmount(0.55f);
        }
        f.showDialog(d);
        if (w != null) {
            w.setLayout(Math.min(AndroidUtilities.displaySize.x - AndroidUtilities.dp(48), AndroidUtilities.dp(380)), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        card.setScaleX(0.9f);
        card.setScaleY(0.9f);
        card.setAlpha(0f);
        card.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(320)
                .setInterpolator(new android.view.animation.OvershootInterpolator(1.2f)).start();
    }
}
