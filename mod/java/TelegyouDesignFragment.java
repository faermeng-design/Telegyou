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

    private static void styleSurface(View view) {
        if (view == null || !TelegyouExpressive.design()) return;
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(TelegyouExpressive.surfaceContainer(Theme.isCurrentThemeDark()));
        bg.setCornerRadius(TelegyouUi.dp(24));
        view.setBackground(bg);
        view.setElevation(0f);
    }

    private int primaryTextColor() {
        return TelegyouExpressive.design() ? TelegyouExpressive.onSurface(Theme.isCurrentThemeDark()) : Color.WHITE;
    }

    private int secondaryTextColor() {
        return TelegyouExpressive.design() ? TelegyouExpressive.onSurfaceVariant(Theme.isCurrentThemeDark()) : 0x99FFFFFF;
    }

    private View designOption(Context c, final String mode, String title, String sub, String icon, boolean on) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.START);
        box.setPadding(TelegyouUi.dp(20), TelegyouUi.dp(18), TelegyouUi.dp(18), TelegyouUi.dp(18));
        if (on) {
            box.setBackground(TelegyouUi.accentGrad(24));
        } else if (TelegyouExpressive.design()) {
            android.graphics.drawable.GradientDrawable surface = new android.graphics.drawable.GradientDrawable();
            surface.setColor(TelegyouExpressive.surfaceContainerLow());
            surface.setCornerRadius(TelegyouUi.dp(24));
            box.setBackground(surface);
            box.setElevation(0f);
        } else {
            box.setBackground(TelegyouUi.glass(24));
        }
        boolean m3 = TelegyouExpressive.design();
        boolean dark = Theme.isCurrentThemeDark();
        int onAccent = m3 ? TelegyouExpressive.onM3Accent(dark) : TelegyouTheme.onAccent();
        int primaryText = on ? onAccent : (m3
                ? TelegyouExpressive.onSurface(dark) : Color.WHITE);
        int secondaryText = on ? TelegyouUi.withAlpha(onAccent, 210) : (m3
                ? TelegyouExpressive.onSurfaceVariant(dark) : 0x99FFFFFF);
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        View ic = TelegyouUi.iconBox(c, icon, 40);
        row.addView(ic);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tl.leftMargin = TelegyouUi.dp(14);
        row.addView(TelegyouUi.textRaw(c, title, 18, primaryText, true), tl);
        if (on) {
            row.addView(new TelegyouUi.Icon(c, TelegyouUi.CHECK, onAccent, false),
                    new LinearLayout.LayoutParams(TelegyouUi.dp(24), TelegyouUi.dp(24)));
        }
        box.addView(row);
        LinearLayout.LayoutParams sl = TelegyouUi.matchWrap();
        sl.topMargin = TelegyouUi.dp(10);
        box.addView(TelegyouUi.textRaw(c, sub, 13.5f, secondaryText, false), sl);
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
            styleSurface(swCard);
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
        styleSurface(phoneThemeCard);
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
        styleSurface(phoneColorCard);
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
        styleSurface(themeButton);
        themeButton.setOrientation(LinearLayout.HORIZONTAL);
        themeButton.setGravity(Gravity.CENTER_VERTICAL);
        themeButton.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(16), TelegyouUi.dp(18), TelegyouUi.dp(16));
        themeButton.addView(TelegyouUi.iconBox(c, TelegyouUi.STAR, 38));
        LinearLayout themeText = new LinearLayout(c);
        themeText.setOrientation(LinearLayout.VERTICAL);
        TextView themeTitle = TelegyouUi.text(c, TelegyouLang.t("Открыть настройки темы"), 16, primaryTextColor(), true);
        TextView themeSub = TelegyouUi.text(c, TelegyouLang.t("Выбрать тему и режим по системе"), 12, secondaryTextColor(), false);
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

        list.addView(TelegyouUi.section(c, TelegyouLang.t("Нижняя панель")));
        final LinearLayout tabsCard = TelegyouUi.card(c);
        styleSurface(tabsCard);
        int tabStyle = TelegyouExpressive.tabsStyle();
        addPanelChoice(c, tabsCard, tabStyle, 0, "Капсула", "Плавающая панель с подвижным выделением");
        addPanelChoice(c, tabsCard, tabStyle, 1, "Карточки", "Более компактные скруглённые вкладки");
        addPanelChoice(c, tabsCard, tabStyle, 2, "Стандартная панель Telegram", "Исходное оформление");
        list.addView(tabsCard);

        list.addView(TelegyouUi.section(c, TelegyouLang.t("Размытие при движении")));
        final LinearLayout blurCard = TelegyouUi.card(c);
        styleSurface(blurCard);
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
        final TextView strengthLabel = TelegyouUi.text(c, TelegyouLang.t("Сила размытия") + ": " + org.telegram.messenger.TelegyouMotionBlur.strength(), 14, primaryTextColor(), true);
        strengthBox.addView(strengthLabel);
        SeekBar strength = new TelegyouSlider(c);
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

    private void addPanelChoice(Context c, LinearLayout card, int selected, int value, String title, String info) {
        if (card.getChildCount() > 0) card.addView(TelegyouUi.divider(c));
        android.widget.RadioButton choice = new android.widget.RadioButton(c);
        choice.setChecked(selected == value);
        choice.setText(TelegyouLang.t(title));
        choice.setTextSize(16);
        choice.setTextColor(primaryTextColor());
        choice.setButtonTintList(android.content.res.ColorStateList.valueOf(
                TelegyouExpressive.design() ? TelegyouExpressive.m3Accent(Theme.isCurrentThemeDark()) : TelegyouTheme.accent()));
        choice.setMinHeight(TelegyouUi.dp(56));
        choice.setPaddingRelative(TelegyouUi.dp(10), TelegyouUi.dp(6), TelegyouUi.dp(12), TelegyouUi.dp(6));
        choice.setContentDescription(TelegyouLang.t(title) + ". " + TelegyouLang.t(info));
        choice.setOnClickListener(v -> {
            if (value == TelegyouExpressive.tabsStyle()) return;
            TelegyouUi.tick(v);
            TelegyouExpressive.setTabsStyle(value);
            refreshTabs();
        });
        LinearLayout.LayoutParams lp = TelegyouUi.matchWrap();
        lp.setMarginStart(TelegyouUi.dp(12));
        card.addView(choice, lp);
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
            styleSurface(card);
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
