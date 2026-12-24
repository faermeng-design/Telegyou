package org.telegram.ui;

import org.telegram.messenger.TelegyouExpressive;
import android.content.Context;
import android.view.MotionEvent;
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

    private static boolean dark() { return org.telegram.ui.ActionBar.Theme.isCurrentThemeDark(); }
    private static int accent() { return TelegyouExpressive.m3Accent(dark()); }
    private static int tone(float weight) {
        return androidx.core.graphics.ColorUtils.blendARGB(TelegyouExpressive.surfaceContainer(dark()), accent(), weight);
    }
    private static int primaryTextColor() { return TelegyouExpressive.onSurface(dark()); }
    private static int secondaryTextColor() { return TelegyouExpressive.onSurfaceVariant(dark()); }
    private static void styleSurface(View view) {
        view.setBackground(TelegyouUi.round(tone(.07f), 24));
        view.setElevation(0);
    }

    private static LinearLayout.LayoutParams inset(int top) {
        LinearLayout.LayoutParams lp = TelegyouUi.matchWrap();
        lp.setMargins(TelegyouUi.dp(16), TelegyouUi.dp(top), TelegyouUi.dp(16), 0);
        return lp;
    }

    private static TextView heading(Context c, String text) {
        TextView title = TelegyouUi.textRaw(c, text, 18, primaryTextColor(), true);
        title.setPadding(TelegyouUi.dp(22), TelegyouUi.dp(20), TelegyouUi.dp(16), TelegyouUi.dp(10));
        return title;
    }

    @Override protected String pageTitle() { return null; }

    private View metricTile(Context c, String label, String value, boolean featured) {
        LinearLayout tile = TelegyouUi.card(c);
        tile.setBackground(TelegyouUi.round(featured ? (tone(.16f))
                : (tone(.065f)), 22));
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(TelegyouUi.dp(16), TelegyouUi.dp(15), TelegyouUi.dp(16), TelegyouUi.dp(15));
        TextView number = TelegyouUi.text(c, value, 28,
                featured ? accent() : primaryTextColor(), true);
        tile.addView(number);
        TextView caption = TelegyouUi.text(c, label, 14, secondaryTextColor(), false);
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
        half.rightMargin = TelegyouUi.dp(2);
        row.addView(a, half);
        LinearLayout.LayoutParams other = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        other.leftMargin = TelegyouUi.dp(1);
        row.addView(b, other);
        parent.addView(row);
    }

    private View button(Context c, String label, final Runnable click) {
        int bgColor = accent();
        TextView t = TelegyouUi.textRaw(c, label, 16, TelegyouExpressive.onM3Accent(dark()), true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(TelegyouUi.dp(20), TelegyouUi.dp(16), TelegyouUi.dp(20), TelegyouUi.dp(16));
        t.setBackground(TelegyouUi.round(bgColor, 26));
        t.setElevation(0f);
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
            list.addView(heading(c, TelegyouLang.t("Сообщения")));
            addStats(c, list);
            return;
        }

        final boolean active = TelegyouStreak.active(entry);
        final boolean broken = entry.brokenAt != 0;

        LinearLayout hero = new LinearLayout(c);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setOrientation(LinearLayout.HORIZONTAL);
        android.graphics.drawable.GradientDrawable panel = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{tone(.19f), tone(.06f)});
        panel.setCornerRadius(TelegyouUi.dp(32));
        hero.setBackground(panel);
        hero.setPadding(TelegyouUi.dp(20), TelegyouUi.dp(20), TelegyouUi.dp(10), TelegyouUi.dp(20));
        LinearLayout summary = new LinearLayout(c);
        summary.setOrientation(LinearLayout.VERTICAL);
        hero.addView(summary, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        String name = entry.name == null || entry.name.isEmpty() ? TelegyouLang.t("Стрик") : entry.name;
        TextView peer = TelegyouUi.textRaw(c, name, 15, accent(), true);
        peer.setMaxLines(1);
        peer.setEllipsize(android.text.TextUtils.TruncateAt.END);
        peer.setPadding(0,0,0,TelegyouUi.dp(8));
        summary.addView(peer);
        TelegyouPlaneView plane = new TelegyouPlaneView(c);
        plane.setPlaneTint(TelegyouStreak.planeColor(entry.days));
        plane.setState(TelegyouStreak.visualState(entry), true);
        plane.setBackground(TelegyouUi.round(tone(.04f), 44));
        hero.addView(plane, new LinearLayout.LayoutParams(TelegyouUi.dp(88), TelegyouUi.dp(88)));

        if (active && !broken) {
            summary.addView(TelegyouUi.text(c, TelegyouTheme.daysWord(entry.days), 36, primaryTextColor(), true));
            long left = TelegyouStreak.deadlineMs() - System.currentTimeMillis();
            if (left < 0) left = 0;
            summary.addView(TelegyouUi.text(c, TelegyouLang.t("Осталось ") + TelegyouStreak.formatDuration(left), 15, secondaryTextColor(), false));
        } else if (broken) {
            summary.addView(TelegyouUi.text(c, TelegyouLang.t("Самолёт упал"), 23, accent(), true));
            summary.addView(TelegyouUi.text(c, TelegyouLang.t("Держано: ") + TelegyouTheme.daysWord(entry.days), 15, secondaryTextColor(), false));
            long restoreLeft = Math.max(0L, 5L * 3600000L - (System.currentTimeMillis() - entry.brokenAt));
            summary.addView(TelegyouUi.text(c, TelegyouLang.t("На восстановление: ") + TelegyouStreak.formatDuration(restoreLeft), 14, secondaryTextColor(), false));
        } else if (entry.ended) {
            summary.addView(TelegyouUi.text(c, TelegyouLang.t("Стрик завершён"), 23, primaryTextColor(), true));
            summary.addView(TelegyouUi.text(c, TelegyouLang.t("Лучший результат: ") + TelegyouTheme.daysWord((int) entry.bestDays), 15, secondaryTextColor(), false));
        } else {
            summary.addView(TelegyouUi.text(c, TelegyouLang.t("Начинаем"), 23, primaryTextColor(), true));
            summary.addView(TelegyouUi.text(c, TelegyouLang.t("самолёт поднимется после 3 дней общего общения"), 15, secondaryTextColor(), false));
        }
        LinearLayout.LayoutParams heroLayout = TelegyouUi.matchWrap();
        heroLayout.setMargins(TelegyouUi.dp(16), 0, TelegyouUi.dp(16), TelegyouUi.dp(14));
        list.addView(hero, heroLayout);

        list.addView(heading(c, TelegyouLang.t("Сообщения")));
        addStats(c, list);

        if (broken) {
            int left = TelegyouStreak.recoverLeft(entry);
            if (left > 0) {
                LinearLayout card = TelegyouUi.card(c);
                card.setBackground(null);
                card.addView(button(c, TelegyouLang.t("Восстановить стрик") + " (" + left + "/3)",
                        new Runnable() {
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
            list.addView(heading(c, TelegyouLang.t("Управление стриком")));
            LinearLayout card = TelegyouUi.card(c);
            card.setBackground(null);
            holdButton = new HoldButton(c);
            card.addView(holdButton);
            list.addView(card);
            list.addView(TelegyouUi.note(c, TelegyouLang.t("Удерживайте 5 секунд. Отпустите раньше, чтобы отменить. Статистика сохранится.")));
        }

        // ---- хранение ----
        list.addView(TelegyouUi.note(c, TelegyouLang.t("Статистика хранится только на вашем устройстве и не отправляется куда-либо. Сообщения не читаются — фиксируются только время и количество.")));


    }

    private HoldButton holdButton;

    @Override public void onPause() {
        if (holdButton != null) holdButton.cancelHold();
        super.onPause();
    }

    private final class HoldButton extends TextView {
        private static final long HOLD_MS = 5000L;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private long started;
        private boolean holding;

        HoldButton(Context context) {
            super(context);
            setText(TelegyouLang.t("Разорвать стрик · 5 с"));
            setTextSize(16);
            setTypeface(Typeface.DEFAULT_BOLD);
            setGravity(Gravity.CENTER);
            setPadding(TelegyouUi.dp(16), TelegyouUi.dp(17), TelegyouUi.dp(16), TelegyouUi.dp(17));
            setTextColor(primaryTextColor());
            setBackground(TelegyouUi.round(tone(.14f), 28));
            setClipToOutline(true);
            fill.setColor(tone(.35f));
        }

        private final Runnable finish = () -> {
            if (!holding || !isAttachedToWindow() || !isShown() || !hasWindowFocus()) {
                cancelHold();
                return;
            }
            cancelHold();
            if (TelegyouStreak.active(TelegyouStreak.get(dialogId)) && TelegyouStreak.endByUser(dialogId)) {
                TelegyouUi.tick(this);
                rebuild();
            }
        };

        void cancelHold() {
            holding = false;
            removeCallbacks(finish);
            invalidate();
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                cancelHold();
                started = android.os.SystemClock.uptimeMillis();
                holding = true;
                postDelayed(finish, HOLD_MS);
            } else if (action != MotionEvent.ACTION_MOVE || e.getPointerCount() != 1 ||
                    e.getX() < 0 || e.getY() < 0 || e.getX() >= getWidth() || e.getY() >= getHeight()) {
                cancelHold();
            }
            return true;
        }

        @Override public void onWindowFocusChanged(boolean focused) {
            super.onWindowFocusChanged(focused);
            if (!focused) cancelHold();
        }
        @Override protected void onDetachedFromWindow() {
            cancelHold();
            super.onDetachedFromWindow();
        }
        @Override protected void onDraw(Canvas canvas) {
            if (holding) {
                float progress = Math.min(1f, (android.os.SystemClock.uptimeMillis() - started) / (float) HOLD_MS);
                canvas.drawRect(0, 0, getWidth() * progress, getHeight(), fill);
                float h = TelegyouUi.dp(3);
                fill.setColor(accent());
                canvas.drawRect(0, getHeight() - h, getWidth() * progress, getHeight(), fill);
                fill.setColor(tone(.35f));
                postInvalidateOnAnimation();
            }
            super.onDraw(canvas);
        }
    }

    private void addStats(Context c, LinearLayout list) {
        TelegyouStreak.Stats stats = TelegyouStreak.stats(dialogId);


        LinearLayout metrics = new LinearLayout(c);
        metrics.setOrientation(LinearLayout.VERTICAL);
        addMetricRow(c, metrics,
                TelegyouLang.t("Сегодня"), String.valueOf(stats.todayMsgs),
                TelegyouLang.t("За 7 дней"), String.valueOf(stats.weekMsgs), true);
        addMetricRow(c, metrics,
                TelegyouLang.t("За месяц"), String.valueOf(stats.monthMsgs),
                TelegyouLang.t("Всего в чате"), String.valueOf(stats.totalMsgs), false);
        ((LinearLayout.LayoutParams) metrics.getChildAt(1).getLayoutParams()).topMargin = TelegyouUi.dp(3);
        list.addView(metrics, inset(0));

        LinearLayout streakStats = TelegyouUi.card(c);
        styleSurface(streakStats);
        streakStats.setOrientation(LinearLayout.HORIZONTAL);
        streakStats.setGravity(Gravity.CENTER_VERTICAL);
        streakStats.setPadding(TelegyouUi.dp(16), TelegyouUi.dp(14), TelegyouUi.dp(16), TelegyouUi.dp(14));
        LinearLayout copy = new LinearLayout(c);
        copy.setOrientation(LinearLayout.VERTICAL);
        copy.addView(TelegyouUi.text(c, TelegyouLang.t("Сообщений за этот стрик"), 13, secondaryTextColor(), false));
        copy.addView(TelegyouUi.text(c, String.valueOf(entry == null ? 0 : entry.streakMsgs), 25, accent(), true));
        streakStats.addView(copy, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (stats.fastestReplyMs >= 0) {
            LinearLayout reply = new LinearLayout(c);
            reply.setOrientation(LinearLayout.VERTICAL);
            reply.setGravity(Gravity.RIGHT);
            reply.addView(TelegyouUi.text(c, TelegyouLang.t("Быстрый ответ"), 12, secondaryTextColor(), false));
            reply.addView(TelegyouUi.text(c, formatMs(stats.fastestReplyMs), 19, primaryTextColor(), true));
            streakStats.addView(reply);
        }
        list.addView(streakStats, inset(10));

        int[] counts = TelegyouStreak.dailyCounts(dialogId, 14);
        list.addView(heading(c, TelegyouLang.t("Активность за 14 дней")));
        LinearLayout chartCard = TelegyouUi.card(c);
        styleSurface(chartCard);
        chartCard.setOrientation(LinearLayout.VERTICAL);
        chartCard.setPadding(TelegyouUi.dp(14), TelegyouUi.dp(14), TelegyouUi.dp(14), TelegyouUi.dp(12));
        chartCard.addView(new ActivityChart(c, counts),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, TelegyouUi.dp(132)));
        LinearLayout legend = new LinearLayout(c);
        legend.setGravity(Gravity.CENTER_VERTICAL);
        legend.addView(TelegyouUi.text(c, TelegyouLang.t("13 дней назад"), 11, secondaryTextColor(), false),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView today = TelegyouUi.text(c, TelegyouLang.t("Сегодня"), 11, accent(), true);
        today.setGravity(Gravity.RIGHT);
        legend.addView(today);
        chartCard.addView(legend);
        list.addView(chartCard);
    }

    /** Лёгкий нативный график без сторонних библиотек и тяжёлых зависимостей. */
    private static final class ActivityChart extends View {
        private final int[] values;
        private final String[] labels;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF bar = new RectF();
        private static final Typeface CHART_TYPEFACE = Typeface.create("sans-serif-medium", Typeface.NORMAL);

        ActivityChart(Context context, int[] values) {
            super(context);
            this.values = values == null ? new int[0] : values.clone();
            labels = new String[this.values.length];
            for (int i=0; i<labels.length; i++) labels[i] = String.valueOf(this.values[i]);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (values.length == 0) return;
            float density = getResources().getDisplayMetrics().density;
            float left = 2f * density;
            float right = getWidth() - 2f * density;
            float top = 21f * density;
            float bottom = getHeight() - 12f * density;
            float chartHeight = bottom - top;
            int max = 1;
            for (int value : values) max = Math.max(max, value);

            boolean dark = dark();
            int accent = accent();
            int grid = dark ? 0x28FFFFFF : 0x20000000;
            int inactive = tone(.63f);
            int label = secondaryTextColor();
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
                    if (paint.measureText(labels[i]) <= slot - density) canvas.drawText(labels[i], x + barWidth / 2f,
                            Math.max(12f * density, bottom - height - 4f * density), paint);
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
