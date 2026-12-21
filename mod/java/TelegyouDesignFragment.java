package org.telegram.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import org.telegram.messenger.TelegyouDesignSwitch;
import org.telegram.messenger.TelegyouExpressive;
import org.telegram.messenger.TelegyouLang;
import org.telegram.messenger.TelegyouTheme;
import org.telegram.ui.ActionBar.Theme;

/** Telegyou: «Стиль и чаты» — выбор Material 3 Expressive / Glassmorphism или отключение дизайна. */
public class TelegyouDesignFragment extends TelegyouPage {

    @Override
    protected String pageTitle() {
        return TelegyouLang.t("Стиль и чаты");
    }

    public static String shortStatus() {
        if (TelegyouDesignSwitch.expressive() && !TelegyouExpressive.designRaw()) {
            return TelegyouLang.t("Выкл");
        }
        return TelegyouDesignSwitch.expressive() ? "Material 3 Expressive" : "Glassmorphism";
    }

    private View designOption(Context c, final String mode, String title, String sub, String icon, boolean on) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.START);
        box.setPadding(TelegyouUi.dp(20), TelegyouUi.dp(18), TelegyouUi.dp(18), TelegyouUi.dp(18));
        box.setBackground(on ? TelegyouUi.accentGrad(24) : TelegyouUi.glass(24));
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        View ic = TelegyouUi.iconBox(c, icon, 40);
        row.addView(ic);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tl.leftMargin = TelegyouUi.dp(14);
        row.addView(TelegyouUi.text(c, title, 18, on ? TelegyouTheme.onAccent() : Color.WHITE, true), tl);
        if (on) {
            row.addView(new TelegyouUi.Icon(c, TelegyouUi.CHECK, TelegyouTheme.onAccent()),
                    new LinearLayout.LayoutParams(TelegyouUi.dp(24), TelegyouUi.dp(24)));
        }
        box.addView(row);
        LinearLayout.LayoutParams sl = TelegyouUi.matchWrap();
        sl.topMargin = TelegyouUi.dp(10);
        box.addView(TelegyouUi.text(c, sub, 13.5f, on ? TelegyouUi.withAlpha(TelegyouTheme.onAccent(), 210) : 0x99FFFFFF, false), sl);
        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TelegyouUi.tick(v);
                TelegyouExpressive.setDesign(true);
                TelegyouDesignSwitch.setMode(mode);
                TelegyouDesignSwitch.apply();
                Theme.refreshThemeColors();
                if (getParentLayout() != null) {
                    getParentLayout().rebuildAllFragmentViews(false, false);
                }
                rebuild();
            }
        });
        TelegyouUi.press(box);
        return box;
    }

    @Override
    protected void build(Context c, LinearLayout list) {
        list.addView(TelegyouUi.section(c, TelegyouLang.t("Стиль интерфейса и чатов")));
        boolean ex = TelegyouDesignSwitch.expressive();
        View optA = designOption(c, TelegyouDesignSwitch.EXPRESSIVE,
                "Material 3 Expressive",
                TelegyouLang.t("Чаты M3, пузыри 22dp, поле ввода, карточки и панель"),
                TelegyouUi.STAR, ex && TelegyouExpressive.designRaw());
        list.addView(optA, TelegyouUi.matchWrap());
        View optB = designOption(c, TelegyouDesignSwitch.LOOK,
                "Glassmorphism",
                TelegyouLang.t("Чёрное стекло, тема Black, перетаскиваемый пузырь"),
                TelegyouUi.FIRE, !ex);
        LinearLayout.LayoutParams bp = TelegyouUi.matchWrap();
        bp.topMargin = TelegyouUi.dp(10);
        list.addView(optB, bp);

        if (ex) {
            LinearLayout swCard = TelegyouUi.card(c);
            swCard.addView(new TelegyouUi.SwitchRow(c,
                    TelegyouLang.t("Оформление M3 в окнах Telegram"),
                    TelegyouLang.t("Отключите, если нужен стандартный вид чатов и списка"),
                    TelegyouExpressive.designRaw(),
                    new TelegyouUi.OnBool() {
                        @Override
                        public void on(boolean v) {
                            TelegyouExpressive.setDesign(v);
                            Theme.refreshThemeColors();
                            if (getParentLayout() != null) {
                                getParentLayout().rebuildAllFragmentViews(false, false);
                            }
                            rebuild();
                        }
                    }));
            LinearLayout.LayoutParams sp = TelegyouUi.matchWrap();
            sp.topMargin = TelegyouUi.dp(12);
            list.addView(swCard, sp);
        }

        list.addView(TelegyouUi.section(c, TelegyouLang.t("Тема телефона")));
        LinearLayout phoneThemeCard = TelegyouUi.card(c);
        phoneThemeCard.addView(new TelegyouUi.SwitchRow(c,
                TelegyouLang.t("Следовать теме телефона"),
                TelegyouLang.t("Автоматически переключать светлую и тёмную тему вместе с системой"),
                Theme.selectedAutoNightType == Theme.AUTO_NIGHT_TYPE_SYSTEM,
                new TelegyouUi.OnBool() {
                    @Override public void on(boolean enabled) {
                        Theme.selectedAutoNightType = enabled ? Theme.AUTO_NIGHT_TYPE_SYSTEM : Theme.AUTO_NIGHT_TYPE_NONE;
                        Theme.saveAutoNightThemeConfig();
                        Theme.checkAutoNightThemeConditions(true);
                        rebuild();
                    }
                }));
        list.addView(phoneThemeCard);
        LinearLayout phoneColorCard = TelegyouUi.card(c);
        phoneColorCard.addView(new TelegyouUi.SwitchRow(c,
                TelegyouLang.t("Цвета как в Android (Material You)"),
                TelegyouLang.t("Включает динамическую палитру и дизайн Material 3 Expressive"),
                TelegyouTheme.accentAuto(), new TelegyouUi.OnBool() {
                    @Override public void on(boolean enabled) {
                        TelegyouTheme.setAccentAuto(enabled);
                        if (enabled) {
                            TelegyouDesignSwitch.setMode(TelegyouDesignSwitch.EXPRESSIVE);
                            TelegyouExpressive.setDesign(true);
                        }
                        Theme.refreshThemeColors();
                        if (getParentLayout() != null) {
                            getParentLayout().rebuildAllFragmentViews(false, false);
                        }
                        rebuild();
                    }
                }));
        list.addView(phoneColorCard);
        LinearLayout themeButton = TelegyouUi.card(c);
        themeButton.setOrientation(LinearLayout.HORIZONTAL);
        themeButton.setGravity(Gravity.CENTER_VERTICAL);
        themeButton.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(16), TelegyouUi.dp(18), TelegyouUi.dp(16));
        themeButton.addView(TelegyouUi.iconBox(c, TelegyouUi.STAR, 38));
        LinearLayout themeText = new LinearLayout(c);
        themeText.setOrientation(LinearLayout.VERTICAL);
        TextView themeTitle = TelegyouUi.text(c, TelegyouLang.t("Открыть настройки темы"), 16, Color.WHITE, true);
        TextView themeSub = TelegyouUi.text(c, TelegyouLang.t("Выбрать тему и режим по системе"), 12, 0x99FFFFFF, false);
        themeText.addView(themeTitle);
        themeText.addView(themeSub);
        LinearLayout.LayoutParams themeTextLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        themeTextLp.leftMargin = TelegyouUi.dp(12);
        themeButton.addView(themeText, themeTextLp);
        themeButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                TelegyouUi.tick(v);
                presentFragment(new ThemeActivity(0));
            }
        });
        list.addView(themeButton, TelegyouUi.matchWrap());

        TextView dates = TelegyouUi.text(c, TelegyouLang.t("Даты в профилях"), 16, Color.WHITE, true);
        dates.setBackground(TelegyouUi.glass(20));
        dates.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(16), TelegyouUi.dp(18), TelegyouUi.dp(16));
        dates.setOnClickListener(v -> {
            TelegyouUi.tick(v);
            presentFragment(new TelegyouDateDisplayFragment());
        });
        LinearLayout.LayoutParams datesParams = TelegyouUi.matchWrap();
        datesParams.topMargin = TelegyouUi.dp(8);
        list.addView(dates, datesParams);

        list.addView(TelegyouUi.section(c, TelegyouLang.t("Входящие звонки")));
        LinearLayout calls = TelegyouUi.card(c);
        calls.addView(new TelegyouUi.SwitchRow(c, TelegyouLang.t("Кнопки вместо слайдера"),
                TelegyouLang.t("По умолчанию смахните вправо для ответа или влево для отказа"),
                TelegyouCallView.buttons(c), enabled -> c.getSharedPreferences("telegyou_calls", 0)
                        .edit().putBoolean("buttons", enabled).apply()));
        TextView preview = TelegyouUi.text(c, TelegyouLang.t("Предпросмотр звонка"), 16, Color.WHITE, true);
        preview.setGravity(Gravity.CENTER);
        preview.setPadding(0, TelegyouUi.dp(14), 0, TelegyouUi.dp(14));
        preview.setBackground(TelegyouUi.round(TelegyouExpressive.primaryContainer(Theme.isCurrentThemeDark()), 24));
        preview.setTextColor(TelegyouExpressive.onSurface(Theme.isCurrentThemeDark()));
        preview.setOnClickListener(v -> TelegyouCallView.showPreview(this));
        TelegyouUi.press(preview);
        calls.addView(preview, TelegyouUi.matchWrap());
        TextView videoPreview = TelegyouUi.text(c, TelegyouLang.t("Предпросмотр видеозвонка"), 16, Color.WHITE, true);
        videoPreview.setGravity(Gravity.CENTER);
        videoPreview.setPadding(0, TelegyouUi.dp(14), 0, TelegyouUi.dp(14));
        videoPreview.setBackground(TelegyouUi.round(TelegyouExpressive.primaryContainer(Theme.isCurrentThemeDark()), 24));
        videoPreview.setTextColor(TelegyouExpressive.onSurface(Theme.isCurrentThemeDark()));
        videoPreview.setOnClickListener(v -> TelegyouVideoView.preview(this));
        TelegyouUi.press(videoPreview);
        LinearLayout.LayoutParams videoLp = TelegyouUi.matchWrap();
        videoLp.topMargin = TelegyouUi.dp(6);
        calls.addView(videoPreview, videoLp);
        list.addView(calls, TelegyouUi.matchWrap());

        list.addView(TelegyouUi.section(c, TelegyouLang.t("Нижняя панель")));
        final LinearLayout tabsCard = TelegyouUi.card(c);
        final int tabStyle = TelegyouExpressive.tabsStyle();
        tabsCard.addView(new TelegyouUi.SwitchRow(c, TelegyouLang.t("Сегменты Material 3"), TelegyouLang.t("Выбранная вкладка выделяется цветом и формой"), tabStyle == 0,
                new TelegyouUi.OnBool() { @Override public void on(boolean v) { if (v) { TelegyouExpressive.setTabsStyle(0); refreshTabs(); } } }));
        tabsCard.addView(TelegyouUi.divider(c));
        tabsCard.addView(new TelegyouUi.SwitchRow(c, TelegyouLang.t("Стеклянные карточки"), TelegyouLang.t("Более компактные прямоугольные вкладки"), tabStyle == 1,
                new TelegyouUi.OnBool() { @Override public void on(boolean v) { if (v) { TelegyouExpressive.setTabsStyle(1); refreshTabs(); } } }));
        tabsCard.addView(TelegyouUi.divider(c));
        tabsCard.addView(new TelegyouUi.SwitchRow(c, TelegyouLang.t("Стандартная панель Telegram"), TelegyouLang.t("Вернуть оформление Telegram"), tabStyle == 2,
                new TelegyouUi.OnBool() { @Override public void on(boolean v) { if (v) { TelegyouExpressive.setTabsStyle(2); refreshTabs(); } } }));
        if (tabStyle == 0) {
            tabsCard.addView(TelegyouUi.divider(c));
            int size = TelegyouExpressive.panelSize();
            tabsCard.addView(TelegyouUi.arrowRow(c, TelegyouLang.t("Размер панели"),
                    TelegyouLang.t(size == 0 ? "Компактная" : size == 1 ? "Обычная" : "Крупная"),
                    () -> { TelegyouExpressive.cyclePanelSize(); refreshTabs(); }));
        }
        list.addView(tabsCard);

        list.addView(TelegyouUi.section(c, TelegyouLang.t("Размытие при движении")));
        final LinearLayout blurCard = TelegyouUi.card(c);
        blurCard.addView(new TelegyouUi.SwitchRow(c, TelegyouLang.t("Включить размытие"),
                TelegyouLang.t("Лёгкий эффект только при быстрой прокрутке. По умолчанию выключен."),
                org.telegram.messenger.TelegyouMotionBlur.enabled(), new TelegyouUi.OnBool() {
                    @Override public void on(boolean v) {
                        org.telegram.messenger.TelegyouMotionBlur.setEnabled(v);
                        rebuild();
                    }
                }));
        blurCard.addView(TelegyouUi.divider(c));
        blurCard.addView(new TelegyouUi.SwitchRow(c, TelegyouLang.t("Список чатов"), "",
                (org.telegram.messenger.TelegyouMotionBlur.scopes() & org.telegram.messenger.TelegyouMotionBlur.LIST) != 0,
                new TelegyouUi.OnBool() { @Override public void on(boolean v) { org.telegram.messenger.TelegyouMotionBlur.setScope(org.telegram.messenger.TelegyouMotionBlur.LIST, v); } }));
        blurCard.addView(TelegyouUi.divider(c));
        blurCard.addView(new TelegyouUi.SwitchRow(c, TelegyouLang.t("Внутри чатов"), "",
                (org.telegram.messenger.TelegyouMotionBlur.scopes() & org.telegram.messenger.TelegyouMotionBlur.CHATS) != 0,
                new TelegyouUi.OnBool() { @Override public void on(boolean v) { org.telegram.messenger.TelegyouMotionBlur.setScope(org.telegram.messenger.TelegyouMotionBlur.CHATS, v); } }));
        LinearLayout strengthBox = new LinearLayout(c);
        strengthBox.setOrientation(LinearLayout.VERTICAL);
        strengthBox.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(14), TelegyouUi.dp(18), TelegyouUi.dp(12));
        final TextView strengthLabel = TelegyouUi.text(c, TelegyouLang.t("Сила размытия") + ": " + org.telegram.messenger.TelegyouMotionBlur.strength(), 14, Color.WHITE, true);
        strengthBox.addView(strengthLabel);
        SeekBar strength = TelegyouUi.slider(c);
        strength.setMax(9);
        strength.setProgress(org.telegram.messenger.TelegyouMotionBlur.strength() - 1);
        strength.setContentDescription(TelegyouLang.t("Сила размытия"));
        strength.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int value = progress + 1;
                org.telegram.messenger.TelegyouMotionBlur.setStrength(value);
                strengthLabel.setText(TelegyouLang.t("Сила размытия") + ": " + value);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        strengthBox.addView(strength, TelegyouUi.matchWrap());
        blurCard.addView(strengthBox);
        list.addView(blurCard, TelegyouUi.matchWrap());
        list.addView(TelegyouUi.note(c, TelegyouLang.t("На Android 12 и новее эффект работает только для видимых элементов списка; более ранние версии его пропускают, чтобы не нагружать устройство.")));

        LinearLayout.LayoutParams np = TelegyouUi.matchWrap();
        np.topMargin = TelegyouUi.dp(14);
        list.addView(TelegyouUi.note(c, TelegyouLang.t("Выбранный стиль действует в чатах, списке и вкладках. Экраны мода и плагины всегда в стиле Telegyou.")), np);
    }

    private void refreshTabs() {
        if (getParentLayout() != null) getParentLayout().rebuildAllFragmentViews(false, false);
        rebuild();
    }

    /** Страница «Расшифровка»: спрашивать / Telegram / Telegyou. */
    public static class Voice extends TelegyouPage {

        @Override
        protected String pageTitle() {
            return TelegyouLang.t("Расшифровка");
        }

        public static String shortStatus() {
            int m = org.telegram.messenger.TelegyouTranscribe.mode();
            return m == org.telegram.messenger.TelegyouTranscribe.LOCAL ? TelegyouLang.t("Бесплатно")
                    : m == org.telegram.messenger.TelegyouTranscribe.TELEGRAM ? "Telegram" : TelegyouLang.t("Спрашивать");
        }

        private void row(Context c, LinearLayout card, final int mode, String title, String sub) {
            card.addView(new TelegyouUi.SwitchRow(c, title, sub, org.telegram.messenger.TelegyouTranscribe.mode() == mode, new TelegyouUi.OnBool() {
                @Override
                public void on(boolean v) {
                    org.telegram.messenger.TelegyouTranscribe.setMode(v ? mode : org.telegram.messenger.TelegyouTranscribe.ASK);
                    rebuild();
                }
            }));
        }

        @Override
        protected void build(Context c, LinearLayout list) {
            LinearLayout card = TelegyouUi.card(c);
            row(c, card, org.telegram.messenger.TelegyouTranscribe.LOCAL, TelegyouLang.t("Всегда Telegyou (бесплатно)"),
                    TelegyouLang.t("Распознавание прямо на телефоне, без Premium"));
            card.addView(TelegyouUi.divider(c));
            row(c, card, org.telegram.messenger.TelegyouTranscribe.TELEGRAM, TelegyouLang.t("Всегда Telegram"),
                    TelegyouLang.t("Серверная расшифровка: Premium или пробные попытки"));
            list.addView(card);
            list.addView(TelegyouUi.note(c, TelegyouLang.t("Если оба выключены — при нажатии «Расшифровать» появится меню выбора.")));
        }
    }
}
