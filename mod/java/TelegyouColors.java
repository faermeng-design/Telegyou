package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.util.SparseIntArray;

import org.telegram.ui.ActionBar.Theme;

/**
 * Telegyou: свои цвета поверх любой темы Telegram (сообщения, текст, ссылки, список чатов, фон).
 * Для каждой группы хранится выбранный цвет; 0 — «как в теме» (или Material 3 Expressive, если дизайн включён).
 */
public class TelegyouColors {

    public static final int OUT = 0, IN = 1, OUT_TEXT = 2, IN_TEXT = 3, LINK = 4, SEND = 5,
            BADGE = 6, NAME = 7, PREVIEW = 8, CHAT_BG = 9, APP_BG = 10, MUTED_BADGE = 11;

    public static final String[] TITLES = {
            "Мои сообщения", "Сообщения собеседника", "Текст моих сообщений", "Текст собеседника",
            "Ссылки в сообщениях", "Кнопки отправки и микрофона", "Непрочитанные со звуком",
            "Имена в списке чатов", "Текст в списке чатов", "Фон чата", "Фон приложения (для тёмных тем)", "Непрочитанные без звука"};

    public static final int[] PALETTE = {
            0xFFFFFFFF, 0xFF000000, 0xFF2A2B2F, 0xFF9B5CFF, 0xFF6D28D9, 0xFF38BDF8, 0xFF2563EB,
            0xFF2DD4BF, 0xFF16A34A, 0xFFA3E635, 0xFFFACC15, 0xFFFB923C, 0xFFEF4444, 0xFFEC4899};

    public static final int[] DARK = {
            0xFF000000, 0xFF111113, 0xFF1B1C1F, 0xFF070B1E, 0xFF1A080E, 0xFF06140D, 0xFF0F0828,
            0xFF05141C, 0xFF16100C, 0xFF241033, 0xFF0B2230, 0xFF2A0F18};

    private static volatile SparseIntArray map;
    private static volatile int appBg;
    /** Защита от повторного входа: override вызывается изнутри Theme.getColor. */
    private static final ThreadLocal<boolean[]> BUSY = new ThreadLocal<boolean[]>() {
        @Override
        protected boolean[] initialValue() {
            return new boolean[1];
        }
    };

    public static int[] palette(int group) {
        return group == CHAT_BG || group == APP_BG ? DARK : PALETTE;
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("telegyou_colors", Context.MODE_PRIVATE);
    }

    // Theme lookups run on the UI and rendering threads. Publish one immutable snapshot.
    private static volatile int[] chosen;
    private static synchronized int[] loadColors() {
        if (chosen != null) return chosen;
        if (ApplicationLoader.applicationContext == null) return null;
        SharedPreferences storage = prefs();
        int[] values = new int[MUTED_BADGE + 1];
        for (int i = 0; i < values.length; i++) {
            try { values[i] = storage.getInt("g" + i, 0); }
            catch (ClassCastException stale) { values[i] = 0; }
        }
        return chosen = values;
    }

    public static int get(int group) {
        int[] values = chosen;
        if (values == null) values = loadColors();
        return values != null && group >= 0 && group < values.length ? values[group] : 0;
    }

    private static synchronized void invalidateColors() {
        chosen = null;
        map = null;
    }

    private static final class ChatPalette {
        int version;
        int background;
        boolean customAccent;
    }
    private static volatile ChatPalette chatPalette;
    private static ChatPalette chatPalette() {
        ChatPalette p = chatPalette;
        int version = TelegyouTheme.version;
        if (p == null || p.version != version) {
            p = new ChatPalette();
            p.version = version;
            p.customAccent = !TelegyouTheme.accentAuto();
            if (TelegyouTheme.hasCustomBackground()) p.background = TelegyouTheme.bgColor();
            chatPalette = p;
        }
        return p;
    }

    public static int chatBackground() {
        int explicit = get(CHAT_BG);
        if (explicit != 0) return explicit;
        return TelegyouExpressive.design() ? (chatPalette().background != 0 ? chatPalette().background : 0xFF000000) : 0;
    }

    // Per-dialog themes have their own table and bypass Theme.getColor.
    public static Integer chatOverride(int key, boolean dark) {
        SparseIntArray colors = map();
        if (colors != null) {
            int index = colors.indexOfKey(key);
            if (index >= 0) return colors.valueAt(index);
        }
        if (!chatPalette().customAccent || !TelegyouExpressive.design()) return null;
        return TelegyouExpressive.overrideThemeColor(key, dark);
    }

    public static void set(int group, int color) {
        prefs().edit().putInt("g" + group, color).apply();
        invalidateColors();
        Theme.refreshThemeColors();
    }

    public static void reset() {
        prefs().edit().clear().apply();
        invalidateColors();
        Theme.refreshThemeColors();
    }

    private static boolean light(int c) {
        return 0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c) > 150;
    }

    // Cache sRGB conversion once. No allocations or exponentiation in the draw loop.
    private static final class Linear {
        static final float[] CHANNEL = new float[256];
        static {
            for (int i = 0; i < 256; i++) {
                double c = i / 255.0;
                CHANNEL[i] = (float)(c <= .04045 ? c / 12.92 : Math.pow((c + .055) / 1.055, 2.4));
            }
        }
    }

    private static float luminance(int rgb) {
        float[] c = Linear.CHANNEL;
        return .2126f * c[(rgb >> 16) & 255] + .7152f * c[(rgb >> 8) & 255] + .0722f * c[rgb & 255];
    }

    public static int readable(int ink, int bubble) {
        if ((bubble >>> 24) != 255) return ink;
        float bg = luminance(bubble) + .05f;
        float fg = luminance(ink) + .05f;
        if ((ink >>> 24) >= 200 && Math.max(fg, bg) >= 3f * Math.min(fg, bg)) return ink;
        return bg * bg >= .0525f ? 0xff000000 : 0xffffffff;
    }

    private static int on(int c) {
        return light(c) ? 0xFF111111 : 0xFFFFFFFF;
    }

    private static int shade(int c) {
        int to = light(c) ? 0 : 255;
        return Color.rgb(Color.red(c) + (to - Color.red(c)) / 7, Color.green(c) + (to - Color.green(c)) / 7,
                Color.blue(c) + (to - Color.blue(c)) / 7);
    }

    private static void put(SparseIntArray m, int color, int... keys) {
        for (int k : keys) {
            m.put(k, color);
        }
    }

    private static SparseIntArray build() {
        SparseIntArray m = new SparseIntArray();
        appBg = get(APP_BG);
        int c = get(OUT);
        if (c != 0) {
            put(m, c, Theme.key_chat_outBubble);
            put(m, shade(c), Theme.key_chat_outBubbleSelected);
            put(m, 0, Theme.key_chat_outBubbleGradient1, Theme.key_chat_outBubbleGradient2, Theme.key_chat_outBubbleGradient3);
            put(m, on(c), Theme.key_chat_messageTextOut, Theme.key_chat_messageLinkOut, Theme.key_chat_outTimeText,
                    Theme.key_chat_outSentCheck, Theme.key_chat_outSentCheckRead, Theme.key_chat_outReplyLine,
                    Theme.key_chat_outReplyNameText, Theme.key_chat_outReplyMessageText);
        }
        c = get(IN);
        if (c != 0) {
            put(m, c, Theme.key_chat_inBubble);
            put(m, shade(c), Theme.key_chat_inBubbleSelected);
            put(m, on(c), Theme.key_chat_messageTextIn, Theme.key_chat_messageLinkIn, Theme.key_chat_inTimeText,
                    Theme.key_chat_inReplyLine, Theme.key_chat_inReplyNameText, Theme.key_chat_inReplyMessageText);
        }
        c = get(OUT_TEXT);
        if (c != 0) {
            put(m, c, Theme.key_chat_messageTextOut);
        }
        c = get(IN_TEXT);
        if (c != 0) {
            put(m, c, Theme.key_chat_messageTextIn);
        }
        c = get(LINK);
        if (c != 0) {
            put(m, c, Theme.key_chat_messageLinkIn, Theme.key_chat_messageLinkOut);
        }
        c = get(SEND);
        if (c != 0) {
            put(m, c, Theme.key_chat_messagePanelSend, Theme.key_chat_messagePanelVoiceBackground);
            put(m, on(c), Theme.key_chat_messagePanelVoicePressed);
        }
        c = get(MUTED_BADGE);
        if (c != 0) put(m, c, Theme.key_chats_unreadCounterMuted, Theme.key_topics_unreadCounterMuted);
        c = get(BADGE);
        if (c != 0) {
            put(m, c, Theme.key_chats_unreadCounter, Theme.key_chats_tabUnreadActiveBackground);
            put(m, on(c), Theme.key_chats_unreadCounterText);
        }
        c = get(NAME);
        if (c != 0) {
            put(m, c, Theme.key_chats_name, Theme.key_chats_nameArchived);
        }
        c = get(PREVIEW);
        if (c != 0) {
            put(m, c, Theme.key_chats_message, Theme.key_chats_message_threeLines, Theme.key_chats_messageArchived);
        }
        c = get(CHAT_BG);
        if (c != 0) {
            put(m, c, Theme.key_chat_wallpaper, Theme.key_chat_wallpaper_gradient_to1);
            put(m, 0, Theme.key_chat_wallpaper_gradient_to2, Theme.key_chat_wallpaper_gradient_to3);
        }
        return m;
    }

    private static SparseIntArray map() {
        SparseIntArray m = map;
        if (m == null) {
            if (ApplicationLoader.applicationContext == null) {
                return null;
            }
            try {
                synchronized (TelegyouColors.class) {
                    m = map;
                    if (m == null) map = m = build();
                }
            } catch (Throwable t) {
                return null;
            }
        }
        return m;
    }

    private static boolean appBgKey(int key) {
        return key == Theme.key_windowBackgroundWhite || key == Theme.key_windowBackgroundGray
                || key == Theme.key_actionBarDefault || key == Theme.key_dialogBackground
                || key == Theme.key_graySection || key == Theme.key_player_background;
    }

    /** Свой цвет для ключа темы или null, если ключ не переопределён. table — цвета текущей темы. */
    public static Integer override(int key, SparseIntArray table) {
        boolean[] busy = BUSY.get();
        if (busy[0]) {
            return null;
        }
        busy[0] = true;
        try {
            return overrideInner(key, table);
        } finally {
            busy[0] = false;
        }
    }

    private static Integer overrideInner(int key, SparseIntArray table) {
        SparseIntArray m = map();
        if (m != null) {
            int i = m.indexOfKey(key);
            if (i >= 0) {
                return m.valueAt(i);
            }
        }
        if (m != null && appBgKey(key)) {
            int c = appBg;
            if (c != 0 && table != null && !light(table.get(Theme.key_windowBackgroundWhite, 0xFFFFFFFF))) {
                if (key == Theme.key_graySection) {
                    return shade(c);
                }
                return c;
            }
        }
        try {
            if (TelegyouExpressive.design()) {
                boolean isDark = table == null || !light(table.get(Theme.key_windowBackgroundWhite, 0xFFFFFFFF));
                Integer m3 = TelegyouExpressive.overrideThemeColor(key, isDark);
                if (m3 != null) {
                    return m3;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** Подставить свои цвета в готовую таблицу темы (сначала M3, затем пользовательские переопределения). */
    public static void apply(SparseIntArray colors) {
        try {
            TelegyouExpressive.applyThemeColors(colors);
            SparseIntArray m = map();
            if (m == null) {
                return;
            }
            for (int i = 0; i < m.size(); i++) {
                if (m.valueAt(i) == 0) {
                    colors.delete(m.keyAt(i));
                } else {
                    colors.put(m.keyAt(i), m.valueAt(i));
                }
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }
}
