package org.telegram.ui;

import android.content.SharedPreferences;
import android.content.Context;
import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.TelegyouLang;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;

import java.util.HashMap;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.Map;

/** Telegyou: кто печатает тебе в личке. Текст набора Telegram не присылает — только сам факт. */
public class TelegyouTyping {

    private static final HashMap<String, Long> LAST = new HashMap<>();
    private static final HashMap<String, Active> ACTIVE = new HashMap<>();
    private static View banner;
    private static int rotation = 0;
    private static boolean dismissed;
    private static final Runnable ROTATE = new Runnable() {
        @Override public void run() { dismissed = false; showNext(); }
    };

    private static final class Active {
        final int account; final long userId; final String name; final String kind;
        long updated;
        Active(int account, long userId, String name, String kind, long updated) {
            this.account = account; this.userId = userId; this.name = name; this.kind = kind; this.updated = updated;
        }
    }

    public static int position() {
        return prefs().getInt("position", 1); // 0=top, 1=bottom
    }

    public static void setPosition(int value) {
        prefs().edit().putInt("position", value == 0 ? 0 : 1).apply();
        AndroidUtilities.runOnUIThread(() -> { dismissed = false; showNext(); });
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("telegyou_typing", Context.MODE_PRIVATE);
    }

    public static boolean enabled() {
        return prefs().getBoolean("on", true);
    }

    public static void setEnabled(boolean v) {
        prefs().edit().putBoolean("on", v).apply();
    }

    private static String kind(TLRPC.SendMessageAction a) {
        if (a instanceof TLRPC.TL_sendMessageTypingAction) return "typing";
        if (a instanceof TLRPC.TL_sendMessageRecordAudioAction) return "audio";
        if (a instanceof TLRPC.TL_sendMessageRecordRoundAction) return "round";
        return null;
    }

    public static String label(String kind) {
        if ("typing".equals(kind) || "печатает тебе".equals(kind)) return TelegyouLang.t("печатает тебе");
        if ("audio".equals(kind) || "записывает тебе голосовое".equals(kind)) return TelegyouLang.t("записывает тебе голосовое");
        if ("round".equals(kind) || "записывает тебе кружок".equals(kind)) return TelegyouLang.t("записывает тебе кружок");
        return TelegyouLang.t(kind);
    }

    /** Вызывается из MessagesController для личных чатов. */
    public static void on(final int account, final long userId, TLRPC.SendMessageAction action) {
        final String kind = kind(action);
        if (kind == null || userId <= 0) {
            return;
        }
        AndroidUtilities.runOnUIThread(() -> {
            try {
                if (!enabled()) {
                    return;
                }
                TLRPC.User user = MessagesController.getInstance(account).getUser(userId);
                if (user == null || user.bot || user.self) {
                    return;
                }
                String key = account + ":" + userId;
                long now = System.currentTimeMillis();
                Long last = LAST.get(key + ":" + kind);
                if (last == null || now - last >= 60000) {
                    LAST.put(key + ":" + kind, now);
                    remember(account, userId, UserObject.getUserName(user), kind, now);
                }
                String name = UserObject.getUserName(user);
                ACTIVE.put(key, new Active(account, userId, name, kind, now));
                pruneActive(now);
                if (ApplicationLoader.mainInterfacePaused) return;
                BaseFragment f = LaunchActivity.getSafeLastFragment();
                if (f == null || f.getParentActivity() == null) return;
                if (f instanceof ChatActivity && ((ChatActivity) f).getDialogId() == userId) {
                    ACTIVE.remove(key);
                }
                dismissed = false;
                showNext();
            } catch (Throwable t) {
                FileLog.e(t);
            }
        });
    }

    private static void pruneActive(long now) {
        Iterator<Map.Entry<String, Active>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) if (now - it.next().getValue().updated > 9000) it.remove();
    }

    private static void removeBanner() {
        AndroidUtilities.cancelRunOnUIThread(ROTATE);
        if (banner != null && banner.getParent() instanceof ViewGroup) {
            ((ViewGroup) banner.getParent()).removeView(banner);
        }
        banner = null;
    }

    private static void showNext() {
        Activity activity = LaunchActivity.instance;
        if (activity == null || activity.isFinishing() || activity.getWindow() == null || dismissed) return;
        long now = System.currentTimeMillis();
        pruneActive(now);
        ArrayList<Active> users = new ArrayList<>(ACTIVE.values());
        if (users.isEmpty()) { removeBanner(); return; }
        users.sort((a, b) -> Long.compare(b.updated, a.updated));
        Active current = users.get(Math.floorMod(rotation++, users.size()));
        showCard(current.name, label(current.kind), users.size() > 1 ? "+" + (users.size() - 1) : "", () -> openChat(current.account, current.userId));
        AndroidUtilities.cancelRunOnUIThread(ROTATE);
        AndroidUtilities.runOnUIThread(ROTATE, 3500);
    }

    private static void openChat(int account, long userId) {
        BaseFragment f = LaunchActivity.getSafeLastFragment();
        if (f == null) return;
        Bundle args = new Bundle();
        args.putLong("user_id", userId);
        try { f.presentFragment(new ChatActivity(args)); } catch (Throwable ignored) { }
    }

    /** Достижение использует ту же скруглённую, смахиваемую карточку, что и typing. */
    public static void showAchievement(String title, String detail) {
        AndroidUtilities.runOnUIThread(() -> showCard(TelegyouLang.t("Достижение"), title + (detail == null || detail.length() == 0 ? "" : " · " + detail), "★", null));
    }

    private static void showCard(String title, String detail, String count, Runnable click) {
        Activity activity = LaunchActivity.instance;
        if (activity == null || activity.isFinishing() || activity.getWindow() == null) return;
        ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
        removeBanner();
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        int pad = AndroidUtilities.dp(14);
        card.setPadding(pad, AndroidUtilities.dp(11), pad, AndroidUtilities.dp(11));
        GradientDrawable bg = new GradientDrawable();
        int accent = org.telegram.messenger.TelegyouTheme.accent();
        bg.setColor(org.telegram.ui.TelegyouUi.mix(0xFF25232B, accent, 0.24f));
        bg.setCornerRadius(AndroidUtilities.dp(22));
        bg.setStroke(AndroidUtilities.dp(1), 0x44FFFFFF);
        card.setBackground(bg);
        card.setElevation(AndroidUtilities.dp(7));
        LinearLayout text = new LinearLayout(activity);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(activity); t.setText(title); t.setTextColor(Color.WHITE); t.setTextSize(14); t.setTypeface(android.graphics.Typeface.DEFAULT, 1);
        TextView d = new TextView(activity); d.setText(detail); d.setTextColor(0xDDFFFFFF); d.setTextSize(13); d.setSingleLine(true); d.setEllipsize(android.text.TextUtils.TruncateAt.END);
        text.addView(t); text.addView(d);
        card.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (count != null && count.length() > 0) {
            TextView n = new TextView(activity); n.setText(count); n.setTextColor(Color.WHITE); n.setTextSize(13); n.setTypeface(android.graphics.Typeface.DEFAULT, 1); n.setGravity(Gravity.CENTER);
            n.setPadding(AndroidUtilities.dp(9), 0, AndroidUtilities.dp(9), 0);
            card.addView(n, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, AndroidUtilities.dp(30)));
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                position() == 0 ? Gravity.TOP | Gravity.CENTER_HORIZONTAL : Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.leftMargin = lp.rightMargin = AndroidUtilities.dp(14);
        if (position() == 0) lp.topMargin = AndroidUtilities.statusBarHeight + AndroidUtilities.dp(10);
        else lp.bottomMargin = AndroidUtilities.navigationBarHeight + AndroidUtilities.dp(18);
        decor.addView(card, lp);
        banner = card;
        if (click != null) card.setOnClickListener(v -> click.run());
        final float[] start = new float[2];
        card.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) { start[0] = e.getX(); start[1] = e.getY(); return false; }
            if (e.getAction() == MotionEvent.ACTION_UP && Math.abs(e.getX() - start[0]) > AndroidUtilities.dp(55)) {
                dismissed = true; removeBanner(); return true;
            }
            return false;
        });
        card.setAlpha(0f); card.setTranslationY(position() == 0 ? -AndroidUtilities.dp(50) : AndroidUtilities.dp(50));
        card.animate().alpha(1f).translationY(0).setDuration(220).start();
        AndroidUtilities.runOnUIThread(() -> { if (banner == card && click == null) removeBanner(); }, 5000);
    }

    private static void remember(int account, long userId, String name, String kind, long time) throws Exception {
        JSONArray old = history();
        JSONArray fresh = new JSONArray();
        JSONObject o = new JSONObject();
        o.put("acc", account);
        o.put("id", userId);
        o.put("n", name);
        o.put("k", kind);
        o.put("d", time);
        fresh.put(o);
        for (int i = 0; i < old.length() && fresh.length() < 60; i++) {
            fresh.put(old.getJSONObject(i));
        }
        prefs().edit().putString("log", fresh.toString()).apply();
    }

    public static JSONArray history() {
        try {
            return new JSONArray(prefs().getString("log", "[]"));
        } catch (Throwable t) {
            return new JSONArray();
        }
    }

    public static void clear() {
        prefs().edit().remove("log").apply();
    }
}
