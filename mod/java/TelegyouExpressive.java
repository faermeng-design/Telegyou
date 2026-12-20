package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.SparseIntArray;
import android.view.View;
import android.view.ViewOutlineProvider;

import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.DialogCell;

/**
 * Telegyou: Material 3 Expressive в окнах Telegram (чаты, список, нижняя панель, ввод).
 * Можно переключить на Glassmorphism или выключить в настройках дизайна.
 */
public class TelegyouExpressive {
    private static final android.graphics.Typeface MEDIUM_TYPEFACE =
            android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL);

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("telegyou_theme", Context.MODE_PRIVATE);
    }

    /** Тумблер «Дизайн в окнах Telegram» (без учёта режима Glassmorphism). */
    public static boolean designRaw() {
        try {
            return prefs().getBoolean("design_on", true);
        } catch (Throwable t) {
            return true;
        }
    }

    /** Общий переключатель «Дизайн Telegyou» (активен в режиме M3 Expressive). */
    // design() вызывается при каждом запросе цвета темы, поэтому значение кэшируется
    // и пересчитывается только после смены дизайна (TelegyouDesignSwitch.version).
    private static volatile int designVer = Integer.MIN_VALUE;
    private static volatile boolean designOn;
    private static volatile boolean migrated;

    public static boolean design() {
        if (ApplicationLoader.applicationContext == null) {
            return false;
        }
        int v = TelegyouDesignSwitch.version;
        if (designVer != v) {
            try {
                SharedPreferences p = prefs();
                if (!migrated) {
                    migrated = true;
                    if (!p.getBoolean("m3e_fix_v2", false)) {
                        SharedPreferences.Editor ed = p.edit().putBoolean("m3e_fix_v2", true);
                        if (TelegyouDesignSwitch.EXPRESSIVE.equals(p.getString("design_mode", TelegyouDesignSwitch.EXPRESSIVE))) {
                            ed.putBoolean("design_on", true);
                        }
                        ed.apply();
                    }
                }
                boolean on = TelegyouDesignSwitch.expressive() && p.getBoolean("design_on", true);
                designOn = on;
                designVer = v;
            } catch (Throwable t) {
                return false;
            }
        }
        return designOn;
    }

    public static void setDesign(boolean on) {
        try {
            prefs().edit().putBoolean("design_on", on).apply();
        } catch (Throwable ignored) {
        }
        TelegyouDesignSwitch.version++;
        changed();
    }

    /** Карточки Material 3 Expressive в списке чатов. */
    private static volatile int cardsVersion = Integer.MIN_VALUE;
    private static volatile boolean cardsEnabled;

    public static boolean cards() {
        if (!design()) return false;
        int v = TelegyouDesignSwitch.version;
        if (cardsVersion != v) {
            try {
                cardsEnabled = prefs().getBoolean("m3_cards", true);
                cardsVersion = v;
            } catch (RuntimeException e) {
                return true;
            }
        }
        return cardsEnabled;
    }

    public static void setCards(boolean on) {
        try {
            prefs().edit().putBoolean("m3_cards", on).apply();
        } catch (Throwable ignored) {
        }
        TelegyouDesignSwitch.version++;
        changed();
    }

    private static void changed() {
    }

    // ---- поле ввода и кнопки ----

    public static int inputAccent() {
        int custom = TelegyouColors.get(TelegyouColors.SEND);
        if (custom != 0) {
            return custom;
        }
        return design() ? TelegyouTheme.accent() : Theme.getColor(Theme.key_chat_messagePanelSend);
    }

    public static int inputOnAccent() {
        int custom = TelegyouColors.get(TelegyouColors.SEND);
        if (custom != 0) {
            return ColorUtils.calculateLuminance(custom) > 0.45 ? 0xFF111111 : 0xFFFFFFFF;
        }
        return design() ? TelegyouTheme.onAccent() : Color.WHITE;
    }

    public static int inputPanelBg(boolean isDark) {
        int acc = TelegyouTheme.accent();
        return isDark
                ? ColorUtils.blendARGB(0xFF202029, acc, 0.09f)
                : ColorUtils.blendARGB(0xFFECEAF4, acc, 0.06f);
    }

    public static int inputPanelStroke(boolean isDark) {
        int acc = TelegyouTheme.accent();
        return isDark
                ? ColorUtils.setAlphaComponent(ColorUtils.blendARGB(0xFF424250, acc, 0.18f), 90)
                : ColorUtils.setAlphaComponent(ColorUtils.blendARGB(0xFFBDBAD0, acc, 0.16f), 90);
    }

    public static int topPanelBg(boolean isDark) {
        int acc = TelegyouTheme.accent();
        return isDark
                ? ColorUtils.blendARGB(0xFF17171F, acc, 0.08f)
                : ColorUtils.blendARGB(0xFFF3F1F9, acc, 0.05f);
    }

    public static int topPanelStroke(boolean isDark) {
        int acc = TelegyouTheme.accent();
        return isDark
                ? ColorUtils.setAlphaComponent(ColorUtils.blendARGB(0xFF3A3A48, acc, 0.16f), 80)
                : ColorUtils.setAlphaComponent(ColorUtils.blendARGB(0xFFC8C5D8, acc, 0.14f), 85);
    }

    // ---- чаты: пузыри сообщений (Material 3) ----

    /** Исходящий пузырь в стиле Material 3 primaryContainer (с уважением к TelegyouColors). */
    public static int outBubble() {
        int custom = TelegyouColors.get(TelegyouColors.OUT);
        if (custom != 0) {
            return custom;
        }
        if (!design()) {
            return Theme.getColor(Theme.key_chat_outBubble);
        }
        return m3OutBubble(dark());
    }

    /** M3-цвет исходящего пузыря без обращения к Theme.getColor (безопасно внутри расчёта цветов темы). */
    private static int m3OutBubble(boolean isDark) {
        int custom = TelegyouColors.get(TelegyouColors.OUT);
        if (custom != 0) {
            return custom;
        }
        int acc = TelegyouTheme.accent();
        return isDark
                ? ColorUtils.blendARGB(0xFF1F1A2E, acc, 0.44f)
                : ColorUtils.blendARGB(0xFFF3EEFF, acc, 0.26f);
    }

    /** Входящий пузырь в стиле Material 3 surfaceContainerHigh (с уважением к TelegyouColors). */
    public static int inBubble() {
        int custom = TelegyouColors.get(TelegyouColors.IN);
        if (custom != 0) {
            return custom;
        }
        if (!design()) {
            return Theme.getColor(Theme.key_chat_inBubble);
        }
        return m3InBubble(dark());
    }

    private static int m3InBubble(boolean isDark) {
        int custom = TelegyouColors.get(TelegyouColors.IN);
        if (custom != 0) {
            return custom;
        }
        int acc = TelegyouTheme.accent();
        return isDark
                ? ColorUtils.blendARGB(0xFF21212A, acc, 0.08f)
                : ColorUtils.blendARGB(0xFFECEBF3, acc, 0.06f);
    }

    /** В Material 3 тени пузырей заменены чистой тональной глубиной. */
    public static int outBubbleShadow() {
        if (!design()) {
            return Theme.getColor(Theme.key_chat_outBubbleShadow);
        }
        return 0;
    }

    public static int inBubbleShadow() {
        if (!design()) {
            return Theme.getColor(Theme.key_chat_inBubbleShadow);
        }
        return 0;
    }

    /** Внешний радиус пузыря (dp) в стиле M3 Expressive (22dp). */
    public static int bubbleRadiusDp() {
        return design() ? Math.max(22, SharedConfig.bubbleRadius) : SharedConfig.bubbleRadius;
    }

    public static float bubbleRadius(float sizeDp) {
        return Math.max(AndroidUtilities.dp(22), sizeDp * 0.5f);
    }

    // ---- цвета ролей Material 3 для всего приложения и чатов ----

    public static int m3Accent(boolean isDark) {
        int acc = TelegyouTheme.accent();
        if (!isDark && ColorUtils.calculateLuminance(acc) > 0.82) {
            return 0xFF6750A4;
        }
        return acc;
    }

    public static int onM3Accent(boolean isDark) {
        return ColorUtils.calculateLuminance(m3Accent(isDark)) > 0.45 ? 0xFF111111 : 0xFFFFFFFF;
    }

    private static int primaryReadable(boolean isDark) {
        int acc = m3Accent(isDark);
        return isDark
                ? ColorUtils.blendARGB(acc, 0xFFFFFFFF, 0.24f)
                : ColorUtils.blendARGB(acc, 0xFF000000, 0.16f);
    }

    private static int onContainer(int container) {
        return ColorUtils.calculateLuminance(container) > 0.42 ? 0xFF1B1826 : 0xFFF4F1FA;
    }

    public static int onSurface(boolean isDark) {
        return isDark ? 0xFFF2EFF7 : 0xFF1D1B20;
    }

    public static int onSurfaceVariant(boolean isDark) {
        return isDark ? 0xFFC7C2D0 : 0xFF49454F;
    }

    public static int chatSurface(boolean isDark) {
        int acc = m3Accent(isDark);
        return isDark
                ? ColorUtils.blendARGB(0xFF0E0E13, acc, 0.05f)
                : ColorUtils.blendARGB(0xFFF6F3FC, acc, 0.05f);
    }

    /** Переопределение ролей цветов Telegram для M3 Expressive (если пользователь не задал свой цвет в TelegyouColors). */
    private static volatile android.util.SparseBooleanArray overrideKeySet;

    /** Ключи, которые меняет overrideThemeColor (остальные отсекаются сразу, без расчётов). */
    private static boolean isOverrideKey(int key) {
        android.util.SparseBooleanArray k = overrideKeySet;
        if (k == null) {
            k = new android.util.SparseBooleanArray();
            for (int x : overrideKeys()) {
                k.put(x, true);
            }
            overrideKeySet = k;
        }
        return k.get(key, false);
    }

    /** Список строится лениво (не в static-поле), чтобы не зависеть от порядка инициализации класса Theme. */
    private static int[] overrideKeys() {
        return new int[]{
            // Глобальные поверхности и шапка M3 Expressive
            Theme.key_windowBackgroundWhite, Theme.key_windowBackgroundGray, Theme.key_windowBackgroundGrayShadow,
            Theme.key_graySection, Theme.key_graySectionText,
            Theme.key_actionBarDefault, Theme.key_actionBarDefaultTitle, Theme.key_actionBarDefaultSubtitle,
            Theme.key_actionBarDefaultIcon, Theme.key_actionBarDefaultSearch, Theme.key_actionBarDefaultSearchPlaceholder,
            Theme.key_actionBarDefaultSubmenuBackground, Theme.key_actionBarDefaultSubmenuItem,
            Theme.key_actionBarDefaultSubmenuItemIcon, Theme.key_actionBarDefaultSubmenuSeparator,
            Theme.key_actionBarActionModeDefault, Theme.key_actionBarActionModeDefaultTop, Theme.key_actionBarActionModeDefaultIcon,
            Theme.key_actionBarTabActiveText, Theme.key_actionBarTabUnactiveText, Theme.key_actionBarTabLine, Theme.key_actionBarTabSelector,
            // Диалоги, листы и тексты интерфейса
            Theme.key_dialogBackground, Theme.key_dialogBackgroundGray, Theme.key_dialogTextBlack, Theme.key_dialogTextGray2,
            Theme.key_dialogTextBlue, Theme.key_dialogTextBlue2, Theme.key_dialogButton, Theme.key_dialogIcon,
            Theme.key_windowBackgroundWhiteBlackText, Theme.key_windowBackgroundWhiteGrayText, Theme.key_windowBackgroundWhiteGrayText2,
            Theme.key_windowBackgroundWhiteGrayIcon, Theme.key_windowBackgroundWhiteValueText,
            Theme.key_windowBackgroundWhiteBlueText, Theme.key_windowBackgroundWhiteBlueText4, Theme.key_windowBackgroundWhiteBlueHeader,
            // Список чатов, боковое меню, вкладки и FAB
            Theme.key_chats_name, Theme.key_chats_nameArchived, Theme.key_chats_message, Theme.key_chats_message_threeLines,
            Theme.key_chats_messageArchived, Theme.key_chats_date, Theme.key_chats_sentCheck, Theme.key_chats_sentReadCheck,
            Theme.key_chats_unreadCounter, Theme.key_chats_unreadCounterText, Theme.key_chats_unreadCounterMuted,
            Theme.key_chats_tabUnreadActiveBackground, Theme.key_chats_tabUnreadUnactiveBackground,
            Theme.key_chats_actionBackground, Theme.key_chats_actionPressedBackground, Theme.key_chats_actionIcon,
            Theme.key_chats_menuBackground, Theme.key_chats_menuItemText, Theme.key_chats_menuItemIcon,
            Theme.key_featuredStickers_addButton, Theme.key_featuredStickers_addButtonPressed, Theme.key_featuredStickers_buttonText,
            Theme.key_telegram_color, Theme.key_glass_tabSelected, Theme.key_glass_tabSelectedText, Theme.key_glass_tabUnselected,
            // Переключатели, чекбоксы, радио и разделители
            Theme.key_switchTrackChecked, Theme.key_switch2TrackChecked,
            Theme.key_checkbox, Theme.key_checkboxCheck,
            Theme.key_checkboxSquareBackground, Theme.key_checkboxSquareCheck,
            Theme.key_dialogCheckboxSquareBackground, Theme.key_dialogCheckboxSquareCheck,
            Theme.key_radioBackgroundChecked, Theme.key_dialogRadioBackgroundChecked,
            Theme.key_divider, Theme.key_listSelector, Theme.key_settings_listSelector,
            // Чаты и пузыри сообщений
            Theme.key_chat_outBubble, Theme.key_chat_outBubbleSelected,
            Theme.key_chat_outBubbleGradient1, Theme.key_chat_outBubbleGradient2, Theme.key_chat_outBubbleGradient3,
            Theme.key_chat_outBubbleShadow, Theme.key_chat_inBubbleShadow,
            Theme.key_chat_messageTextOut, Theme.key_chat_outTimeText, Theme.key_chat_outSentCheck, Theme.key_chat_outSentCheckRead,
            Theme.key_chat_outReplyLine, Theme.key_chat_outReplyNameText, Theme.key_chat_outReplyMessageText, Theme.key_chat_messageLinkOut,
            Theme.key_chat_inBubble, Theme.key_chat_inBubbleSelected,
            Theme.key_chat_messageTextIn, Theme.key_chat_inTimeText,
            Theme.key_chat_inReplyLine, Theme.key_chat_inReplyNameText, Theme.key_chat_inReplyMessageText, Theme.key_chat_messageLinkIn,
            Theme.key_chat_messagePanelBackground, Theme.key_chat_messagePanelText, Theme.key_chat_messagePanelHint, Theme.key_chat_messagePanelIcons,
            Theme.key_chat_messagePanelSend, Theme.key_chat_messagePanelVoiceBackground, Theme.key_chat_messagePanelVoicePressed,
            Theme.key_chat_topPanelBackground, Theme.key_chat_topPanelTitle, Theme.key_chat_topPanelMessage, Theme.key_chat_topPanelLine,
            Theme.key_chat_serviceBackground, Theme.key_chat_serviceBackgroundSelected, Theme.key_chat_serviceText,
            Theme.key_chat_wallpaper, Theme.key_chat_wallpaper_gradient_to1, Theme.key_chat_wallpaper_gradient_to2, Theme.key_chat_wallpaper_gradient_to3
        };
    }

    /**
     * ВАЖНО: вызывается изнутри Theme.getColor (через TelegyouColors.override).
     * Здесь нельзя вызывать Theme.getColor / dark() / outBubble() / inBubble() — это бесконечная рекурсия.
     * Тёмность темы приходит параметром isDark.
     */
    public static Integer overrideThemeColor(int key, boolean isDark) {
        if (!isOverrideKey(key) || !design()) {
            return null;
        }
        int modeVersion = TelegyouDesignSwitch.version;
        int themeVersion = TelegyouTheme.version;
        int accent = TelegyouTheme.accent();
        PaletteCache cache = isDark ? darkPalette : lightPalette;
        if (cache == null || cache.modeVersion != modeVersion || cache.themeVersion != themeVersion
                || cache.accent != accent) {
            cache = new PaletteCache(modeVersion, themeVersion, accent, isDark);
            if (isDark) darkPalette = cache; else lightPalette = cache;
        }
        return cache.colors.get(key);
    }

    private static volatile PaletteCache darkPalette, lightPalette;

    public static void invalidatePalette() {
        darkPalette = null;
        lightPalette = null;
    }

    private static final class PaletteCache {
        final int modeVersion, themeVersion;
        final int accent;
        final android.util.SparseArray<Integer> colors = new android.util.SparseArray<>();
        PaletteCache(int modeVersion, int themeVersion, int accent, boolean isDark) {
            this.modeVersion = modeVersion;
            this.themeVersion = themeVersion;
            this.accent = accent;
            for (int k : overrideKeys()) colors.put(k, calculateThemeColor(k, isDark));
        }
    }

    private static Integer calculateThemeColor(int key, boolean isDark) {
        int acc = m3Accent(isDark);
        int onAcc = onM3Accent(isDark);
        int pri = primaryReadable(isDark);
        int onSurf = onSurface(isDark);
        int onVar = onSurfaceVariant(isDark);

        // Поверхности и шапка приложения
        if (key == Theme.key_windowBackgroundWhite) return surface(isDark);
        if (key == Theme.key_windowBackgroundGray || key == Theme.key_graySection) return surfaceContainerLow(isDark);
        if (key == Theme.key_windowBackgroundGrayShadow) return 0;
        if (key == Theme.key_graySectionText) return pri;
        if (key == Theme.key_actionBarDefault) return surface(isDark);
        if (key == Theme.key_actionBarDefaultTitle || key == Theme.key_actionBarDefaultIcon
                || key == Theme.key_actionBarDefaultSearch || key == Theme.key_actionBarActionModeDefaultIcon) {
            return onSurf;
        }
        if (key == Theme.key_actionBarDefaultSubtitle || key == Theme.key_actionBarDefaultSearchPlaceholder) return onVar;
        if (key == Theme.key_actionBarDefaultSubmenuBackground || key == Theme.key_dialogBackground
                || key == Theme.key_actionBarActionModeDefault || key == Theme.key_actionBarActionModeDefaultTop
                || key == Theme.key_chats_menuBackground) {
            return surfaceContainerHigh(isDark);
        }
        if (key == Theme.key_actionBarDefaultSubmenuItem || key == Theme.key_chats_menuItemText) return onSurf;
        if (key == Theme.key_actionBarDefaultSubmenuItemIcon || key == Theme.key_chats_menuItemIcon || key == Theme.key_dialogIcon
                || key == Theme.key_windowBackgroundWhiteGrayIcon) {
            return onVar;
        }
        if (key == Theme.key_actionBarDefaultSubmenuSeparator || key == Theme.key_divider) return outlineVariant(isDark);
        if (key == Theme.key_dialogBackgroundGray) return surfaceContainer(isDark);

        // Тексты интерфейса, диалоги и вкладки
        if (key == Theme.key_windowBackgroundWhiteBlackText || key == Theme.key_dialogTextBlack
                || key == Theme.key_chats_name || key == Theme.key_chats_nameArchived) {
            return onSurf;
        }
        if (key == Theme.key_windowBackgroundWhiteGrayText || key == Theme.key_windowBackgroundWhiteGrayText2
                || key == Theme.key_dialogTextGray2 || key == Theme.key_chats_message
                || key == Theme.key_chats_message_threeLines || key == Theme.key_chats_messageArchived
                || key == Theme.key_chats_date || key == Theme.key_actionBarTabUnactiveText
                || key == Theme.key_glass_tabUnselected) {
            return onVar;
        }
        if (key == Theme.key_windowBackgroundWhiteValueText || key == Theme.key_windowBackgroundWhiteBlueText
                || key == Theme.key_windowBackgroundWhiteBlueText4 || key == Theme.key_windowBackgroundWhiteBlueHeader
                || key == Theme.key_dialogTextBlue || key == Theme.key_dialogTextBlue2 || key == Theme.key_dialogButton
                || key == Theme.key_actionBarTabActiveText || key == Theme.key_glass_tabSelected
                || key == Theme.key_glass_tabSelectedText || key == Theme.key_chats_sentCheck
                || key == Theme.key_chats_sentReadCheck) {
            return pri;
        }
        if (key == Theme.key_actionBarTabLine || key == Theme.key_telegram_color) return acc;
        if (key == Theme.key_actionBarTabSelector || key == Theme.key_listSelector || key == Theme.key_settings_listSelector) {
            return ColorUtils.setAlphaComponent(acc, isDark ? 36 : 26);
        }

        // Счётчики, кнопки, FAB и элементы управления
        if (key == Theme.key_chats_unreadCounter || key == Theme.key_chats_tabUnreadActiveBackground
                || key == Theme.key_chats_actionBackground || key == Theme.key_featuredStickers_addButton
                || key == Theme.key_switchTrackChecked || key == Theme.key_switch2TrackChecked
                || key == Theme.key_checkbox || key == Theme.key_checkboxSquareBackground
                || key == Theme.key_dialogCheckboxSquareBackground || key == Theme.key_radioBackgroundChecked
                || key == Theme.key_dialogRadioBackgroundChecked) {
            return acc;
        }
        if (key == Theme.key_chats_actionPressedBackground || key == Theme.key_featuredStickers_addButtonPressed) {
            return ColorUtils.blendARGB(acc, isDark ? Color.WHITE : Color.BLACK, 0.16f);
        }
        if (key == Theme.key_chats_unreadCounterText || key == Theme.key_chats_actionIcon
                || key == Theme.key_featuredStickers_buttonText || key == Theme.key_checkboxCheck
                || key == Theme.key_checkboxSquareCheck || key == Theme.key_dialogCheckboxSquareCheck) {
            return onAcc;
        }
        if (key == Theme.key_chats_unreadCounterMuted || key == Theme.key_chats_tabUnreadUnactiveBackground) {
            return ColorUtils.setAlphaComponent(onVar, isDark ? 82 : 62);
        }

        // Чаты: пузыри, поле ввода, верхняя плашка, обои
        int outBg = m3OutBubble(isDark);
        int onOut = onContainer(outBg);
        int onIn = onSurf;

        if (key == Theme.key_chat_outBubble) return outBg;
        if (key == Theme.key_chat_outBubbleSelected) return ColorUtils.blendARGB(outBg, acc, 0.18f);
        if (key == Theme.key_chat_outBubbleGradient1 || key == Theme.key_chat_outBubbleGradient2 || key == Theme.key_chat_outBubbleGradient3) return 0;
        if (key == Theme.key_chat_outBubbleShadow || key == Theme.key_chat_inBubbleShadow) return 0;
        if (key == Theme.key_chat_messageTextOut) return onOut;
        if (key == Theme.key_chat_outTimeText || key == Theme.key_chat_outSentCheck || key == Theme.key_chat_outSentCheckRead) {
            return ColorUtils.setAlphaComponent(onOut, 200);
        }
        if (key == Theme.key_chat_outReplyLine || key == Theme.key_chat_outReplyNameText || key == Theme.key_chat_messageLinkOut) {
            return ColorUtils.calculateLuminance(outBg) > 0.42 ? ColorUtils.blendARGB(acc, 0xFF000000, 0.22f) : ColorUtils.blendARGB(acc, 0xFFFFFFFF, 0.40f);
        }
        if (key == Theme.key_chat_outReplyMessageText) return ColorUtils.setAlphaComponent(onOut, 215);

        if (key == Theme.key_chat_inBubble) return m3InBubble(isDark);
        if (key == Theme.key_chat_inBubbleSelected) return ColorUtils.blendARGB(m3InBubble(isDark), acc, 0.14f);
        if (key == Theme.key_chat_messageTextIn) return onIn;
        if (key == Theme.key_chat_inTimeText) return ColorUtils.setAlphaComponent(onIn, 165);
        if (key == Theme.key_chat_inReplyLine || key == Theme.key_chat_inReplyNameText || key == Theme.key_chat_messageLinkIn) return pri;
        if (key == Theme.key_chat_inReplyMessageText) return ColorUtils.setAlphaComponent(onIn, 200);

        if (key == Theme.key_chat_messagePanelBackground) return inputPanelBg(isDark);
        if (key == Theme.key_chat_messagePanelText) return onIn;
        if (key == Theme.key_chat_messagePanelHint) return ColorUtils.setAlphaComponent(onIn, 140);
        if (key == Theme.key_chat_messagePanelIcons) return ColorUtils.setAlphaComponent(onIn, 185);
        if (key == Theme.key_chat_messagePanelSend || key == Theme.key_chat_messagePanelVoiceBackground) return acc;
        if (key == Theme.key_chat_messagePanelVoicePressed) return onAcc;

        if (key == Theme.key_chat_topPanelBackground) return topPanelBg(isDark);
        if (key == Theme.key_chat_topPanelTitle) return onIn;
        if (key == Theme.key_chat_topPanelMessage) return pri;
        if (key == Theme.key_chat_topPanelLine) return pri;

        if (key == Theme.key_chat_serviceBackground || key == Theme.key_chat_serviceBackgroundSelected) {
            return isDark ? ColorUtils.blendARGB(0xE01A1A23, acc, 0.12f) : ColorUtils.blendARGB(0xE0E9E7F2, acc, 0.10f);
        }
        if (key == Theme.key_chat_serviceText) return onIn;

        if (key == Theme.key_chat_wallpaper || key == Theme.key_chat_wallpaper_gradient_to1) return chatSurface(isDark);
        if (key == Theme.key_chat_wallpaper_gradient_to2 || key == Theme.key_chat_wallpaper_gradient_to3) return 0;

        return null;
    }

    public static void applyThemeColors(SparseIntArray colors) {
        if (!design() || colors == null) {
            return;
        }
        boolean isDark = ColorUtils.calculateLuminance(colors.get(Theme.key_windowBackgroundWhite, 0xFF121216)) < 0.35;
        int[] keys = overrideKeys();
        for (int k : keys) {
            Integer v = overrideThemeColor(k, isDark);
            if (v != null) {
                if (v == 0) {
                    colors.delete(k);
                } else {
                    colors.put(k, v);
                }
            }
        }
    }

    // ---- фон чата и шапка ----

    /** Фон чата в стиле Material 3 surface. */
    public static void styleChatBackground(android.view.ViewGroup view) {
        if (view == null || !design()) {
            return;
        }
        try {
            int customBg = TelegyouColors.get(TelegyouColors.CHAT_BG);
            view.setBackgroundColor(customBg != 0 ? customBg : chatSurface(dark()));
        } catch (Throwable ignored) {
        }
    }

    /** Шапка чата (Top App Bar) в стиле Material 3: тональная поверхность с мягкой линией разделения. */
    public static void styleChatHeader(android.view.ViewGroup bar) {
        if (bar == null || !design()) {
            return;
        }
        try {
            boolean isDark = dark();
            android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
            gd.setColor(topPanelBg(isDark));
            bar.setBackground(gd);
        } catch (Throwable ignored) {
        }
    }

    /** M3 Expressive composer surface; applied once when the chat input is created. */
    public static void styleChatComposer(View view) {
        if (!design() || view == null) return;
        try {
            boolean isDark = dark();
            android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
            bg.setColor(inputPanelBg(isDark));
            bg.setCornerRadius(AndroidUtilities.dp(28));
            bg.setStroke(AndroidUtilities.dp(1), inputPanelStroke(isDark));
            view.setBackground(bg);
            view.setElevation(0f);
            view.setClipToOutline(false);
        } catch (Throwable ignored) {
        }
    }

    // ---- список чатов ----

    private static final int TAG = 0x7e1e9001;

    public static void attachDialogs(RecyclerView list) {
        if (list == null || list.getTag(TAG) != null) {
            return;
        }
        list.setTag(TAG, Boolean.TRUE);
        list.addItemDecoration(new Cards());
    }

    private static final float SIDE = 12, GAP = 1.6f, RADIUS = 24, INNER = 5;

    private static final int POS_SINGLE = 0, POS_TOP = 1, POS_MID = 2, POS_BOTTOM = 3;
    private static final int TAG_POS = 0x7e1e9002;

    private static final ViewOutlineProvider[] OUTLINES = new ViewOutlineProvider[4];

    static {
        for (int i = 0; i < 4; i++) {
            final int pos = i;
            OUTLINES[i] = new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    int g = AndroidUtilities.dp(GAP);
                    int R = AndroidUtilities.dp(RADIUS);
                    int w = view.getWidth(), h = view.getHeight();
                    outline.setAlpha(0f);
                    if (pos == POS_TOP) {
                        outline.setRoundRect(0, g, w, h + R, R);
                    } else if (pos == POS_BOTTOM) {
                        outline.setRoundRect(0, -R, w, h - g, R);
                    } else if (pos == POS_MID) {
                        outline.setRoundRect(0, g, w, h - g, AndroidUtilities.dp(INNER));
                    } else {
                        outline.setRoundRect(0, g, w, h - g, R);
                    }
                }
            };
        }
    }

    private static boolean dark() {
        try {
            return Theme.isCurrentThemeDark();
        } catch (Throwable t) {
            return false;
        }
    }

    public static int rowColor(org.telegram.ui.Cells.DialogCell cell, int fallback) {
        android.view.ViewOutlineProvider p = cell.getOutlineProvider();
        for (android.view.ViewOutlineProvider o : OUTLINES) {
            if (p == o) {
                boolean unread = cell.getHasUnread() && !cell.getIsMuted();
                return unread ? unreadColor() : cell.getIsPinned() ? pinnedColor() : cardColor();
            }
        }
        return fallback;
    }

    public static int cardColor() {
        boolean d = dark();
        int acc = m3Accent(d);
        return d
                ? ColorUtils.blendARGB(surface(true), acc, 0.13f)
                : ColorUtils.blendARGB(0xFFF5F1FC, acc, 0.09f);
    }

    public static int unreadColor() {
        boolean d = dark();
        int acc = m3Accent(d);
        return d
                ? ColorUtils.blendARGB(surface(true), acc, 0.28f)
                : ColorUtils.blendARGB(0xFFEEE8FC, acc, 0.22f);
    }

    public static int pinnedColor() {
        boolean d = dark();
        int acc = m3Accent(d);
        return d
                ? ColorUtils.blendARGB(surface(true), acc, 0.19f)
                : ColorUtils.blendARGB(0xFFF2EDFC, acc, 0.15f);
    }

    // ---- нижняя панель (вкладки) ----

    public static int tabsStyle() { return prefs().getInt("tabs_style", 0); }

    public static void setTabsStyle(int style) {
        prefs().edit().putInt("tabs_style", Math.max(0, Math.min(2, style))).apply();
    }

    public static void styleTabs(final android.view.ViewGroup tabs, android.graphics.drawable.Drawable original, int marginDp) {
        if (tabs == null) return;
        int style = tabsStyle();
        if (!design() || style == 2) {
            if (tabs.getBackground() != original) tabs.setBackground(original);
            return;
        }
        int margin = AndroidUtilities.dp(marginDp);
        if (tabs.getBackground() instanceof TabsBg) {
            TabsBg current = (TabsBg) tabs.getBackground();
            if (current.style == style && current.margin == margin) {
                current.invalidateSelf();
                return;
            }
        }
        tabs.setBackground(new TabsBg(tabs, margin, style));
    }

    private static class TabsBg extends android.graphics.drawable.Drawable {
        private final android.view.ViewGroup host;
        private final int margin;
        private final int style;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private float curX = -1, curW;

        TabsBg(android.view.ViewGroup host, int margin, int style) {
            this.host = host;
            this.margin = margin;
            this.style = style;
        }

        public static float squareRadius(float heightDp) {
            return Math.max(AndroidUtilities.dp(10), heightDp * 0.42f);
        }

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            r.set(b.left + margin, b.top + margin, b.right - margin, b.bottom - margin);
            float rad = style == 1 ? AndroidUtilities.dp(18) : r.height() / 2f;
            p.setColor(ColorUtils.blendARGB(Theme.getColor(Theme.key_windowBackgroundWhite), TelegyouTheme.accent(), dark() ? 0.18f : 0.12f));
            p.setAlpha(250);
            p.setShadowLayer(AndroidUtilities.dp(10), 0, AndroidUtilities.dp(3), 0x40000000);
            c.drawRoundRect(r, rad, rad, p);
            p.clearShadowLayer();
            View sel = null;
            for (int i = 0; i < host.getChildCount(); i++) {
                View ch = host.getChildAt(i);
                if (ch.getVisibility() == View.VISIBLE && ch instanceof org.telegram.ui.Components.glass.GlassTabView
                        && ((org.telegram.ui.Components.glass.GlassTabView) ch).isTabSelected()) {
                    sel = ch;
                    break;
                }
            }
            if (sel != null) {
                float tx = sel.getLeft() + sel.getTranslationX() + AndroidUtilities.dp(4);
                float tw = sel.getWidth() - AndroidUtilities.dp(8);
                if (curX < 0) {
                    curX = tx;
                    curW = tw;
                } else {
                    curX += (tx - curX) * 0.25f;
                    curW += (tw - curW) * 0.25f;
                }
                float top = sel.getTop() + AndroidUtilities.dp(5), bottom = sel.getBottom() - AndroidUtilities.dp(5);
                p.setColor(ColorUtils.setAlphaComponent(TelegyouTheme.accent(), dark() ? 90 : 70));
                r.set(curX, top, curX + curW, bottom);
                float selectedRadius = style == 1 ? AndroidUtilities.dp(12) : r.height() / 2f;
                c.drawRoundRect(r, selectedRadius, selectedRadius, p);
                if (Math.abs(tx - curX) > 0.5f || Math.abs(tw - curW) > 0.5f) {
                    host.postInvalidateOnAnimation();
                }
            }
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter cf) {
        }

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }

    // ---- папки (FilterTabsView) ----

    public static void styleFolders(android.view.ViewGroup folders) {
        if (folders == null || !design()) {
            return;
        }
        folders.setBackground(null);
    }

    private static class FoldersBg extends android.graphics.drawable.Drawable {
        private final android.view.ViewGroup host;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        FoldersBg(android.view.ViewGroup host) {
            this.host = host;
        }

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            float rad = TabsBg.squareRadius(b.height());
            p.setColor(ColorUtils.blendARGB(Theme.getColor(Theme.key_windowBackgroundWhite), TelegyouTheme.accent(), dark() ? 0.16f : 0.10f));
            p.setAlpha(245);
            p.setShadowLayer(AndroidUtilities.dp(8), 0, AndroidUtilities.dp(2), 0x30000000);
            r.set(b.left, b.top, b.right, b.bottom);
            c.drawRoundRect(r, rad, rad, p);
            p.clearShadowLayer();
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter cf) {
        }

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }

    // ---- шапка (ActionBar) ----

    public static void styleHeader(android.view.ViewGroup bar) {
        if (bar == null || !design()) {
            return;
        }
        try {
            android.graphics.drawable.Drawable bg = bar.getBackground();
            if (bg instanceof android.graphics.drawable.GradientDrawable) {
                ((android.graphics.drawable.GradientDrawable) bg).setCornerRadii(
                        new float[]{TabsBg.squareRadius(bar.getMeasuredHeight()), TabsBg.squareRadius(bar.getMeasuredHeight()), 0, 0, 0, 0, 0, 0});
            }
        } catch (Throwable ignored) {
        }
    }

    /** Reuses caller-owned storage; no arrays, comparators or iterators are allocated during RecyclerView drawing. */
    private static void sortChildrenByTop(RecyclerView parent, int count, View[] orderedViews) {
        for (int i = 0; i < count; i++) {
            View child = parent.getChildAt(i);
            float childTop = child.getTop() + child.getTranslationY();
            int j = i - 1;
            while (j >= 0 && orderedViews[j].getTop() + orderedViews[j].getTranslationY() > childTop) {
                orderedViews[j + 1] = orderedViews[j];
                j--;
            }
            orderedViews[j + 1] = child;
        }
    }

    private static class Cards extends RecyclerView.ItemDecoration {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final android.graphics.Path path = new android.graphics.Path();
        private final float[] radii = new float[8];
        private View[] orderedViews = new View[16];
        private Boolean lastOn;

        @Override
        public void getItemOffsets(Rect out, View view, RecyclerView parent, RecyclerView.State state) {
            boolean on = cards() && view instanceof DialogCell;
            if (on) {
                int s = AndroidUtilities.dp(SIDE);
                out.set(s, 0, s, 0);
            } else {
                out.set(0, 0, 0, 0);
                setClip(view, -1);
            }
        }

        private void setClip(View v, int pos) {
            if (pos >= 0) {
                if (v.getOutlineProvider() != OUTLINES[pos]) {
                    v.setOutlineProvider(OUTLINES[pos]);
                    v.setClipToOutline(true);
                }
            } else {
                for (ViewOutlineProvider o : OUTLINES) {
                    if (v.getOutlineProvider() == o) {
                        v.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
                        v.setClipToOutline(false);
                        break;
                    }
                }
            }
        }

        private static boolean card(View v) {
            return v instanceof DialogCell && v.getVisibility() == View.VISIBLE;
        }

        @Override
        public void onDraw(Canvas c, final RecyclerView parent, RecyclerView.State state) {
            boolean on = cards();
            if (lastOn != null && lastOn != on) {
                parent.post(() -> parent.invalidateItemDecorations());
            }
            lastOn = on;
            int n = parent.getChildCount();
            if (!on) {
                for (int i = 0; i < n; i++) {
                    setClip(parent.getChildAt(i), -1);
                }
                return;
            }
            if (orderedViews.length < n) {
                orderedViews = new View[Math.max(n, orderedViews.length * 2)];
            }
            sortChildrenByTop(parent, n, orderedViews);
            int g = AndroidUtilities.dp(GAP);
            float R = AndroidUtilities.dp(RADIUS), r = AndroidUtilities.dp(INNER);
            int slop = AndroidUtilities.dp(4);
            int normalFill = cardColor(), unreadFill = unreadColor(), pinnedFill = pinnedColor();
            int unreadBar = m3Accent(dark());
            for (int i = 0; i < n; i++) {
                View v = orderedViews[i];
                if (!card(v)) {
                    continue;
                }
                float ty = v.getTranslationY();
                boolean prev = i > 0 && card(orderedViews[i - 1]) && Math.abs(orderedViews[i - 1].getBottom() + orderedViews[i - 1].getTranslationY() - (v.getTop() + ty)) < slop;
                boolean next = i < n - 1 && card(orderedViews[i + 1]) && Math.abs(orderedViews[i + 1].getTop() + orderedViews[i + 1].getTranslationY() - (v.getBottom() + ty)) < slop;
                int pos = prev && next ? POS_MID : prev ? POS_BOTTOM : next ? POS_TOP : POS_SINGLE;
                setClip(v, pos);
                float top = prev ? r : R, bot = next ? r : R;
                radii[0] = radii[1] = radii[2] = radii[3] = top;
                radii[4] = radii[5] = radii[6] = radii[7] = bot;
                rect.set(v.getLeft(), v.getTop() + ty + g, v.getRight(), v.getBottom() + ty - g);
                path.reset();
                path.addRoundRect(rect, radii, android.graphics.Path.Direction.CW);
                DialogCell dc = (DialogCell) v;
                boolean unread = dc.getHasUnread() && !dc.getIsMuted();
                paint.setColor(unread ? unreadFill : dc.getIsPinned() ? pinnedFill : normalFill);
                paint.setAlpha((int) (255 * v.getAlpha()));
                c.drawPath(path, paint);
                if (unread) {
                    bar.setColor(unreadBar);
                    bar.setAlpha((int) (255 * v.getAlpha()));
                    float cy = rect.centerY();
                    float bh = AndroidUtilities.dp(13);
                    c.drawRoundRect(rect.left + AndroidUtilities.dp(3.5f), cy - bh, rect.left + AndroidUtilities.dp(7f), cy + bh, AndroidUtilities.dp(2), AndroidUtilities.dp(2), bar);
                }
            }
            for (int i = 0; i < n; i++) orderedViews[i] = null;
        }
    }

    // ---- Material 3 Expressive: роли цветов и компоненты для всего приложения ----

    public static int surface(boolean isDark) {
        int acc = m3Accent(isDark);
        if (isDark) {
            return ColorUtils.blendARGB(TelegyouTheme.m3BaseColor(), acc, 0.025f);
        }
        return ColorUtils.blendARGB(0xFFFCFBFF, acc, 0.02f);
    }

    public static int surface() {
        return surface(dark());
    }

    public static int surfaceContainerLow(boolean isDark) {
        int acc = m3Accent(isDark);
        if (isDark) {
            return ColorUtils.blendARGB(surface(true), 0xFFE6E0E9, 0.035f);
        }
        return ColorUtils.blendARGB(0xFFF7F2FA, acc, 0.025f);
    }

    public static int surfaceContainerLow() {
        return surfaceContainerLow(dark());
    }

    public static int surfaceContainer(boolean isDark) {
        int acc = m3Accent(isDark);
        if (!isDark) {
            return ColorUtils.blendARGB(0xFFF3EDF7, acc, 0.035f);
        }
        return ColorUtils.blendARGB(surface(true), 0xFFE6E0E9, 0.065f);
    }

    public static int surfaceContainer() {
        return surfaceContainer(dark());
    }

    // Match the pre-redesign navigation palette independently of screen surfaces.
    private static int tabsBase(int accent) {
        return ColorUtils.blendARGB(TelegyouTheme.bgColor(), accent, 0.08f);
    }

    public static int tabsSurface(boolean dark) {
        int accent = m3Accent(dark);
        return dark ? ColorUtils.blendARGB(tabsBase(accent), accent, 0.21f)
                : ColorUtils.blendARGB(0xFFF3EEFC, accent, 0.13f);
    }

    public static int tabsIndicator(boolean dark, boolean active) {
        int accent = m3Accent(dark);
        return dark ? ColorUtils.blendARGB(tabsBase(accent), accent, active ? 0.36f : 0.25f)
                : ColorUtils.blendARGB(active ? 0xFFEDE6FD : 0xFFF1ECFC, accent, active ? 0.24f : 0.16f);
    }

    public static int surfaceContainerHigh(boolean isDark) {
        int acc = m3Accent(isDark);
        if (!isDark) {
            return ColorUtils.blendARGB(0xFFECE6F0, acc, 0.045f);
        }
        return ColorUtils.blendARGB(surface(true), 0xFFE6E0E9, 0.105f);
    }

    public static int surfaceContainerHigh() {
        return surfaceContainerHigh(dark());
    }

    public static int primaryContainer(boolean isDark) {
        int acc = m3Accent(isDark);
        if (!isDark) {
            return ColorUtils.blendARGB(0xFFEDE6FD, acc, 0.24f);
        }
        return ColorUtils.blendARGB(surface(true), acc, 0.36f);
    }

    public static int primaryContainer() {
        return primaryContainer(dark());
    }

    public static int secondaryContainer(boolean isDark) {
        int acc = m3Accent(isDark);
        if (!isDark) {
            return ColorUtils.blendARGB(0xFFF1ECFC, acc, 0.16f);
        }
        return ColorUtils.blendARGB(surface(true), acc, 0.25f);
    }

    public static int secondaryContainer() {
        return secondaryContainer(dark());
    }

    public static int outlineVariant(boolean isDark) {
        return ColorUtils.setAlphaComponent(m3Accent(isDark), isDark ? 56 : 38);
    }

    public static int outlineVariant() {
        return outlineVariant(dark());
    }

    /** Совместимость: все переопределения идут через TelegyouColors.override / applyThemeColors. */
    public static int colorForKey(int key, int base) {
        return base;
    }

    private static final Paint POPUP_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF POPUP_RECT = new RectF();
    private static final Paint COMP_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint COMP_STROKE = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF COMP_RECT = new RectF();
    private static final android.graphics.Path COMP_PATH = new android.graphics.Path();
    private static final android.graphics.Path LOADING_PATH = new android.graphics.Path();

    private static final int MORPH_POINTS = 16;
    private static final float[] MORPH_X = new float[MORPH_POINTS], MORPH_Y = new float[MORPH_POINTS];
    private static final float[] MORPH_COS = new float[MORPH_POINTS], MORPH_SIN = new float[MORPH_POINTS];
    static {
        for (int i = 0; i < MORPH_POINTS; i++) {
            double angle = 2 * Math.PI * i / MORPH_POINTS - Math.PI / 2;
            MORPH_COS[i] = (float) Math.cos(angle);
            MORPH_SIN[i] = (float) Math.sin(angle);
        }
    }

    /** Rounded expressive loading shapes, with a continuous soft-burst to rounded diamond morph. */
    public static boolean drawLoadingMorph(Canvas canvas, RectF bounds, Paint paint, float phase) {
        if (!design() || canvas == null || bounds == null || paint == null) return false;
        if (android.os.Build.VERSION.SDK_INT >= 26 && !android.animation.ValueAnimator.areAnimatorsEnabled()) phase = 0f;
        float cx = bounds.centerX(), cy = bounds.centerY();
        float rx = bounds.width() * .49f, ry = bounds.height() * .49f;
        if (rx <= 0 || ry <= 0) return false;
        float blend = .5f - .5f * (float) Math.cos(Math.toRadians(phase * 2f));
        for (int i = 0; i < MORPH_POINTS; i++) {
            float soft = i % 2 == 0 ? 1f : .64f;
            float diamond = 1f / Math.max(1f, Math.abs(MORPH_COS[i]) + Math.abs(MORPH_SIN[i]));
            float r = soft + (diamond - soft) * blend;
            MORPH_X[i] = cx + rx * MORPH_COS[i] * r;
            MORPH_Y[i] = cy + ry * MORPH_SIN[i] * r;
        }
        LOADING_PATH.rewind();
        LOADING_PATH.moveTo((MORPH_X[15] + MORPH_X[0]) * .5f, (MORPH_Y[15] + MORPH_Y[0]) * .5f);
        for (int i = 0; i < MORPH_POINTS; i++) {
            int next = (i + 1) % MORPH_POINTS;
            LOADING_PATH.quadTo(MORPH_X[i], MORPH_Y[i], (MORPH_X[i] + MORPH_X[next]) * .5f, (MORPH_Y[i] + MORPH_Y[next]) * .5f);
        }
        LOADING_PATH.close();
        Paint.Style original = paint.getStyle();
        canvas.save();
        canvas.rotate(phase * .25f, cx, cy);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawPath(LOADING_PATH, paint);
        paint.setStyle(original);
        canvas.restore();
        return true;
    }
    private static final float[] COMP_RADII = new float[8];

    public static boolean drawPopupBackground(Canvas canvas, Rect bounds, Rect paddings) {
        if (canvas == null || bounds == null || !design()) {
            return false;
        }
        int l = bounds.left + (paddings != null ? paddings.left : 0);
        int t = bounds.top + (paddings != null ? paddings.top : 0);
        int r = bounds.right - (paddings != null ? paddings.right : 0);
        int b = bounds.bottom - (paddings != null ? paddings.bottom : 0);
        if (r <= l || b <= t) {
            return true;
        }
        POPUP_RECT.set(l, t, r, b);
        float rad = AndroidUtilities.dp(24);
        POPUP_PAINT.setStyle(Paint.Style.FILL);
        POPUP_PAINT.setColor(surfaceContainerHigh());
        POPUP_PAINT.setShadowLayer(AndroidUtilities.dp(8), 0, AndroidUtilities.dp(3), 0x29000000);
        canvas.drawRoundRect(POPUP_RECT, rad, rad, POPUP_PAINT);
        POPUP_PAINT.clearShadowLayer();
        return true;
    }

    public static void stylePopup(View popupLayout) {
    }

    public static void styleDialog(View dialogRoot) {
        styleDialog(dialogRoot, AndroidUtilities.dp(8));
    }

    public static void styleDialog(View dialogRoot, int insetPx) {
        if (dialogRoot == null || !design()) {
            return;
        }
        try {
            android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
            gd.setColor(surfaceContainerHigh());
            gd.setCornerRadius(AndroidUtilities.dp(28));
            int l = dialogRoot.getPaddingLeft(), t = dialogRoot.getPaddingTop();
            int r = dialogRoot.getPaddingRight(), b = dialogRoot.getPaddingBottom();
            dialogRoot.setBackground(insetPx > 0
                    ? new android.graphics.drawable.InsetDrawable(gd, insetPx, insetPx, insetPx, insetPx)
                    : gd);
            dialogRoot.setPadding(l, t, r, b);
        } catch (Throwable ignored) {
        }
    }

    public static void styleSheet(View sheetRoot) {
        styleSheet(sheetRoot, 0, 0);
    }

    public static void styleSheet(View sheetRoot, int padLeft, int padTop) {
        if (sheetRoot == null || !design()) {
            return;
        }
        try {
            float r = AndroidUtilities.dp(28);
            android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
            gd.setColor(surfaceContainerHigh());
            gd.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
            int l = sheetRoot.getPaddingLeft(), t = sheetRoot.getPaddingTop();
            int right = sheetRoot.getPaddingRight(), b = sheetRoot.getPaddingBottom();
            sheetRoot.setBackground((padLeft > 0 || padTop > 0)
                    ? new android.graphics.drawable.InsetDrawable(gd, padLeft, padTop, padLeft, 0)
                    : gd);
            sheetRoot.setPadding(l, t, right, b);
        } catch (Throwable ignored) {
        }
    }

    public static int fabSizeDp() {
        return design() ? 56 : 48;
    }

    public static android.graphics.drawable.Drawable createFabBackground(View fab, int sizePx, int color, int pressedColor) {
        if (!design()) {
            if (fab != null) {
                fab.setOutlineProvider(org.telegram.messenger.utils.ViewOutlineProviderImpl.BOUNDS_OVAL);
            }
            return Theme.createSimpleSelectorCircleDrawable(sizePx, color, pressedColor);
        }
        final int rad = AndroidUtilities.dp(17);
        if (fab != null) {
            fab.setClipToOutline(true);
            fab.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), rad);
                }
            });
            fab.setElevation(AndroidUtilities.dp(6));
        }
        return Theme.createSimpleSelectorRoundRectDrawable(rad, color, pressedColor);
    }

    public static void styleFab(View fab) {
        if (fab == null || !design()) {
            return;
        }
        try {
            final int rad = AndroidUtilities.dp(17);
            fab.setClipToOutline(true);
            fab.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), rad);
                }
            });
            fab.setElevation(AndroidUtilities.dp(6));
            if (fab instanceof org.telegram.ui.Components.FragmentFloatingButton) {
                ((org.telegram.ui.Components.FragmentFloatingButton) fab).updateColors();
            }
        } catch (Throwable ignored) {
        }
    }

    /** Material 3 Switch с расширяющимся кружком и галочкой внутри (как на референсах M3). */
    public static boolean drawM3Switch(View switchView, Canvas canvas, int viewW, int viewH, float progress, boolean isDark) {
        if (!design() || canvas == null) {
            return false;
        }
        if (viewW <= 0 || viewH <= 0) return false;
        int checkpoint = canvas.save();
        float fit = Math.min(1f, Math.min(viewW / (float) AndroidUtilities.dp(46), viewH / (float) AndroidUtilities.dp(27)));
        if (fit < 1f) canvas.scale(fit, fit, viewW * .5f, viewH * .5f);
        float p = Math.max(0f, Math.min(1f, progress));
        float tw = AndroidUtilities.dp(46);
        float th = AndroidUtilities.dp(27);
        float left = (viewW - tw) / 2f;
        float top = (viewH - th) / 2f;
        float right = left + tw;
        float bottom = top + th;
        float rad = th / 2f;

        int acc = m3Accent(isDark);
        int onAcc = onM3Accent(isDark);
        int offTrack = isDark
                ? ColorUtils.blendARGB(surface(true), Color.WHITE, 0.08f)
                : ColorUtils.blendARGB(0xFFE7E0EE, acc, 0.10f);
        int outlineCol = isDark ? 0xFF938F99 : 0xFF79747E;

        COMP_RECT.set(left, top, right, bottom);
        COMP_PAINT.setStyle(Paint.Style.FILL);
        COMP_PAINT.setColor(ColorUtils.blendARGB(offTrack, acc, p));
        canvas.drawRoundRect(COMP_RECT, rad, rad, COMP_PAINT);

        if (p < 0.99f) {
            float sw = AndroidUtilities.dp(1.8f);
            COMP_RECT.set(left + sw / 2f, top + sw / 2f, right - sw / 2f, bottom - sw / 2f);
            COMP_STROKE.setStyle(Paint.Style.STROKE);
            COMP_STROKE.setStrokeWidth(sw);
            COMP_STROKE.setColor(ColorUtils.setAlphaComponent(outlineCol, Math.round(215 * (1f - p))));
            canvas.drawRoundRect(COMP_RECT, rad - sw / 2f, rad - sw / 2f, COMP_STROKE);
        }

        float thumbR = AndroidUtilities.dp(7.5f + 3.2f * p);
        float cx = (left + rad) + p * (tw - th);
        float cy = top + rad;
        COMP_PAINT.setColor(ColorUtils.blendARGB(outlineCol, onAcc, p));
        canvas.drawCircle(cx, cy, thumbR, COMP_PAINT);

        if (p > 0.25f) {
            float ck = (p - 0.25f) / 0.75f;
            float s = AndroidUtilities.dp(4.2f) * ck;
            COMP_STROKE.setStyle(Paint.Style.STROKE);
            COMP_STROKE.setStrokeCap(Paint.Cap.ROUND);
            COMP_STROKE.setStrokeJoin(Paint.Join.ROUND);
            COMP_STROKE.setStrokeWidth(AndroidUtilities.dp(1.9f));
            COMP_STROKE.setColor(ColorUtils.setAlphaComponent(acc, Math.round(255 * ck)));
            COMP_PATH.rewind();
            COMP_PATH.moveTo(cx - s * 0.95f, cy + s * 0.05f);
            COMP_PATH.lineTo(cx - s * 0.20f, cy + s * 0.78f);
            COMP_PATH.lineTo(cx + s * 1.05f, cy - s * 0.68f);
            canvas.drawPath(COMP_PATH, COMP_STROKE);
        }
        canvas.restoreToCount(checkpoint);
        return true;
    }

    /** Material 3 Expressive split-track slider с вертикальной ручкой в зазоре. */
    public static boolean drawM3Slider(Canvas canvas, float left, float right, float centerY, float thumbCenterX, boolean pressed) {
        if (!design() || canvas == null || right <= left + AndroidUtilities.dp(16)) {
            return false;
        }
        boolean d = dark();
        int acc = m3Accent(d);
        int inact = primaryContainer(d);
        float halfH = AndroidUtilities.dp(6f);
        float outerR = AndroidUtilities.dp(6f);
        float innerR = AndroidUtilities.dp(2f);
        float gap = AndroidUtilities.dp(pressed ? 6.5f : 5.5f);
        float tx = Math.max(left, Math.min(right, thumbCenterX));

        COMP_PAINT.setStyle(Paint.Style.FILL);
        float actRight = tx - gap;
        if (actRight > left + AndroidUtilities.dp(2)) {
            COMP_RECT.set(left, centerY - halfH, actRight, centerY + halfH);
            COMP_RADII[0] = COMP_RADII[1] = outerR;
            COMP_RADII[2] = COMP_RADII[3] = innerR;
            COMP_RADII[4] = COMP_RADII[5] = innerR;
            COMP_RADII[6] = COMP_RADII[7] = outerR;
            COMP_PATH.rewind();
            COMP_PATH.addRoundRect(COMP_RECT, COMP_RADII, android.graphics.Path.Direction.CW);
            COMP_PAINT.setColor(acc);
            canvas.drawPath(COMP_PATH, COMP_PAINT);
        }

        float inLeft = tx + gap;
        if (right > inLeft + AndroidUtilities.dp(2)) {
            COMP_RECT.set(inLeft, centerY - halfH, right, centerY + halfH);
            COMP_RADII[0] = COMP_RADII[1] = innerR;
            COMP_RADII[2] = COMP_RADII[3] = outerR;
            COMP_RADII[4] = COMP_RADII[5] = outerR;
            COMP_RADII[6] = COMP_RADII[7] = innerR;
            COMP_PATH.rewind();
            COMP_PATH.addRoundRect(COMP_RECT, COMP_RADII, android.graphics.Path.Direction.CW);
            COMP_PAINT.setColor(inact);
            canvas.drawPath(COMP_PATH, COMP_PAINT);
            if (right - inLeft > AndroidUtilities.dp(12)) {
                COMP_PAINT.setColor(acc);
                canvas.drawCircle(right - AndroidUtilities.dp(4.5f), centerY, AndroidUtilities.dp(1.8f), COMP_PAINT);
            }
        }

        float hw = AndroidUtilities.dp(pressed ? 1.6f : 2.1f);
        float hh = AndroidUtilities.dp(pressed ? 16f : 14f);
        COMP_RECT.set(tx - hw, centerY - hh, tx + hw, centerY + hh);
        COMP_PAINT.setColor(acc);
        canvas.drawRoundRect(COMP_RECT, hw, hw, COMP_PAINT);
        return true;
    }

    /** Material 3 Expressive индивидуальные таблетки-чипы для папок (FilterTabsView). */
    public static boolean drawFolderChips(Canvas canvas, android.view.ViewGroup listView, float indicatorX, float indicatorW, float addW, int padPx) {
        if (!design() || canvas == null || listView == null) {
            return false;
        }
        boolean d = dark();
        int inactiveCol = tabsSurface(d);
        int activeCol = tabsIndicator(d, true);
        float cy = listView.getTop() + listView.getMeasuredHeight() / 2f;
        float halfH = AndroidUtilities.dp(15f);
        float rad = halfH;
        int insetX = AndroidUtilities.dp(3f);

        COMP_PAINT.setStyle(Paint.Style.FILL);
        COMP_PAINT.setColor(inactiveCol);
        int count = listView.getChildCount();
        for (int i = 0; i < count; i++) {
            View ch = listView.getChildAt(i);
            if (ch == null || ch.getVisibility() != View.VISIBLE || ch.getMeasuredWidth() <= insetX * 2) {
                continue;
            }
            float l = ch.getX() + insetX;
            float r = ch.getX() + ch.getMeasuredWidth() - insetX;
            COMP_RECT.set(l, cy - halfH, r, cy + halfH);
            canvas.drawRoundRect(COMP_RECT, rad, rad, COMP_PAINT);
        }

        if (indicatorW > 0) {
            COMP_PAINT.setColor(activeCol);
            float l = indicatorX - padPx - addW;
            float r = indicatorX + indicatorW + padPx + addW;
            COMP_RECT.set(l, cy - halfH, r, cy + halfH);
            canvas.drawRoundRect(COMP_RECT, rad, rad, COMP_PAINT);
        }
        return true;
    }

    /** Поле поиска в виде капсулы M3 Expressive (Hinted search bar). */
    public static android.graphics.drawable.Drawable createSearchBackground(boolean isDark, android.widget.ImageView searchIcon, android.widget.ImageView closeIcon) {
        if (!design()) {
            return null;
        }
        int pri = primaryReadable(isDark);
        int onVar = onSurfaceVariant(isDark);
        if (searchIcon != null) {
            searchIcon.setColorFilter(pri, android.graphics.PorterDuff.Mode.SRC_IN);
        }
        if (closeIcon != null) {
            closeIcon.setColorFilter(onVar, android.graphics.PorterDuff.Mode.SRC_IN);
        }
        return Theme.createRoundRectDrawable(AndroidUtilities.dp(26), surfaceContainerHigh(isDark));
    }

    /** Экран PIN-кода / пароля в стиле калькулятора M3 Expressive (крупные тональные кружки и акцентные кнопки действий). */
    public static void stylePasscodeView(View bgFrame, android.widget.TextView titleView, android.widget.TextView subtitleView) {
        if (!design()) {
            return;
        }
        try {
            boolean d = dark();
            if (bgFrame != null) {
                bgFrame.setBackgroundColor(surfaceContainerLow(d));
            }
            if (titleView != null) {
                titleView.setTextColor(onSurface(d));
            }
            if (subtitleView != null) {
                subtitleView.setTextColor(onSurfaceVariant(d));
            }
        } catch (Throwable ignored) {
        }
    }

    /** Expressive color/typography for the existing digit-to-dot morph; animation logic remains untouched. */
    public static void stylePasscodeCharacter(android.widget.TextView view, boolean dot) {
        if (!design() || view == null) return;
        boolean d = dark();
        view.setTextColor(dot ? m3Accent(d) : onSurface(d));
        view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, dot ? 30 : 34);
        view.setTypeface(MEDIUM_TYPEFACE);
    }

    public static boolean stylePasscodeButton(android.view.ViewGroup btn, int index) {
        if (!design() || btn == null) {
            return false;
        }
        try {
            boolean d = dark();
            boolean isAction = index >= 10;
            int bgCol = isAction ? primaryContainer(d) : surface(d);
            if (d && !isAction) {
                bgCol = surfaceContainerHigh(true);
            }
            int fgCol = isAction ? primaryReadable(d) : onSurface(d);
            int subCol = onSurfaceVariant(d);
            android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
            gd.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            gd.setColor(bgCol);
            btn.setBackground(gd);
            for (int i = 0; i < btn.getChildCount(); i++) {
                View ch = btn.getChildAt(i);
                if (ch instanceof android.widget.TextView) {
                    android.widget.TextView tv = (android.widget.TextView) ch;
                    tv.setTextColor(tv.getTextSize() > AndroidUtilities.dp(16) ? fgCol : subCol);
                } else if (ch instanceof android.widget.ImageView) {
                    ((android.widget.ImageView) ch).setColorFilter(fgCol, android.graphics.PorterDuff.Mode.SRC_IN);
                }
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void styleButton(View btn, boolean filled) {
        if (btn == null || !design()) {
            return;
        }
        try {
            boolean d = dark();
            android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
            gd.setColor(filled ? m3Accent(d) : secondaryContainer(d));
            gd.setCornerRadius(AndroidUtilities.dp(999));
            btn.setBackground(gd);
        } catch (Throwable ignored) {
        }
    }

    /** M3 Expressive login field surface. Called once while the login page is built. */
    public static void styleLoginContainer(View container) {
        if (!design() || container == null) return;
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(surfaceContainerLow());
        bg.setCornerRadius(AndroidUtilities.dp(22));
        int left = container.getPaddingLeft(), top = container.getPaddingTop();
        int right = container.getPaddingRight(), bottom = container.getPaddingBottom();
        container.setBackground(bg);
        container.setPadding(left, top, right, bottom);
        // OutlineTextContainerView draws its own floating label outside the field.
        container.setClipToOutline(false);
        container.setElevation(0f);
    }

    /** Shared typography for onboarding and authentication headers. */
    public static void styleLoginHeader(android.widget.TextView title, android.widget.TextView subtitle) {
        if (!design()) return;
        if (title != null) {
            title.setTextColor(onSurface(dark()));
            title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 27);
            title.setTypeface(MEDIUM_TYPEFACE);
            title.setLetterSpacing(-0.015f);
        }
        if (subtitle != null) {
            subtitle.setTextColor(onSurfaceVariant(dark()));
            subtitle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 15);
            subtitle.setLineSpacing(AndroidUtilities.dp(3), 1f);
        }
    }

    public static void styleIntroButton(android.graphics.drawable.GradientDrawable bg, android.widget.TextView btn) {
        if (!design()) {
            return;
        }
        try {
            boolean d = dark();
            if (bg != null) {
                bg.setColor(m3Accent(d));
                bg.setCornerRadius(AndroidUtilities.dp(999));
            }
            if (btn != null) {
                btn.setTextColor(onM3Accent(d));
            }
        } catch (Throwable ignored) {
        }
    }

    public static void drawSectionStroke(Canvas canvas, RectF rect, float topRadius, float bottomRadius, float alpha) {
        // Чистые тональные поверхности M3 Expressive без жёстких рамок.
    }

    public static void attachUniversalList(final RecyclerView rlv) {
        if (rlv == null) {
            return;
        }
        String cls = rlv.getClass().getSimpleName();
        if ("DialogsRecyclerView".equals(cls)) {
            return;
        }
        rlv.addItemDecoration(new UniversalCards());
    }

    private static final class UniversalCards extends RecyclerView.ItemDecoration {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final android.graphics.Path path = new android.graphics.Path();
        private final float[] radii = new float[8];
        private View[] orderedViews = new View[16];

        private static boolean shouldDecorate(RecyclerView parent) {
            if (!design() || parent == null) {
                return false;
            }
            if (parent instanceof org.telegram.ui.Components.RecyclerListView
                    && ((org.telegram.ui.Components.RecyclerListView) parent).hasSections()) {
                return false;
            }
            return parent.getLayoutManager() instanceof androidx.recyclerview.widget.LinearLayoutManager
                    && ((androidx.recyclerview.widget.LinearLayoutManager) parent.getLayoutManager()).getOrientation() == RecyclerView.VERTICAL;
        }

        private static boolean isCardCell(View v) {
            if (v == null || v.getVisibility() != View.VISIBLE) {
                return false;
            }
            String n = v.getClass().getSimpleName();
            return n.contains("SettingsCell") || n.contains("CheckCell") || n.contains("TextCell")
                    || n.contains("SettingCell") || n.contains("NotificationsCheckCell")
                    || n.contains("DrawerActionCell") || n.contains("UserCell")
                    || n.contains("AccountSelectCell") || n.contains("TextDetailCell")
                    || n.contains("AboutLinkCell");
        }

        @Override
        public void getItemOffsets(Rect out, View view, RecyclerView parent, RecyclerView.State state) {
            if (shouldDecorate(parent) && isCardCell(view)) {
                int s = AndroidUtilities.dp(12);
                out.set(s, 0, s, 0);
            } else {
                out.set(0, 0, 0, 0);
            }
        }

        @Override
        public void onDraw(Canvas c, RecyclerView parent, RecyclerView.State state) {
            if (!shouldDecorate(parent)) {
                return;
            }
            int n = parent.getChildCount();
            if (n == 0) {
                return;
            }
            if (orderedViews.length < n) {
                orderedViews = new View[Math.max(n, orderedViews.length * 2)];
            }
            boolean hasCards = false;
            for (int i = 0; i < n; i++) {
                if (isCardCell(parent.getChildAt(i))) { hasCards = true; break; }
            }
            if (!hasCards) return;
            sortChildrenByTop(parent, n, orderedViews);
            int g = AndroidUtilities.dp(1f);
            float R = AndroidUtilities.dp(24), r = AndroidUtilities.dp(4);
            int slop = AndroidUtilities.dp(4);
            int fillCol = cardColor();
            for (int i = 0; i < n; i++) {
                View v = orderedViews[i];
                if (!isCardCell(v)) {
                    continue;
                }
                float ty = v.getTranslationY();
                boolean prev = i > 0 && isCardCell(orderedViews[i - 1])
                        && Math.abs(orderedViews[i - 1].getBottom() + orderedViews[i - 1].getTranslationY() - (v.getTop() + ty)) < slop;
                boolean next = i < n - 1 && isCardCell(orderedViews[i + 1])
                        && Math.abs(orderedViews[i + 1].getTop() + orderedViews[i + 1].getTranslationY() - (v.getBottom() + ty)) < slop;
                float top = prev ? r : R, bot = next ? r : R;
                radii[0] = radii[1] = radii[2] = radii[3] = top;
                radii[4] = radii[5] = radii[6] = radii[7] = bot;
                rect.set(v.getLeft(), v.getTop() + ty + g, v.getRight(), v.getBottom() + ty - g);
                path.reset();
                path.addRoundRect(rect, radii, android.graphics.Path.Direction.CW);
                paint.setColor(fillCol);
                paint.setAlpha((int) (255 * v.getAlpha()));
                c.drawPath(path, paint);
            }
            for (int i = 0; i < n; i++) orderedViews[i] = null;
        }
    }
}

