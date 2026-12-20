package org.telegram.ui.Components;

import android.content.Context;
import android.content.DialogInterface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;

/** Shared Telegyou 4.0.0 release notes for update prompts and mod settings. */
public final class TelegyouWhatsNew {
    private TelegyouWhatsNew() {}

    private static final android.graphics.Typeface MEDIUM = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL);

    private static boolean m3() {
        return org.telegram.messenger.TelegyouExpressive.design();
    }

    private static boolean dark() {
        return Theme.isCurrentThemeDark();
    }

    private static int surface() {
        return m3() ? org.telegram.messenger.TelegyouExpressive.surfaceContainerLow(dark())
                : Theme.getColor(Theme.key_dialogBackground);
    }

    private static int primaryText() {
        return m3() ? org.telegram.messenger.TelegyouExpressive.onSurface(dark())
                : Theme.getColor(Theme.key_dialogTextBlack);
    }

    private static int secondaryText() {
        return m3() ? org.telegram.messenger.TelegyouExpressive.onSurfaceVariant(dark())
                : Theme.getColor(Theme.key_dialogTextGray3);
    }

    private static int accent() {
        return m3() ? org.telegram.messenger.TelegyouExpressive.m3Accent(dark())
                : Theme.getColor(Theme.key_featuredStickers_addButton);
    }

    private static int dp(float value) {
        return AndroidUtilities.dp(value);
    }

    private static TextView text(Context context, String value, int size, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(MEDIUM);
        return view;
    }

    private static GradientDrawable shape(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private static void addFeature(Context context, LinearLayout parent, String symbol, String title, String description, int accent) {
        LinearLayout card = new LinearLayout(context);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(14), dp(13), dp(14), dp(13));
        card.setBackground(shape(surface(), 20));
        card.setElevation(0f);

        card.addView(org.telegram.ui.TelegyouUi.iconBox(context, symbol, 42));

        LinearLayout copy = new LinearLayout(context);
        copy.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        cp.leftMargin = dp(12);
        copy.addView(text(context, title, 15, primaryText(), true));
        TextView sub = text(context, description, 13, secondaryText(), false);
        sub.setPadding(0, dp(3), 0, 0);
        copy.addView(sub);
        card.addView(copy, cp);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(9);
        parent.addView(card, lp);
    }

    public static View createSection(Context context) {
        int accent = accent();
        LinearLayout section = new LinearLayout(context);
        section.setOrientation(LinearLayout.VERTICAL);
        section.setPadding(dp(18), dp(18), dp(18), dp(10));
        section.setBackground(shape(surface(), 26));
        section.setElevation(0f);

        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.VERTICAL);
        TextView overline = text(context, "TELEGYOU  •  RELEASE 4.0.0", 11, accent, true);
        overline.setLetterSpacing(.08f);
        header.addView(overline);
        TextView title = text(context, "Что нового в Telegyou", 22, primaryText(), true);
        title.setPadding(0, dp(5), 0, dp(5));
        header.addView(title);
        header.addView(text(context, "Новый визуальный язык, обновлённые экраны и более плавная работа.", 13, secondaryText(), false));
        section.addView(header);

        View divider = new View(context);
        divider.setBackgroundColor(m3() ? org.telegram.messenger.TelegyouExpressive.outlineVariant(dark()) : (Theme.getColor(Theme.key_dialogTextGray3) & 0x33FFFFFF));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
        dl.topMargin = dp(15);
        dl.bottomMargin = dp(13);
        section.addView(divider, dl);

        addFeature(context, section, org.telegram.ui.TelegyouM3Icons.GRID_VIEW, "Главный экран в M3 Expressive",
                "Шесть карточек открывают внешний вид, защиту, стрики, дизайн, архив и плагины.", accent);
        addFeature(context, section, org.telegram.ui.TelegyouM3Icons.SETTINGS, "Обновлённые экраны Telegram",
                "Обновлены список чатов, переписки и настройки. Вернулись плашки папок и ползунки с вертикальной ручкой.", accent);
        addFeature(context, section, org.telegram.ui.TelegyouM3Icons.PALETTE, "Светлая и тёмная темы",
                "Поверхности, контраст текста, поля ввода и выделения адаптируются к активной теме.", accent);
        addFeature(context, section, org.telegram.ui.TelegyouM3Icons.SEND, "Полностью обновлённые стрики",
                "Самолётик с состояниями и анимацией, аккуратный значок в чате и обновлённое оформление серии.", accent);
        addFeature(context, section, org.telegram.ui.TelegyouM3Icons.HISTORY, "Восстановление серии",
                "5 часов на восстановление после пропуска. Лимит — 3 раза в месяц.", accent);
        addFeature(context, section, org.telegram.ui.TelegyouM3Icons.FORUM, "Статистика общения",
                "Показатели за сегодня, 7 дней, месяц и всё время; быстрый ответ и график активности за 14 дней.", accent);
        addFeature(context, section, org.telegram.ui.TelegyouM3Icons.FAVORITE, "Плавные анимации",
                "Индикатор загрузки плавно меняет форму. При вводе пароля точки превращаются в фигуры Material 3 Expressive.", accent);
        addFeature(context, section, org.telegram.ui.TelegyouM3Icons.NOTIFICATIONS, "Обновлённые уведомления",
                "Уведомления мода и сообщения о выполнении заданий получили согласованное оформление M3.", accent);
        addFeature(context, section, org.telegram.ui.TelegyouM3Icons.SEARCH, "Поиск настроек",
                "В разделе «Все настройки» можно найти нужный экран по названию или ключевым словам.", accent);
        addFeature(context, section, org.telegram.ui.TelegyouM3Icons.ARCHIVE, "Поиск в архиве",
                "Ищи удалённые и изменённые сообщения по тексту, имени или чату. Длинные списки загружаются порциями.", accent);
        addFeature(context, section, org.telegram.ui.TelegyouM3Icons.CHECK, "Исправления и стабильность",
                "Гирлянда учитывает положение нижней панели. Снег и размытие при прокрутке реже обращаются к настройкам.", accent);
        return section;
    }

    private static final String NOTES_REVISION = "4.0.0-m3-shapes";
    private static boolean showing;

    public static void maybeShow(android.app.Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed() || showing) return;
        if (!NOTES_REVISION.equals(activity.getSharedPreferences("telegyou_release_notes", Context.MODE_PRIVATE)
                .getString("seen", ""))) show(activity);
    }

    public static void show(Context context) {
        if (context == null || showing) return;
        if (context instanceof android.app.Activity) {
            android.app.Activity host = (android.app.Activity) context;
            if (host.isFinishing() || host.isDestroyed()) return;
        }
        ScrollView scroll = new ScrollView(context);
        scroll.setClipToPadding(false);
        scroll.setFillViewport(false);
        scroll.setPadding(dp(20), dp(8), dp(20), dp(4));
        scroll.addView(createSection(context));
        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle("Telegyou 4.0.0")
                .setView(scroll)
                .setPositiveButton("Понятно", (d, which) -> d.dismiss())
                .create();
        dialog.setOnDismissListener(d -> showing = false);
        dialog.show();
        showing = true;
        context.getSharedPreferences("telegyou_release_notes", Context.MODE_PRIVATE)
                .edit().putString("seen", NOTES_REVISION).apply();
    }
}

