package org.telegram.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.TelegyouLang;
import org.telegram.messenger.TelegyouTheme;

/** Telegyou: меню плагинов exteraGram. */
public class TelegyouPluginsFragment extends TelegyouPage {

    @Override public boolean onFragmentCreate() {
        return org.telegram.messenger.TelegyouPluginOpen.available() && super.onFragmentCreate();
    }
    private boolean betaShown;

    @Override
    public void onResume() {
        super.onResume();
        if (!betaShown) {
            betaShown = true;
            TelegyouNotice.pluginsBeta(this);
        }
    }

    @Override
    protected String pageTitle() {
        return TelegyouLang.t("Плагины");
    }

    @Override
    protected void build(final Context c, LinearLayout list) {
        LinearLayout card = TelegyouUi.card(c);
        card.addView(new TelegyouUi.SwitchRow(c, TelegyouLang.t("Поддержка плагинов"),
                TelegyouLang.t("Файлы .plugin, .py, .elyx, .eaf открываются установкой"),
                true, new TelegyouUi.OnBool() {
            @Override
            public void on(boolean v) {
            }
        }));
        list.addView(card);

        list.addView(TelegyouUi.section(c, TelegyouLang.t("Что поддерживается")));
        LinearLayout c2 = TelegyouUi.card(c);

        // каждое расширение со своей иконкой
        c2.addView(pluginRow(c, ".plugin", TelegyouUi.PLUGIN, TelegyouLang.t("Файл плагина exteraGram"),
                TelegyouLang.t("Неоднородный пакет плагина")));
        c2.addView(TelegyouUi.divider(c));
        c2.addView(pluginRow(c, ".elyx", TelegyouUi.ELYX, TelegyouLang.t("Расширение плагина"),
                TelegyouLang.t("Дополнение к плагину")));
        c2.addView(TelegyouUi.divider(c));
        c2.addView(pluginRow(c, ".eaf", TelegyouUi.EAF, TelegyouLang.t("Архив плагина"),
                TelegyouLang.t("Архив с плагинами")));
        list.addView(c2);

        list.addView(TelegyouUi.note(c, TelegyouLang.t("Плагины — функция exteraGram (exteraSquad). Для установки нужна версия «Telegyou + плагины». Файлы плагинов в чате открываются установкой и имеют специальный значок по расширению.")));
    }

    private LinearLayout pluginRow(Context c, String ext, String iconPath, String title, String sub) {
        LinearLayout r = new LinearLayout(c);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(android.view.Gravity.CENTER_VERTICAL);
        r.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(14), TelegyouUi.dp(18), TelegyouUi.dp(14));
        TelegyouUi.Icon ic = new TelegyouUi.Icon(c, iconPath, TelegyouTheme.accent());
        r.addView(ic, new LinearLayout.LayoutParams(TelegyouUi.dp(28), TelegyouUi.dp(28)));
        LinearLayout mid = new LinearLayout(c);
        mid.setOrientation(LinearLayout.VERTICAL);
        TextView extv = TelegyouUi.text(c, ext, 16, Color.WHITE, true);
        mid.addView(extv);
        TextView subv = TelegyouUi.text(c, sub, 13, 0x99FFFFFF, false);
        mid.addView(subv);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        mlp.leftMargin = TelegyouUi.dp(12);
        r.addView(mid, mlp);
        TelegyouUi.press(r);
        return r;
    }
}
