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

    private String initialSection;

    public TelegyouDesignFragment() { }

    public TelegyouDesignFragment(String section) { initialSection = section; }

    private interface SnowValue { void set(float value); }

    private void addSnowSlider(Context c, LinearLayout card, String title, float min, float max, float initial, String suffix, SnowValue setter) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(12), TelegyouUi.dp(18), TelegyouUi.dp(10));
        TextView label = TelegyouUi.text(c, title + ": " + String.format(java.util.Locale.getDefault(), "%.1f", initial) + suffix, 14, Color.WHITE, true);
        box.addView(label);
        SeekBar seek = new SeekBar(c);
        seek.setMax(100);
        seek.setProgress(Math.round((initial - min) * 100f / (max - min)));
        seek.setContentDescription(title);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser) return;
                float value = min + (max - min) * progress / 100f;
                setter.set(value);
                label.setText(title + ": " + String.format(java.util.Locale.getDefault(), "%.1f", value) + suffix);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        box.addView(seek, TelegyouUi.matchWrap());
        card.addView(box);
    }

    private void chooseGarlandColor(final int slot) {
        final int[] colors = {0xFFFF3B3B, 0xFF33E06A, 0xFF3D7BFF, 0xFFFFD54F, 0xFFBA68C8, 0xFFFFFFFF};
        CharSequence[] labels = {"Красный", "Зелёный", "Синий", "Жёлтый", "Фиолетовый", "Белый"};
        try {
            org.telegram.ui.ActionBar.AlertDialog.Builder dialog = new org.telegram.ui.ActionBar.AlertDialog.Builder(getParentActivity());
            dialog.setTitle(TelegyouLang.t("Цвет лампочек"));
            dialog.setItems(labels, (d, which) -> {
                org.telegram.ui.TelegyouGarland.setBulbColor(slot, colors[which]);
                rebuild();
            });
            showDialog(dialog.create());
        } catch (Throwable ignored) { }
    }

    private String garlandColorLabel(int slot) {
        return String.format(java.util.Locale.ROOT, "#%06X", org.telegram.ui.TelegyouGarland.bulbColor(slot) & 0xFFFFFF);
    }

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
                TelegyouLang.t("Цвета как в Android"),
                TelegyouLang.t("Использовать динамическую палитру телефона (Material You)"),
                TelegyouTheme.accentAuto(), new TelegyouUi.OnBool() {
                    @Override public void on(boolean enabled) {
                        TelegyouTheme.setAccentAuto(enabled);
                        Theme.refreshThemeColors();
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

        list.addView(TelegyouUi.section(c, TelegyouLang.t("Гирлянда")));
        LinearLayout garlandCard = TelegyouUi.card(c);
        garlandCard.setTag("garland");
        garlandCard.addView(new TelegyouUi.SwitchRow(c, TelegyouLang.t("Показывать гирлянду"),
                TelegyouLang.t("Тонкий провод с подвесными огоньками над панелью и на страницах мода"),
                TelegyouGarland.isOn(), new TelegyouUi.OnBool() {
                    @Override public void on(boolean enabled) { TelegyouGarland.setOn(enabled); }
                }));
        garlandCard.addView(TelegyouUi.divider(c));
        garlandCard.addView(TelegyouUi.arrowRow(c, TelegyouLang.t("Разместить гирлянду"), TelegyouLang.t("Добавить и переместить свою"), new TelegyouUi.OnClick() {
            @Override public void run() { presentFragment(new TelegyouGarlandEditorFragment()); }
        }));
        garlandCard.addView(TelegyouUi.divider(c));
        View garlandOne = TelegyouUi.arrowRow(c, TelegyouLang.t("Цвет гирлянды 1"), garlandColorLabel(0), new TelegyouUi.OnClick() {
            @Override public void run() { chooseGarlandColor(0); }
        });
        garlandCard.addView(garlandOne);
        garlandCard.addView(TelegyouUi.divider(c));
        View garlandTwo = TelegyouUi.arrowRow(c, TelegyouLang.t("Цвет гирлянды 2"), garlandColorLabel(1), new TelegyouUi.OnClick() {
            @Override public void run() { chooseGarlandColor(1); }
        });
        garlandCard.addView(garlandTwo);
        garlandCard.addView(TelegyouUi.divider(c));
        View garlandThree = TelegyouUi.arrowRow(c, TelegyouLang.t("Цвет гирлянды 3"), garlandColorLabel(2), new TelegyouUi.OnClick() {
            @Override public void run() { chooseGarlandColor(2); }
        });
        garlandCard.addView(garlandThree);
        list.addView(garlandCard);

        list.addView(TelegyouUi.section(c, TelegyouLang.t("Нижняя панель")));
        final LinearLayout tabsCard = TelegyouUi.card(c);
        final int tabStyle = TelegyouExpressive.tabsStyle();
        tabsCard.addView(new TelegyouUi.SwitchRow(c, TelegyouLang.t("Стеклянная капсула"), TelegyouLang.t("Плавающая панель с мягким выделением вкладки"), tabStyle == 0,
                new TelegyouUi.OnBool() { @Override public void on(boolean v) { if (v) { TelegyouExpressive.setTabsStyle(0); refreshTabs(); } } }));
        tabsCard.addView(TelegyouUi.divider(c));
        tabsCard.addView(new TelegyouUi.SwitchRow(c, TelegyouLang.t("Стеклянные карточки"), TelegyouLang.t("Более компактные прямоугольные вкладки"), tabStyle == 1,
                new TelegyouUi.OnBool() { @Override public void on(boolean v) { if (v) { TelegyouExpressive.setTabsStyle(1); refreshTabs(); } } }));
        tabsCard.addView(TelegyouUi.divider(c));
        tabsCard.addView(new TelegyouUi.SwitchRow(c, TelegyouLang.t("Стандартная панель Telegram"), TelegyouLang.t("Вернуть оформление Telegram"), tabStyle == 2,
                new TelegyouUi.OnBool() { @Override public void on(boolean v) { if (v) { TelegyouExpressive.setTabsStyle(2); refreshTabs(); } } }));
        list.addView(tabsCard);

        LinearLayout checkCard = TelegyouUi.card(c);
        LinearLayout checkBox = new LinearLayout(c);
        checkBox.setOrientation(LinearLayout.VERTICAL);
        checkBox.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(14), TelegyouUi.dp(18), TelegyouUi.dp(10));
        final TextView checkLabel = TelegyouUi.text(c, TelegyouLang.t("Контраст прочитанных галочек") + ": " + Math.round(TelegyouExpressive.readCheckDarkness()) + "%", 14, Color.WHITE, true);
        checkBox.addView(checkLabel);
        SeekBar checkSeek = new SeekBar(c);
        checkSeek.setMax(100);
        checkSeek.setProgress(Math.round(TelegyouExpressive.readCheckDarkness()));
        checkSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    TelegyouExpressive.setReadCheckDarkness(progress);
                    checkLabel.setText(TelegyouLang.t("Контраст прочитанных галочек") + ": " + progress + "%");
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        checkBox.addView(checkSeek, TelegyouUi.matchWrap());
        checkCard.addView(checkBox);
        list.addView(checkCard);

        list.addView(TelegyouUi.section(c, TelegyouLang.t("Снег")));
        LinearLayout snowCard = TelegyouUi.card(c);
        snowCard.setTag("snow");
        snowCard.addView(new TelegyouUi.SwitchRow(c,
                TelegyouLang.t("Показывать снег"),
                TelegyouLang.t("Включить или выключить снежинки и сугроб у поля ввода"),
                org.telegram.ui.TelegyouSnow.isOn(), new TelegyouUi.OnBool() {
                    @Override public void on(boolean enabled) {
                        org.telegram.ui.TelegyouSnow.setOn(enabled);
                        rebuild();
                    }
                }));
        snowCard.addView(TelegyouUi.divider(c));
        View chatSnowRow = new TelegyouUi.SwitchRow(c, TelegyouLang.t("Снег на списке чатов"),
                TelegyouLang.t("Тонкий слой по верхнему краю строк; по умолчанию включён и не перехватывает касания"),
                org.telegram.ui.TelegyouSnow.chatListSnowEnabled(), new TelegyouUi.OnBool() {
                    @Override public void on(boolean enabled) { org.telegram.ui.TelegyouSnow.setChatListSnowEnabled(enabled); }
                });
        snowCard.addView(chatSnowRow);
        snowCard.addView(TelegyouUi.divider(c));
        addSnowSlider(c, snowCard, TelegyouLang.t("Скорость снега"), 0.25f, 2.5f,
                org.telegram.ui.TelegyouSnow.snowSpeed(), "×", org.telegram.ui.TelegyouSnow::setSnowSpeed);
        snowCard.addView(TelegyouUi.divider(c));
        addSnowSlider(c, snowCard, TelegyouLang.t("Размер снежинок"), 0.5f, 2.5f,
                org.telegram.ui.TelegyouSnow.snowSize(), "×", org.telegram.ui.TelegyouSnow::setSnowSize);
        snowCard.addView(TelegyouUi.divider(c));
        addSnowSlider(c, snowCard, TelegyouLang.t("Интенсивность снегопада"), 0.15f, 1f,
                org.telegram.ui.TelegyouSnow.snowIntensity(), "×", org.telegram.ui.TelegyouSnow::setSnowIntensity);
        list.addView(snowCard);

        list.addView(TelegyouUi.section(c, TelegyouLang.t("Время сообщений")));
        LinearLayout timeCard = TelegyouUi.card(c);
        timeCard.setTag("time");
        View secondsRow = new TelegyouUi.SwitchRow(c, TelegyouLang.t("Показывать секунды"),
                TelegyouLang.t("Время отправки и отметки прочтения, где Telegram показывает время"),
                org.telegram.messenger.TelegyouTimeFormat.secondsEnabled(), new TelegyouUi.OnBool() {
                    @Override public void on(boolean enabled) { org.telegram.messenger.TelegyouTimeFormat.setSecondsEnabled(enabled); }
                });
        timeCard.addView(secondsRow);
        list.addView(timeCard);
        list.addView(TelegyouUi.note(c, TelegyouLang.t("Зажмите любую строку настройки или заголовок ползунка на 5 секунд, чтобы скопировать ссылку на этот пункт. Отправьте её человеку; нажатие откроет экран в Telegyou.")));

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
        SeekBar strength = new SeekBar(c);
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

        list.addView(TelegyouUi.section(c, TelegyouLang.t("Уведомление о наборе")));
        LinearLayout typingPosition = TelegyouUi.card(c);
        typingPosition.addView(new TelegyouUi.SwitchRow(c, TelegyouLang.t("Показывать сверху"), "", TelegyouTyping.position() == 0,
                new TelegyouUi.OnBool() { @Override public void on(boolean v) { if (v) { TelegyouTyping.setPosition(0); rebuild(); } } }));
        typingPosition.addView(TelegyouUi.divider(c));
        typingPosition.addView(new TelegyouUi.SwitchRow(c, TelegyouLang.t("Показывать снизу"), "", TelegyouTyping.position() == 1,
                new TelegyouUi.OnBool() { @Override public void on(boolean v) { if (v) { TelegyouTyping.setPosition(1); rebuild(); } } }));
        list.addView(typingPosition);

        LinearLayout.LayoutParams np = TelegyouUi.matchWrap();
        np.topMargin = TelegyouUi.dp(14);
        list.addView(TelegyouUi.note(c, TelegyouLang.t("Выбранный стиль действует в чатах, списке и вкладках. Экраны мода и плагины всегда в стиле Telegyou.")), np);
        if (initialSection != null) {
            final String section = initialSection;
            initialSection = null;
            list.post(() -> {
                View target = list.findViewWithTag(section);
                if (target != null && scroll != null) scroll.smoothScrollTo(0, target.getTop());
            });
        }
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
