package org.telegram.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.TelegyouLang;
import org.telegram.messenger.TelegyouStreak;
import org.telegram.messenger.TelegyouTheme;

import java.util.ArrayList;

/** Telegyou: список всех стриков. Нажатие — открыть экран конкретного стрика. */
public class TelegyouStreakListFragment extends TelegyouPage {

    @Override
    protected String pageTitle() {
        return TelegyouLang.t("Стрики");
    }

    @Override
    protected void build(Context c, LinearLayout list) {
        TelegyouTheme.touch();
        ArrayList<TelegyouStreak.Entry> entries = TelegyouStreak.all();
        if (entries.isEmpty()) {
            list.addView(TelegyouUi.note(c, TelegyouLang.t("Пока нет стриков. Начните общение — после 3 дней общего общения появится самолёт.")));
            list.addView(TelegyouUi.note(c, TelegyouLang.t("Стрик работает и с обычными пользователями Telegram: у собеседника самолёт не появится, но стрик ведётся у вас.")));
            return;
        }

        for (final TelegyouStreak.Entry e : entries) {
            final boolean active = TelegyouStreak.active(e);
            final boolean broken = e.brokenAt != 0;
            LinearLayout card = TelegyouUi.card(c);
            LinearLayout row = new LinearLayout(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(16), TelegyouUi.dp(18), TelegyouUi.dp(16));

            TelegyouUi.Icon plane = new TelegyouUi.Icon(c, TelegyouUi.SEND,
                    active ? TelegyouTheme.accent() : (broken ? 0xFFFF6B6B : 0x80FFFFFF));
            row.addView(plane, new LinearLayout.LayoutParams(TelegyouUi.dp(30), TelegyouUi.dp(30)));

            LinearLayout mid = new LinearLayout(c);
            mid.setOrientation(LinearLayout.VERTICAL);
            TextView name = TelegyouUi.text(c, e.name != null && e.name.length() > 0 ? e.name : "Чат", 17, Color.WHITE, true);
            mid.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            String sub;
            if (active) {
                long left = TelegyouStreak.deadlineMs() - System.currentTimeMillis();
                if (left < 0) left = 0;
                sub = TelegyouTheme.daysWord(e.days) + " · " + TelegyouLang.t("До конца дня: ") + TelegyouStreak.formatDuration(left) + " · " + TelegyouLang.t("обменяйтесь сообщениями");
            } else if (broken) {
                sub = TelegyouLang.t("Серия завершена: ") + TelegyouTheme.daysWord(e.days) + " · " + e.streakMsgs + " " + TelegyouLang.t("сообщений");
            } else if (e.days > 0) {
                sub = TelegyouLang.t("Серия начинается: ") + TelegyouTheme.daysWord(e.days) + " · " + TelegyouLang.t("напишите друг другу сегодня");
            } else {
                sub = TelegyouLang.t("Серия пока не началась · напишите друг другу несколько дней подряд");
            }
            mid.addView(TelegyouUi.text(c, sub, 14, 0x99FFFFFF, false));
            row.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TelegyouUi.Icon chev = new TelegyouUi.Icon(c, TelegyouUi.CHEV, 0x55FFFFFF);
            row.addView(chev, new LinearLayout.LayoutParams(TelegyouUi.dp(24), TelegyouUi.dp(24)));

            card.addView(row);
            TelegyouUi.press(card);
            card.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    TelegyouUi.tick(v);
                    presentFragment(new TelegyouStreakFragment(e.dialogId));
                }
            });
            list.addView(card);
            list.addView(TelegyouUi.divider(c));
        }

        list.addView(TelegyouUi.section(c, TelegyouLang.t("Настройки стриков")));
        LinearLayout card2 = TelegyouUi.card(c);
        card2.addView(new TelegyouUi.SwitchRow(c, TelegyouLang.t("Попуп за 2 часа"),
                TelegyouLang.t("Сообщение, когда стрик заканчивается"),
                TelegyouStreak.popupsEnabled(), new TelegyouUi.OnBool() {
            @Override
            public void on(boolean v) {
                TelegyouStreak.setPopupsEnabled(v);
            }
        }));
        list.addView(card2);

        list.addView(TelegyouUi.note(c, TelegyouLang.t("Стрик работает и с обычными пользователями Telegram: у собеседника самолёт не появится, но стрик ведётся у вас.")));
    }
}
