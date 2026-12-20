package org.telegram.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.TelegyouColors;
import org.telegram.messenger.TelegyouExpressive;
import org.telegram.messenger.TelegyouLang;
import org.telegram.messenger.TelegyouTheme;

/** Telegyou: разделы «свои цвета» на странице «Внешний вид». */
public class TelegyouColorsUi {

    private static View dot(Context c, final int group, final int color, boolean sel, final Runnable after) {
        FrameLayout f = new FrameLayout(c);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        boolean m3 = TelegyouExpressive.design();
        boolean dark = org.telegram.ui.ActionBar.Theme.isCurrentThemeDark();
        boolean lightSwatch = color != 0 && 0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color) > 150;
        g.setColor(color == 0
                ? (m3 ? TelegyouExpressive.surfaceContainerHigh(dark) : 0x22FFFFFF)
                : color);
        int outline = m3 ? TelegyouExpressive.outlineVariant(dark) : 0x55FFFFFF;
        int selectedOutline = color == 0 && m3 ? outline : (lightSwatch ? Color.BLACK : Color.WHITE);
        g.setStroke(TelegyouUi.dp(sel ? 3 : 1), sel ? selectedOutline : outline);
        f.setBackground(g);
        if (color == 0) {
            TextView t = TelegyouUi.text(c, "Авто", 11, Color.WHITE, true);
            f.addView(t, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        } else if (sel) {
            boolean lt = 0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color) > 150;
            f.addView(new TelegyouUi.Icon(c, TelegyouUi.CHECK, lt ? Color.BLACK : Color.WHITE, false),
                    new FrameLayout.LayoutParams(TelegyouUi.dp(22), TelegyouUi.dp(22), Gravity.CENTER));
        }
        f.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TelegyouUi.tick(v);
                TelegyouColors.set(group, color);
                after.run();
            }
        });
        TelegyouUi.press(f);
        return f;
    }

    public static void add(Context c, LinearLayout list, final Runnable after) {
        list.addView(TelegyouUi.note(c, TelegyouLang.t("Ниже — свои цвета для всего Telegram. «Авто» возвращает цвет темы.")));
        for (int group = 0; group < TelegyouColors.TITLES.length; group++) {
            list.addView(TelegyouUi.section(c, TelegyouLang.t(TelegyouColors.TITLES[group])));
            LinearLayout card = TelegyouUi.card(c);
            final HorizontalScrollView hs = new HorizontalScrollView(c);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout row = new LinearLayout(c);
            row.setPadding(TelegyouUi.dp(10), TelegyouUi.dp(12), TelegyouUi.dp(10), TelegyouUi.dp(12));
            final int current = TelegyouColors.get(group);
            int[] pal = TelegyouColors.palette(group);
            int selected = 0;
            for (int i = -1; i < pal.length; i++) {
                int color = i < 0 ? 0 : pal[i];
                if (color == current) {
                    selected = i + 1;
                }
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(TelegyouUi.dp(46), TelegyouUi.dp(46));
                p.leftMargin = TelegyouUi.dp(5);
                p.rightMargin = TelegyouUi.dp(5);
                row.addView(dot(c, group, color, color == current, after), p);
            }
            hs.addView(row);
            final int scrollTo = Math.max(0, TelegyouUi.dp(56) * (selected - 2));
            hs.post(new Runnable() {
                @Override
                public void run() {
                    hs.scrollTo(scrollTo, 0);
                }
            });
            card.addView(hs, TelegyouUi.matchWrap());
            list.addView(card);
        }
        LinearLayout reset = TelegyouUi.card(c);
        reset.addView(TelegyouUi.arrowRow(c, TelegyouLang.t("Сбросить все свои цвета"), "", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                TelegyouColors.reset();
                after.run();
            }
        }), TelegyouUi.matchWrap());
        LinearLayout.LayoutParams rp = (LinearLayout.LayoutParams) reset.getLayoutParams();
        rp.topMargin = TelegyouUi.dp(22);
        list.addView(reset);
    }
}
