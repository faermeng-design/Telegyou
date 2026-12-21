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

    private boolean m3() {
        return org.telegram.messenger.TelegyouExpressive.design();
    }

    private int primaryTextColor() {
        return m3() ? org.telegram.messenger.TelegyouExpressive.onSurface(
                org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()) : Color.WHITE;
    }

    private int secondaryTextColor() {
        return m3() ? org.telegram.messenger.TelegyouExpressive.onSurfaceVariant(
                org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()) : 0x99FFFFFF;
    }

    private void styleSurface(View view) {
        if (!m3() || view == null) return;
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(org.telegram.messenger.TelegyouExpressive.surfaceContainerLow(
                org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()));
        bg.setCornerRadius(TelegyouUi.dp(24));
        view.setBackground(bg);
        view.setElevation(0f);
    }

    @Override
    protected void build(Context c, LinearLayout list) {
        TelegyouTheme.touch();
        ArrayList<TelegyouStreak.Entry> entries = TelegyouStreak.all();
        if (entries.isEmpty()) {
            list.addView(TelegyouUi.note(c, TelegyouLang.t("Пока нет стриков. Начните общение — после 3 дней общего общения появится самолёт.")));
        }

        if (!entries.isEmpty()) {
            int activeCount = 0;
            long best = 0;
            for (TelegyouStreak.Entry entry : entries) {
                if (TelegyouStreak.active(entry)) activeCount++;
                best = Math.max(best, Math.max(entry.days, entry.bestDays));
            }
            LinearLayout summary = TelegyouUi.card(c);
            summary.setBackground(TelegyouMotion.panel(28));
            summary.setPadding(TelegyouUi.dp(20), TelegyouUi.dp(16), TelegyouUi.dp(20), TelegyouUi.dp(16));
            summary.addView(TelegyouUi.text(c, TelegyouLang.t("Активные серии") + "  ·  " + activeCount, 22, primaryTextColor(), true));
            summary.addView(TelegyouUi.text(c, TelegyouLang.t("Личный рекорд") + "  ·  " + TelegyouTheme.daysWord((int)best), 15, secondaryTextColor(), false));
            list.addView(summary);
            list.addView(TelegyouUi.section(c, TelegyouLang.t("Диалоги")));
        }
        int animatedPlanes = 0;
        for (TelegyouStreak.Entry item : entries) {
            TelegyouStreak.checkBreak(item.dialogId);
            final TelegyouStreak.Entry e = TelegyouStreak.get(item.dialogId);
            if (e == null) continue;
            final boolean active = TelegyouStreak.active(e);
            final boolean broken = e.brokenAt != 0;
            LinearLayout card = TelegyouUi.card(c);
            styleSurface(card);
            LinearLayout row = new LinearLayout(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(16), TelegyouUi.dp(18), TelegyouUi.dp(16));

            TelegyouPlaneView plane = new TelegyouPlaneView(c);
            String visual = TelegyouStreak.visualState(e);
            plane.setStreakDays("ended".equals(visual) ? 0 : e.days);
            plane.setState(visual, active && animatedPlanes++ < 3);
            row.addView(plane, new LinearLayout.LayoutParams(TelegyouUi.dp(58), TelegyouUi.dp(58)));

            LinearLayout mid = new LinearLayout(c);
            mid.setOrientation(LinearLayout.VERTICAL);
            TextView name = TelegyouUi.text(c, e.name != null && e.name.length() > 0 ? e.name : "Чат", 17, primaryTextColor(), true);
            mid.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            String sub;
            if (active) {
                long left = TelegyouStreak.deadlineMs() - System.currentTimeMillis();
                if (left < 0) left = 0;
                sub = TelegyouTheme.daysWord(e.days) + " · " + TelegyouLang.t("До конца дня: ") + TelegyouStreak.formatDuration(left) + " · " + TelegyouLang.t("обменяйтесь сообщениями");
            } else if (broken) {
                if (TelegyouStreak.recoverLeft(e) > 0) {
                    long recoveryLeft = Math.max(0L, 5L * 3600000L - (System.currentTimeMillis() - e.brokenAt));
                    sub = TelegyouLang.t("Самолёт упал") + " · " + TelegyouStreak.formatDuration(recoveryLeft) + " " + TelegyouLang.t("на восстановление");
                } else {
                    sub = TelegyouLang.t("Самолёт упал") + " · " + TelegyouLang.t("восстановления на этот месяц закончились");
                }
            } else if (e.ended) {
                sub = TelegyouLang.t("Серия завершена") + " · " + TelegyouLang.t("Рекорд: ") + TelegyouTheme.daysWord((int) e.bestDays);
            } else if (e.days > 0) {
                sub = TelegyouLang.t("Серия начинается: ") + TelegyouTheme.daysWord(e.days) + " · " + TelegyouLang.t("напишите друг другу сегодня");
            } else {
                sub = TelegyouLang.t("Серия пока не началась · напишите друг другу несколько дней подряд");
            }
            mid.addView(TelegyouUi.text(c, sub, 14, secondaryTextColor(), false));
            row.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TelegyouUi.Icon chev = new TelegyouUi.Icon(c, TelegyouUi.CHEV, secondaryTextColor());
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
            ((LinearLayout.LayoutParams)card.getLayoutParams()).bottomMargin = TelegyouUi.dp(6);
        }

        list.addView(TelegyouUi.section(c, TelegyouLang.t("Настройки стриков")));
        LinearLayout card2 = TelegyouUi.card(c);
        styleSurface(card2);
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
