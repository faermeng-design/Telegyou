package org.telegram.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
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

    private boolean m3() {
        return org.telegram.messenger.TelegyouExpressive.design();
    }

    private int primaryTextColor() {
        return m3() ? org.telegram.messenger.TelegyouExpressive.onSurface(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()) : Color.WHITE;
    }

    private int secondaryTextColor() {
        return m3() ? org.telegram.messenger.TelegyouExpressive.onSurfaceVariant(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()) : 0xFFB8B2C2;
    }

    private void styleSurface(View view) {
        if (view == null || !m3()) return;
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(org.telegram.messenger.TelegyouExpressive.surfaceContainerLow());
        bg.setCornerRadius(TelegyouUi.dp(24));
        view.setBackground(bg);
        view.setElevation(0f);
    }

    @Override
    protected String pageTitle() {
        String n = entry != null && entry.name != null && entry.name.length() > 0 ? entry.name : "Стрик";
        return n;
    }

    private View metricTile(Context c, String label, String value, boolean featured) {
        LinearLayout tile = TelegyouUi.card(c);
        styleSurface(tile);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(TelegyouUi.dp(16), TelegyouUi.dp(15), TelegyouUi.dp(16), TelegyouUi.dp(15));
        TextView number = TelegyouUi.text(c, value, featured ? 28 : 24,
                featured ? (m3() ? org.telegram.messenger.TelegyouExpressive.m3Accent(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()) : TelegyouTheme.accent()) : primaryTextColor(), true);
        tile.addView(number);
        TextView caption = TelegyouUi.text(c, label, 12, secondaryTextColor(), false);
        caption.setPadding(0, TelegyouUi.dp(5), 0, 0);
        tile.addView(caption);
        return tile;
    }

    private void addMetricRow(Context c, LinearLayout parent, String l1, String v1,
                              String l2, String v2, boolean featured) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        View a = metricTile(c, l1, v1, featured);
        View b = metricTile(c, l2, v2, false);
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        half.rightMargin = TelegyouUi.dp(6);
        row.addView(a, half);
        LinearLayout.LayoutParams other = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        other.leftMargin = TelegyouUi.dp(6);
        row.addView(b, other);
        parent.addView(row);
    }

    private View button(Context c, String label, int bgColor, final Runnable click) {
        int buttonText = m3() ? org.telegram.messenger.TelegyouExpressive.onM3Accent(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()) : Color.WHITE;
        TextView t = TelegyouUi.text(c, label, 17, buttonText, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(TelegyouUi.dp(20), TelegyouUi.dp(16), TelegyouUi.dp(20), TelegyouUi.dp(16));
        t.setBackground(TelegyouUi.round(bgColor, m3() ? 20 : 16));
        if (m3()) t.setElevation(0f);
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
        if (entry != null) {
            TelegyouStreak.checkBreak(dialogId);
            entry = TelegyouStreak.get(dialogId);
        }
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
        hero.setBackground(TelegyouMotion.panel(28));
        hero.setPadding(TelegyouUi.dp(16), TelegyouUi.dp(14), TelegyouUi.dp(16), TelegyouUi.dp(24));
        TelegyouPlaneView plane = new TelegyouPlaneView(c);
        plane.setStreakDays(-1);
        plane.setState(TelegyouStreak.visualState(entry), entry.days >= 3 || entry.brokenAt != 0 || entry.ended);
        hero.addView(plane, new LinearLayout.LayoutParams(TelegyouUi.dp(164), TelegyouUi.dp(118)));

        if (active && !broken) {
            hero.addView(TelegyouUi.text(c, TelegyouTheme.daysWord(entry.days), 34, primaryTextColor(), true));
            long left = TelegyouStreak.deadlineMs() - System.currentTimeMillis();
            if (left < 0) left = 0;
            hero.addView(TelegyouUi.text(c, TelegyouLang.t("до конца: ") + TelegyouStreak.formatDuration(left), 15, secondaryTextColor(), false));
        } else if (broken) {
            hero.addView(TelegyouUi.text(c, TelegyouLang.t("Самолёт упал"), 30, 0xFFED8490, true));
            hero.addView(TelegyouUi.text(c, TelegyouLang.t("Держано: ") + TelegyouTheme.daysWord(entry.days), 15, secondaryTextColor(), false));
            long restoreLeft = Math.max(0L, 5L * 3600000L - (System.currentTimeMillis() - entry.brokenAt));
            hero.addView(TelegyouUi.text(c, TelegyouLang.t("На восстановление: ") + TelegyouStreak.formatDuration(restoreLeft), 14, secondaryTextColor(), false));
        } else if (entry.ended) {
            hero.addView(TelegyouUi.text(c, TelegyouLang.t("Стрик завершён"), 30, primaryTextColor(), true));
            hero.addView(TelegyouUi.text(c, TelegyouLang.t("Лучший результат: ") + TelegyouTheme.daysWord((int) entry.bestDays), 15, secondaryTextColor(), false));
        } else {
            hero.addView(TelegyouUi.text(c, TelegyouLang.t("Начинаем"), 30, primaryTextColor(), true));
            hero.addView(TelegyouUi.text(c, TelegyouLang.t("самолёт поднимется после 3 дней общего общения"), 15, secondaryTextColor(), false));
        }
        LinearLayout.LayoutParams heroLayout = TelegyouUi.matchWrap();
        heroLayout.setMargins(TelegyouUi.dp(16), 0, TelegyouUi.dp(16), TelegyouUi.dp(14));
        list.addView(hero, heroLayout);

        // ----恢复 / разорвать ----
        if (broken) {
            int left = TelegyouStreak.recoverLeft(entry);
            if (left > 0) {
                LinearLayout card = TelegyouUi.card(c);
                styleSurface(card);
                card.addView(button(c, TelegyouLang.t("Восстановить стрик") + " (" + left + "/3)",
                        0xFF3B6FD6, new Runnable() {
                            @Override
                            public void run() {
                                TelegyouStreak.recover(dialogId);
                                rebuild();
                            }
                        }));
                list.addView(card);
                list.addView(TelegyouUi.note(c, TelegyouLang.t("Восстановить можно в течение 5 часов после падения. Восстановлений — 3 в месяц.")));
            } else {
                list.addView(TelegyouUi.note(c, TelegyouLang.t("Восстановления за месяц исчерпаны. Начните новое общение, чтобы самолёт снова поднялся.")));
            }
        } else if (active) {
            list.addView(TelegyouUi.section(c, TelegyouLang.t("Управление стриком")));
            LinearLayout card = TelegyouUi.card(c);
            styleSurface(card);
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


    }

    private void confirmBreak(Context c, final LinearLayout list) {
        AlertDialog.Builder b = new AlertDialog.Builder(c);
        b.setTitle(TelegyouLang.t("Разорвать стрик?"));
        b.setMessage(TelegyouLang.t("Самолёт упадёт. Вы потеряете текущие дни, но статистика чата останется. Восстановить можно в течение 5 часов (3 раза в месяц)."));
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

    private void addStats(Context c, LinearLayout list) {
        TelegyouStreak.Stats stats = TelegyouStreak.stats(dialogId);
        list.addView(TelegyouUi.section(c, TelegyouLang.t("Активность общения")));

        LinearLayout metrics = new LinearLayout(c);
        metrics.setOrientation(LinearLayout.VERTICAL);
        addMetricRow(c, metrics,
                TelegyouLang.t("Сегодня"), String.valueOf(stats.todayMsgs),
                TelegyouLang.t("За 7 дней"), String.valueOf(stats.weekMsgs), true);
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gap.topMargin = TelegyouUi.dp(10);
        addMetricRow(c, metrics,
                TelegyouLang.t("За месяц"), String.valueOf(stats.monthMsgs),
                TelegyouLang.t("Всего в чате"), String.valueOf(stats.totalMsgs), false);
        ((LinearLayout.LayoutParams) metrics.getChildAt(1).getLayoutParams()).topMargin = TelegyouUi.dp(10);
        list.addView(metrics);

        LinearLayout streakStats = TelegyouUi.card(c);
        styleSurface(streakStats);
        streakStats.setOrientation(LinearLayout.HORIZONTAL);
        streakStats.setGravity(Gravity.CENTER_VERTICAL);
        streakStats.setPadding(TelegyouUi.dp(16), TelegyouUi.dp(14), TelegyouUi.dp(16), TelegyouUi.dp(14));
        LinearLayout copy = new LinearLayout(c);
        copy.setOrientation(LinearLayout.VERTICAL);
        copy.addView(TelegyouUi.text(c, TelegyouLang.t("Сообщений за этот стрик"), 13, secondaryTextColor(), false));
        copy.addView(TelegyouUi.text(c, String.valueOf(entry == null ? 0 : entry.streakMsgs), 25, m3() ? org.telegram.messenger.TelegyouExpressive.m3Accent(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()) : TelegyouTheme.accent(), true));
        streakStats.addView(copy, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (stats.fastestReplyMs >= 0) {
            LinearLayout reply = new LinearLayout(c);
            reply.setOrientation(LinearLayout.VERTICAL);
            reply.setGravity(Gravity.RIGHT);
            reply.addView(TelegyouUi.text(c, TelegyouLang.t("Быстрый ответ"), 12, secondaryTextColor(), false));
            reply.addView(TelegyouUi.text(c, formatMs(stats.fastestReplyMs), 19, primaryTextColor(), true));
            streakStats.addView(reply);
        }
        LinearLayout.LayoutParams streakLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        streakLp.topMargin = TelegyouUi.dp(10);
        list.addView(streakStats, streakLp);

        int[] counts = TelegyouStreak.dailyCounts(dialogId, 14);
        list.addView(TelegyouUi.section(c, TelegyouLang.t("Ритм общения · 14 дней")));
        LinearLayout chartCard = TelegyouUi.card(c);
        styleSurface(chartCard);
        chartCard.setOrientation(LinearLayout.VERTICAL);
        chartCard.setPadding(TelegyouUi.dp(14), TelegyouUi.dp(14), TelegyouUi.dp(14), TelegyouUi.dp(12));
        chartCard.addView(new ActivityChart(c, counts),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, TelegyouUi.dp(132)));
        LinearLayout legend = new LinearLayout(c);
        legend.setGravity(Gravity.CENTER_VERTICAL);
        legend.addView(TelegyouUi.text(c, TelegyouLang.t("14 дней назад"), 11, secondaryTextColor(), false),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView today = TelegyouUi.text(c, TelegyouLang.t("Сегодня"), 11, m3() ? org.telegram.messenger.TelegyouExpressive.m3Accent(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark()) : TelegyouTheme.accent(), true);
        today.setGravity(Gravity.RIGHT);
        legend.addView(today);
        chartCard.addView(legend);
        list.addView(chartCard);
    }

    /** Лёгкий нативный график без сторонних библиотек и тяжёлых зависимостей. */
    private static final class ActivityChart extends View {
        private final int[] values;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF bar = new RectF();
        private static final Typeface CHART_TYPEFACE = Typeface.create("sans-serif-medium", Typeface.NORMAL);

        ActivityChart(Context context, int[] values) {
            super(context);
            this.values = values == null ? new int[0] : values.clone();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (values.length == 0) return;
            float density = getResources().getDisplayMetrics().density;
            float left = 2f * density;
            float right = getWidth() - 2f * density;
            float top = 10f * density;
            float bottom = getHeight() - 12f * density;
            float chartHeight = bottom - top;
            int max = 1;
            for (int value : values) max = Math.max(max, value);

            boolean dark = org.telegram.ui.ActionBar.Theme.isCurrentThemeDark();
            boolean m3 = org.telegram.messenger.TelegyouExpressive.design();
            int accent = m3 ? org.telegram.messenger.TelegyouExpressive.m3Accent(dark) : TelegyouTheme.accent();
            int grid = m3 ? (dark ? 0x26FFFFFF : 0x26000000) : 0x1FFFFFFF;
            int inactive = m3 ? org.telegram.messenger.TelegyouExpressive.surfaceContainerHigh(dark) : 0x665F5A68;
            int label = m3 ? org.telegram.messenger.TelegyouExpressive.onSurfaceVariant(dark) : 0xFFB8B2C2;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1f * density);
            paint.setColor(grid);
            for (int line = 1; line <= 3; line++) {
                float y = bottom - chartHeight * line / 4f;
                canvas.drawLine(left, y, right, y, paint);
            }

            float slot = (right - left) / values.length;
            float barWidth = Math.min(12f * density, slot * .58f);
            for (int i = 0; i < values.length; i++) {
                float height = Math.max(4f * density, chartHeight * values[i] / (float) max);
                float x = left + i * slot + (slot - barWidth) / 2f;
                bar.set(x, bottom - height, x + barWidth, bottom);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(i == values.length - 1 ? accent : inactive);
                canvas.drawRoundRect(bar, barWidth / 2f, barWidth / 2f, paint);
                if (values[i] > 0) {
                    paint.setColor(i == values.length - 1 ? accent : label);
                    paint.setTextSize(9f * density);
                    paint.setTypeface(CHART_TYPEFACE);
                    paint.setTextAlign(Paint.Align.CENTER);
                    canvas.drawText(String.valueOf(values[i]), x + barWidth / 2f,
                            Math.max(top + 9f * density, bottom - height - 4f * density), paint);
                }
            }
        }
    }

    private String formatMs(long ms) {
        long m = ms / 60000L;
        long s = (ms % 60000L) / 1000L;
        if (m > 0) return m + "м " + s + "с";
        return s + "с";
    }
}
