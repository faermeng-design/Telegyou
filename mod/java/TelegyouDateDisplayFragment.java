package org.telegram.ui;

import android.content.Context;
import android.widget.LinearLayout;

import org.telegram.messenger.TelegyouDateDisplay;
import org.telegram.messenger.TelegyouLang;

/** Choose which profile types show a date under the name. */
public class TelegyouDateDisplayFragment extends TelegyouPage {

    @Override
    protected String pageTitle() {
        return TelegyouLang.t("Показатель даты");
    }

    @Override
    protected void build(Context c, LinearLayout list) {
        list.addView(TelegyouUi.section(c, TelegyouLang.t("Где показывать дату")));
        LinearLayout card = TelegyouUi.card(c);
        card.addView(new TelegyouUi.SwitchRow(c,
                TelegyouLang.t("Каналы и Telegram-каналы"),
                TelegyouLang.t("Подписался (дата)"),
                TelegyouDateDisplay.showChannels(),
                value -> TelegyouDateDisplay.setShowChannels(value)));
        card.addView(TelegyouUi.divider(c));
        card.addView(new TelegyouUi.SwitchRow(c,
                TelegyouLang.t("Общие чаты"),
                TelegyouLang.t("Зашёл (дата)"),
                TelegyouDateDisplay.showGroups(),
                value -> TelegyouDateDisplay.setShowGroups(value)));
        card.addView(TelegyouUi.divider(c));
        card.addView(new TelegyouUi.SwitchRow(c,
                TelegyouLang.t("Личные сообщения"),
                TelegyouLang.t("Начало переписки (дата)"),
                TelegyouDateDisplay.showPrivate(),
                value -> TelegyouDateDisplay.setShowPrivate(value)));
        list.addView(card);
        list.addView(TelegyouUi.note(c,
                TelegyouLang.t("Каждый переключатель настраивается отдельно. Выключи все три, чтобы не показывать дату нигде.")));
    }
}
