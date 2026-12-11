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

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("telegyou_theme", Context.MODE_PRIVATE);
    }

    /** Тумблер «Дизайн в окнах Telegram» (без учёта режима Glassmorphism). */
    public static boolean designRaw() {
        return prefs().getBoolean("design_on", true);
    }

    /** Общий переключатель «Дизайн Telegyou» (активен в режиме M3 Expressive). */
    // design() вызывается при каждом запросе цвета темы, поэтому значение кэшируется
    // и пересчитывается только после смены дизайна (TelegyouDesignSwitch.version).
    private static volatile int designVer = Integer.MIN_VALUE;
    private static volatile boolean designOn;

    public static boolean design() {
        int v = TelegyouDesignSwitch.version;
        if (designVer != v) {
            boolean on;
            try {
                on = TelegyouTheme.accentAuto() && TelegyouDesignSwitch.expressive() && prefs().getBoolean("design_on", true);
            } catch (Throwable t) {
                on = false;
            }
            designOn = on;
            designVer = v;
        }
        return designOn;
    }

    public static void setDesign(boolean on) {
        prefs().edit().putBoolean("design_on", on).apply();
        TelegyouDesignSwitch.version++;
        changed();
    }

    /** Карточки Material 3 Expressive в списке чатов. */
    public static boolean cards() {
        return design() && prefs().getBoolean("m3_cards", true);
    }

    public static void setCards(boolean on) {
        prefs().edit().putBoolean("m3_cards", on).apply();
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

    // ---- цвета ролей Material 3 для чатов ----

    private static int primaryReadable(boolean isDark) {
        int acc = TelegyouTheme.accent();
        return isDark
                ? ColorUtils.blendARGB(acc, 0xFFFFFFFF, 0.24f)
                : ColorUtils.blendARGB(acc, 0xFF000000, 0.14f);
    }

    private static int onContainer(int container) {
        return ColorUtils.calculateLuminance(container) > 0.42 ? 0xFF1B1826 : 0xFFF4F1FA;
    }

    public static int chatSurface(boolean isDark) {
        int acc = TelegyouTheme.accent();
        return isDark
                ? ColorUtils.blendARGB(0xFF0E0E13, acc, 0.04f)
                : ColorUtils.blendARGB(0xFFFAF9FD, acc, 0.03f);
    }

    /** Переопределение ролей цветов Telegram для чата M3 (если пользователь не задал свой цвет в TelegyouColors). */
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
     * Здесь нельзя вызывать Theme.getColor / dark() / outBubble() / inBubble() — это бесконечная рекурсия
     * (именно она вешала приложение на заставке). Тёмность темы приходит параметром isDark.
     */
    public static Integer overrideThemeColor(int key, boolean isDark) {
        if (!isOverrideKey(key) || !design()) {
            return null;
        }
        int acc = TelegyouTheme.accent();
        int outBg = m3OutBubble(isDark);
        int onOut = onContainer(outBg);
        int onIn = isDark ? 0xFFEBE9F2 : 0xFF1C1B22;
        int pri = primaryReadable(isDark);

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
        if (key == Theme.key_chat_messagePanelVoicePressed) return TelegyouTheme.onAccent();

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

    // ---- список чатов ----

    private static final int TAG = 0x7e1e9001;

    public static void attachDialogs(RecyclerView list) {
        if (list == null || list.getTag(TAG) != null) {
            return;
        }
        list.setTag(TAG, Boolean.TRUE);
        list.addItemDecoration(new Cards());
    }

    private static final float SIDE = 10, GAP = 1.5f, RADIUS = 26, INNER = 8;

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
        return surfaceContainer();
    }

    public static int unreadColor() {
        return ColorUtils.blendARGB(surfaceContainer(), TelegyouTheme.accent(), dark() ? 0.22f : 0.14f);
    }

    public static int pinnedColor() {
        return ColorUtils.blendARGB(surfaceContainer(), TelegyouTheme.accent(), dark() ? 0.12f : 0.08f);
    }

    // ---- нижняя панель (вкладки) ----

    public static int tabsStyle() { return prefs().getInt("tabs_style", 0); }

    public static void setTabsStyle(int style) {
        prefs().edit().putInt("tabs_style", Math.max(0, Math.min(2, style))).apply();
    }

    public static void styleTabs(final android.view.ViewGroup tabs, android.graphics.drawable.Drawable original, int marginDp) {
        if (tabs == null) return;
        if (!design() || tabsStyle() == 2) { tabs.setBackground(original); return; }
        tabs.setBackground(new TabsBg(tabs, AndroidUtilities.dp(marginDp), tabsStyle()));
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
        folders.setBackground(new FoldersBg(folders));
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

    private static class Cards extends RecyclerView.ItemDecoration {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final android.graphics.Path path = new android.graphics.Path();
        private final float[] radii = new float[8];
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
            int g = AndroidUtilities.dp(GAP);
            float R = AndroidUtilities.dp(RADIUS), r = AndroidUtilities.dp(INNER);
            int slop = AndroidUtilities.dp(3);
            for (int i = 0; i < n; i++) {
                View v = parent.getChildAt(i);
                if (!card(v)) {
                    continue;
                }
                float ty = v.getTranslationY();
                boolean prev = i > 0 && card(parent.getChildAt(i - 1)) && Math.abs(parent.getChildAt(i - 1).getBottom() + parent.getChildAt(i - 1).getTranslationY() - (v.getTop() + ty)) < slop;
                boolean next = i < n - 1 && card(parent.getChildAt(i + 1)) && Math.abs(parent.getChildAt(i + 1).getTop() + parent.getChildAt(i + 1).getTranslationY() - (v.getBottom() + ty)) < slop;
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
                paint.setColor(unread ? unreadColor() : dc.getIsPinned() ? pinnedColor() : cardColor());
                paint.setAlpha((int) (255 * v.getAlpha()));
                c.drawPath(path, paint);
                if (unread) {
                    bar.setColor(TelegyouTheme.accent());
                    bar.setAlpha((int) (255 * v.getAlpha()));
                    float cy = rect.centerY();
                    float bh = AndroidUtilities.dp(18);
                    c.drawRoundRect(rect.left + AndroidUtilities.dp(3), cy - bh, rect.left + AndroidUtilities.dp(6.5f), cy + bh, AndroidUtilities.dp(2), AndroidUtilities.dp(2), bar);
                }
            }
        }
    }

    // ---- Material 3 Expressive: роли цветов и компоненты для всего приложения ----

    public static int surface() {
        int acc = TelegyouTheme.accent();
        if (dark()) {
            return ColorUtils.blendARGB(TelegyouTheme.bgColor(), acc, 0.08f);
        }
        return ColorUtils.blendARGB(0xFFF4EFFA, acc, 0.06f);
    }

    public static int surfaceContainerLow() {
        return ColorUtils.blendARGB(surface(), TelegyouTheme.accent(), dark() ? 0.12f : 0.11f);
    }

    public static int surfaceContainer() {
        if (!dark()) {
            return ColorUtils.blendARGB(0xFFFFFFFF, TelegyouTheme.accent(), 0.03f);
        }
        return ColorUtils.blendARGB(surface(), TelegyouTheme.accent(), 0.18f);
    }

    public static int surfaceContainerHigh() {
        if (!dark()) {
            return ColorUtils.blendARGB(0xFFFFFFFF, TelegyouTheme.accent(), 0.08f);
        }
        return ColorUtils.blendARGB(surface(), TelegyouTheme.accent(), 0.24f);
    }

    public static int primaryContainer() {
        return ColorUtils.blendARGB(surface(), TelegyouTheme.accent(), dark() ? 0.36f : 0.24f);
    }

    public static int secondaryContainer() {
        return ColorUtils.blendARGB(surface(), TelegyouTheme.accent(), dark() ? 0.26f : 0.17f);
    }

    public static int outlineVariant() {
        return ColorUtils.setAlphaComponent(TelegyouTheme.accent(), dark() ? 65 : 50);
    }

    /** Глобальная подмена ключевых цветов Telegram под Material You / M3 Expressive (без рекурсии). */
    public static int colorForKey(int key, int base) {
        if (!design()) {
            return base;
        }
        if (key == Theme.key_windowBackgroundWhite || key == Theme.key_actionBarDefault) {
            return surface();
        }
        if (key == Theme.key_windowBackgroundGray || key == Theme.key_windowBackgroundGrayShadow) {
            return surfaceContainerLow();
        }
        if (key == Theme.key_actionBarDefaultSubmenuBackground || key == Theme.key_dialogBackground) {
            return surfaceContainerHigh();
        }
        if (key == Theme.key_dialogBackgroundGray) {
            return surfaceContainer();
        }
        if (key == Theme.key_chats_actionBackground
                || key == Theme.key_featuredStickers_addButton
                || key == Theme.key_switchTrackChecked
                || key == Theme.key_checkboxCheck
                || key == Theme.key_radioBackgroundChecked
                || key == Theme.key_windowBackgroundWhiteBlueText4
                || key == Theme.key_windowBackgroundWhiteBlueHeader
                || key == Theme.key_actionBarTabActiveText
                || key == Theme.key_actionBarTabLine
                || key == Theme.key_chats_unreadCounter
                || key == Theme.key_dialogTextBlue2) {
            return TelegyouTheme.accent();
        }
        if (key == Theme.key_chats_actionIcon || key == Theme.key_featuredStickers_buttonText) {
            return TelegyouTheme.onAccent();
        }
        if (key == Theme.key_divider) {
            return outlineVariant();
        }
        return base;
    }

    public static void stylePopup(View popupLayout) {
        if (popupLayout == null || !design()) {
            return;
        }
        try {
            android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
            gd.setColor(surfaceContainerHigh());
            gd.setCornerRadius(AndroidUtilities.dp(24));
            gd.setStroke(AndroidUtilities.dp(1), outlineVariant());
            popupLayout.setBackground(gd);
            popupLayout.setElevation(AndroidUtilities.dp(8));
        } catch (Throwable ignored) {
        }
    }

    public static void styleDialog(View dialogRoot) {
        if (dialogRoot == null || !design()) {
            return;
        }
        try {
            android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
            gd.setColor(surfaceContainerHigh());
            gd.setCornerRadius(AndroidUtilities.dp(28));
            gd.setStroke(AndroidUtilities.dp(1), outlineVariant());
            dialogRoot.setBackground(gd);
        } catch (Throwable ignored) {
        }
    }

    public static void styleSheet(View sheetRoot) {
        if (sheetRoot == null || !design()) {
            return;
        }
        try {
            float r = AndroidUtilities.dp(28);
            android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
            gd.setColor(surfaceContainerHigh());
            gd.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
            sheetRoot.setBackground(gd);
        } catch (Throwable ignored) {
        }
    }

    public static void styleFab(View fab) {
        if (fab == null || !design()) {
            return;
        }
        try {
            fab.setClipToOutline(true);
            fab.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), AndroidUtilities.dp(20));
                }
            });
            fab.setElevation(AndroidUtilities.dp(6));
        } catch (Throwable ignored) {
        }
    }

    public static void styleButton(View btn, boolean filled) {
        if (btn == null || !design()) {
            return;
        }
        try {
            android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
            gd.setColor(filled ? TelegyouTheme.accent() : secondaryContainer());
            gd.setCornerRadius(AndroidUtilities.dp(999));
            btn.setBackground(gd);
        } catch (Throwable ignored) {
        }
    }

    public static void styleIntroButton(android.graphics.drawable.GradientDrawable bg, android.widget.TextView btn) {
        if (!design()) {
            return;
        }
        try {
            if (bg != null) {
                bg.setColor(TelegyouTheme.accent());
            }
            if (btn != null) {
                btn.setTextColor(TelegyouTheme.onAccent());
            }
        } catch (Throwable ignored) {
        }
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

        private static boolean isCardCell(View v) {
            if (v == null || v.getVisibility() != View.VISIBLE) {
                return false;
            }
            String n = v.getClass().getSimpleName();
            return n.contains("SettingsCell") || n.contains("CheckCell") || n.contains("TextCell")
                    || n.contains("SettingCell") || n.contains("NotificationsCheckCell")
                    || n.contains("DrawerActionCell") || n.contains("UserCell")
                    || n.contains("AccountSelectCell");
        }

        @Override
        public void getItemOffsets(Rect out, View view, RecyclerView parent, RecyclerView.State state) {
            if (design() && isCardCell(view) && parent.getLayoutManager() instanceof androidx.recyclerview.widget.LinearLayoutManager
                    && ((androidx.recyclerview.widget.LinearLayoutManager) parent.getLayoutManager()).getOrientation() == RecyclerView.VERTICAL) {
                int s = AndroidUtilities.dp(12);
                out.set(s, 0, s, 0);
            } else {
                out.set(0, 0, 0, 0);
            }
        }

        @Override
        public void onDraw(Canvas c, RecyclerView parent, RecyclerView.State state) {
            if (!design()) {
                return;
            }
            if (!(parent.getLayoutManager() instanceof androidx.recyclerview.widget.LinearLayoutManager)
                    || ((androidx.recyclerview.widget.LinearLayoutManager) parent.getLayoutManager()).getOrientation() != RecyclerView.VERTICAL) {
                return;
            }
            int n = parent.getChildCount();
            int g = AndroidUtilities.dp(2.5f);
            float R = AndroidUtilities.dp(18), r = AndroidUtilities.dp(6);
            int slop = AndroidUtilities.dp(4);
            paint.setColor(surfaceContainer());
            for (int i = 0; i < n; i++) {
                View v = parent.getChildAt(i);
                if (!isCardCell(v)) {
                    continue;
                }
                float ty = v.getTranslationY();
                boolean prev = i > 0 && isCardCell(parent.getChildAt(i - 1))
                        && Math.abs(parent.getChildAt(i - 1).getBottom() + parent.getChildAt(i - 1).getTranslationY() - (v.getTop() + ty)) < slop;
                boolean next = i < n - 1 && isCardCell(parent.getChildAt(i + 1))
                        && Math.abs(parent.getChildAt(i + 1).getTop() + parent.getChildAt(i + 1).getTranslationY() - (v.getBottom() + ty)) < slop;
                float top = prev ? r : R, bot = next ? r : R;
                radii[0] = radii[1] = radii[2] = radii[3] = top;
                radii[4] = radii[5] = radii[6] = radii[7] = bot;
                rect.set(v.getLeft(), v.getTop() + ty + g, v.getRight(), v.getBottom() + ty - g);
                path.reset();
                path.addRoundRect(rect, radii, android.graphics.Path.Direction.CW);
                paint.setAlpha((int) (255 * v.getAlpha()));
                c.drawPath(path, paint);
            }
        }
    }
}
