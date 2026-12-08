package org.telegram.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.TelegyouLang;
import org.telegram.messenger.TelegyouStreak;
import org.telegram.messenger.TelegyouTheme;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Telegyou: экран одного стрика — самолёт, дни, время до конца, статистика чата. */
public class TelegyouStreakFragment extends TelegyouPage {

    public final long dialogId;
    private TelegyouStreak.Entry entry;

    public TelegyouStreakFragment(long dialogId) {
        this.dialogId = dialogId;
    }

    @Override
    protected String pageTitle() {
        String n = entry != null && entry.name != null && entry.name.length() > 0 ? entry.name : "Стрик";
        return n;
    }

    private View stat(Context c, String title, String value) {
        LinearLayout r = new LinearLayout(c);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(TelegyouUi.dp(20), TelegyouUi.dp(18), TelegyouUi.dp(20), TelegyouUi.dp(18));
        r.addView(TelegyouUi.text(c, title, 17, Color.WHITE, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(TelegyouUi.text(c, value, 17, TelegyouTheme.accent(), true));
        return r;
    }

    private View button(Context c, String label, int bgColor, final Runnable click) {
        TextView t = TelegyouUi.text(c, label, 17, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(TelegyouUi.dp(20), TelegyouUi.dp(16), TelegyouUi.dp(20), TelegyouUi.dp(16));
        t.setBackground(TelegyouUi.round(bgColor, 16));
        TelegyouUi.press(t);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TelegyouUi.tick(v);
                click.run();
            }
        });
        return t;
    }

    @Override
    protected void build(Context c, LinearLayout list) {
        TelegyouTheme.touch();
        entry = TelegyouStreak.get(dialogId);
        if (entry == null) {
            list.addView(TelegyouUi.note(c, TelegyouLang.t("Стрик ещё не начался. Начните общение, чтобы самолёт поднялся.")));
            list.addView(TelegyouUi.section(c, TelegyouLang.t("Статистика чата")));
            addStats(c, list);
            return;
        }

        final boolean active = TelegyouStreak.active(entry);
        final boolean broken = entry.brokenAt != 0;

        // ---- hero: большой самолёт + дни + время до конца ----
        LinearLayout hero = new LinearLayout(c);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        TelegyouPlaneView plane = new TelegyouPlaneView(c);
        plane.setStreakDays(entry.days);
        plane.setFlying(active && !broken);
        hero.addView(plane, new LinearLayout.LayoutParams(TelegyouUi.dp(240), TelegyouUi.dp(180)));

        if (active && !broken) {
            hero.addView(TelegyouUi.text(c, TelegyouTheme.daysWord(entry.days), 34, Color.WHITE, true));
            long left = TelegyouStreak.deadlineMs() - System.currentTimeMillis();
            if (left < 0) left = 0;
            hero.addView(TelegyouUi.text(c, TelegyouLang.t("до конца: ") + TelegyouStreak.formatDuration(left), 15, 0x99FFFFFF, false));
        } else if (broken) {
            hero.addView(TelegyouUi.text(c, TelegyouLang.t("Стрик разорван"), 30, 0xFFFF6B6B, true));
            hero.addView(TelegyouUi.text(c, TelegyouLang.t("Держано: ") + TelegyouTheme.daysWord(entry.days), 15, 0x99FFFFFF, false));
        } else {
            hero.addView(TelegyouUi.text(c, TelegyouLang.t("Начинаем"), 30, Color.WHITE, true));
            hero.addView(TelegyouUi.text(c, TelegyouLang.t("самолёт поднимется после 3 дней общего общения"), 15, 0x99FFFFFF, false));
        }
        list.addView(hero, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // ----恢复 / разорвать ----
        if (broken) {
            int left = TelegyouStreak.recoverLeft(entry);
            if (left > 0) {
                LinearLayout card = TelegyouUi.card(c);
                card.addView(button(c, TelegyouLang.t("Восстановить стрик") + " (" + left + "/3)",
                        0xFF3B6FD6, new Runnable() {
                            @Override
                            public void run() {
                                TelegyouStreak.recover(dialogId);
                                rebuild();
                            }
                        }));
                list.addView(card);
                list.addView(TelegyouUi.note(c, TelegyouLang.t("Восстановить можно, если стрик разорвался не более чем 8 часов назад. Восстановлений — 3 в месяц.")));
            } else {
                list.addView(TelegyouUi.note(c, TelegyouLang.t("Восстановления за месяц исчерпаны. Начните новое общение, чтобы самолёт снова поднялся.")));
            }
        } else if (active) {
            list.addView(TelegyouUi.section(c, TelegyouLang.t("Управление стриком")));
            LinearLayout card = TelegyouUi.card(c);
            card.addView(button(c, TelegyouLang.t("Разорвать стрик"), 0xE64A3A, new Runnable() {
                @Override
                public void run() {
                    confirmBreak(c, list);
                }
            }));
            list.addView(card);
            list.addView(TelegyouUi.note(c, TelegyouLang.t("При разрыве статистика чата сохраняется. Вы можете оставить её на память или удалить.")));
        }

        // ---- статистика чата ----
        list.addView(TelegyouUi.section(c, TelegyouLang.t("Статистика чата")));
        addStats(c, list);

        // ---- хранение ----
        list.addView(TelegyouUi.note(c, TelegyouLang.t("Статистика хранится только на вашем устройстве и не отправляется куда-либо. Сообщения не читаются — фиксируются только время и количество.")));

        // ---- импорт из Streaks ----
        list.addView(TelegyouUi.section(c, TelegyouLang.t("Импорт из плагина Streaks")));
        LinearLayout card2 = TelegyouUi.card(c);
        card2.addView(TelegyouUi.arrowRow(c, TelegyouLang.t("Импорт стрика"), TelegyouLang.t("из exteraGram Streaks"), new TelegyouUi.OnClick() {
            @Override
            public void run() {
                importStreaks(c, list);
            }
        }));
        list.addView(card2);
    }

    private void confirmBreak(Context c, final LinearLayout list) {
        AlertDialog.Builder b = new AlertDialog.Builder(c);
        b.setTitle(TelegyouLang.t("Разорвать стрик?"));
        b.setMessage(TelegyouLang.t("Самолёт упадёт. Вы потеряете текущие дни, но статистика чата останется. Восстановить можно в течение 8 часов (3 раза в месяц)."));
        b.setPositiveButton(TelegyouLang.t("Разорвать"), new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                TelegyouStreak.Entry e = TelegyouStreak.get(dialogId);
                if (e != null) {
                    TelegyouStreak.endByUser(dialogId);
                    rebuild();
                }
            }
        });
        b.setNegativeButton(TelegyouLang.t("Отмена"), null);
        b.show();
    }

    private void importStreaks(Context c, final LinearLayout list) {
        // простой ввод: дни и число сообщений
        AlertDialog.Builder b = new AlertDialog.Builder(c);
        b.setTitle(TelegyouLang.t("Импорт из Streaks"));
        final android.widget.EditText daysInput = new android.widget.EditText(c);
        daysInput.setHint(TelegyouLang.t("Дни стрика"));
        daysInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        final android.widget.EditText msgsInput = new android.widget.EditText(c);
        msgsInput.setHint(TelegyouLang.t("Число сообщений"));
        msgsInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        LinearLayout lay = new LinearLayout(c);
        lay.setOrientation(LinearLayout.VERTICAL);
        lay.setPadding(TelegyouUi.dp(20), TelegyouUi.dp(10), TelegyouUi.dp(20), TelegyouUi.dp(10));
        lay.addView(daysInput);
        lay.addView(msgsInput);
        b.setView(lay);
        b.setPositiveButton(TelegyouLang.t("Импортировать"), new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                int days = 0, msgs = 0;
                try { days = Integer.parseInt(daysInput.getText().toString().trim()); } catch (Throwable ignored) {}
                try { msgs = Integer.parseInt(msgsInput.getText().toString().trim()); } catch (Throwable ignored) {}
                TelegyouStreak.importFromStreaks(dialogId, days, msgs);
                rebuild();
            }
        });
        b.setNegativeButton(TelegyouLang.t("Отмена"), null);
        b.show();
    }

    private void addStats(Context c, LinearLayout list) {
        TelegyouStreak.Stats s = TelegyouStreak.stats(dialogId);
        LinearLayout card = TelegyouUi.card(c);
        card.addView(stat(c, TelegyouLang.t("Сообщений сегодня"), String.valueOf(s.todayMsgs)));
        card.addView(TelegyouUi.divider(c));
        card.addView(stat(c, TelegyouLang.t("Сообщений за неделю"), String.valueOf(s.weekMsgs)));
        card.addView(TelegyouUi.divider(c));
        card.addView(stat(c, TelegyouLang.t("Сообщений за месяц"), String.valueOf(s.monthMsgs)));
        card.addView(TelegyouUi.divider(c));
        card.addView(stat(c, TelegyouLang.t("Всего сообщений в чате"), String.valueOf(s.totalMsgs)));
        card.addView(TelegyouUi.divider(c));
        card.addView(stat(c, TelegyouLang.t("Сообщений за эту серию"), String.valueOf(entry == null ? 0 : entry.streakMsgs)));
        if (s.fastestReplyMs >= 0) {
            card.addView(TelegyouUi.divider(c));
            card.addView(stat(c, TelegyouLang.t("Самый быстрый ответ"), formatMs(s.fastestReplyMs)));
        }
        list.addView(card);

        int[] counts = TelegyouStreak.dailyCounts(dialogId, 14);
        list.addView(TelegyouUi.section(c, TelegyouLang.t("График сообщений · 14 дней")));
        LinearLayout graphCard = TelegyouUi.card(c);
        graphCard.addView(barChart(c, counts));
        list.addView(graphCard);
    }

    private View barChart(Context c, int[] counts) {
        int max = 1;
        for (int v : counts) {
            if (v > max) max = v;
        }
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.BOTTOM);
        for (int i = 0; i < 14; i++) {
            int h = Math.round(counts[i] / (float) max * TelegyouUi.dp(120));
            View bar = new View(c);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(TelegyouUi.dp(10), h);
            lp.bottomMargin = TelegyouUi.dp(4);
            bar.setLayoutParams(lp);
            bar.setBackground(TelegyouUi.round(i == 13 ? TelegyouTheme.accent() : 0x44FFFFFF, 6));
            row.addView(bar);
        }
        LinearLayout wrap = new LinearLayout(c);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(row);
        TextView labels = TelegyouUi.text(c, TelegyouLang.t("14 дней"), 12, 0x99FFFFFF, false);
        wrap.addView(labels);
        return wrap;
    }

    private String formatMs(long ms) {
        long m = ms / 60000L;
        long s = (ms % 60000L) / 1000L;
        if (m > 0) return m + "м " + s + "с";
        return s + "с";
    }
}
