package org.telegram.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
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
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;

/** Telegyou: кто печатает тебе в личке. Текст набора Telegram не присылает — только сам факт. */
public class TelegyouTyping {

    private static final HashMap<String, Long> LAST = new HashMap<>();
    private static final HashMap<String, Long> mutedUntil = new HashMap<>();

    private static boolean muted(int account, long userId) {
        long now = android.os.SystemClock.elapsedRealtime();
        Iterator<Long> deadlines = mutedUntil.values().iterator();
        while (deadlines.hasNext()) if (deadlines.next() <= now) deadlines.remove();
        return mutedUntil.containsKey(account + ":" + userId);
    }

    private static void mute(int account, long userId) {
        mutedUntil.put(account + ":" + userId, android.os.SystemClock.elapsedRealtime() + 60000L);
    }

    public static void onChatLeft() {
        mutedUntil.clear();
    }

    static void dismissForReward() {
        if (toastView != null) {
            View old = toastView;
            toastView = null;
            displayed = null;
            ACTIVE.clear();
            AndroidUtilities.cancelRunOnUIThread(HIDE_RUN);
            AndroidUtilities.cancelRunOnUIThread(CYCLE_RUN);
            if (old.getParent() instanceof ViewGroup) ((ViewGroup) old.getParent()).removeView(old);
        }
    }

    private static final long ACTIVE_TTL_MS = 7000L;
    private static final long CYCLE_MS = 2200L;
    private static final long HIDE_MS = 4500L;

    private static class Typer {
        int account;
        long userId;
        TLRPC.User user;
        String name;
        String kind;
        long until;
    }

    private static final ArrayList<Typer> ACTIVE = new ArrayList<>();
    private static int cycleIdx = 0;
    private static View toastView;
    private static BackupImageView avatarView;
    private static TextView titleView;
    private static TextView subView;
    private static TextView countView;

    private static final Runnable HIDE_RUN = TelegyouTyping::hideToast;
    private static final Runnable CYCLE_RUN = new Runnable() {
        @Override
        public void run() {
            if (toastView != null && toastView.isPressed()) {
                AndroidUtilities.runOnUIThread(this, 250);
                return;
            }
            prune();
            if (ACTIVE.isEmpty()) {
                hideToast();
                return;
            }
            if (ACTIVE.size() > 1) {
                cycleIdx = (cycleIdx + 1) % ACTIVE.size();
                updateCardContent(true);
                AndroidUtilities.runOnUIThread(this, CYCLE_MS);
            }
        }
    };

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
        if (a instanceof TLRPC.TL_sendMessageTypingAction) {
            return "печатает тебе";
        }
        if (a instanceof TLRPC.TL_sendMessageRecordAudioAction) {
            return "записывает тебе голосовое";
        }
        if (a instanceof TLRPC.TL_sendMessageRecordRoundAction) {
            return "записывает тебе кружок";
        }
        return null;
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
                long now = System.currentTimeMillis();
                String name = UserObject.getUserName(user);
                String key = account + ":" + userId + ":" + kind;
                Long last = LAST.get(key);
                if (last == null || now - last >= 60000) {
                    LAST.put(key, now);
                    remember(account, userId, name, kind, now);
                }
                if (ApplicationLoader.mainInterfacePaused) {
                    return;
                }
                BaseFragment f = LaunchActivity.getSafeLastFragment();
                if (f == null || f.getParentActivity() == null) {
                    return;
                }
                if (f instanceof ChatActivity && ((ChatActivity) f).getDialogId() == userId) {
                    return;
                }
                if (muted(account, userId) || TelegyouQuestToast.isShowing()) return;
                upsertTyper(account, userId, user, name, kind, now);
                showOrUpdateToast();
            } catch (Throwable t) {
                FileLog.e(t);
            }
        });
    }

    private static void upsertTyper(int account, long userId, TLRPC.User user, String name, String kind, long now) {
        prune();
        for (int i = 0; i < ACTIVE.size(); i++) {
            Typer t = ACTIVE.get(i);
            if (t.account == account && t.userId == userId) {
                t.user = user;
                t.name = name;
                t.kind = kind;
                t.until = now + ACTIVE_TTL_MS;
                return;
            }
        }
        Typer t = new Typer();
        t.account = account;
        t.userId = userId;
        t.user = user;
        t.name = name;
        t.kind = kind;
        t.until = now + ACTIVE_TTL_MS;
        ACTIVE.add(t);
        if (ACTIVE.size() == 1) {
            cycleIdx = 0;
        }
    }

    private static void prune() {
        long now = System.currentTimeMillis();
        Iterator<Typer> it = ACTIVE.iterator();
        while (it.hasNext()) {
            if (it.next().until <= now) {
                it.remove();
            }
        }
        if (cycleIdx >= ACTIVE.size()) {
            cycleIdx = 0;
        }
    }

    private static Typer displayed;

    private static Typer currentTyper() {
        prune();
        if (ACTIVE.isEmpty()) {
            return null;
        }
        if (cycleIdx < 0 || cycleIdx >= ACTIVE.size()) {
            cycleIdx = 0;
        }
        return ACTIVE.get(cycleIdx);
    }

    private static void showOrUpdateToast() {
        Activity a = LaunchActivity.instance;
        if (a == null || a.isFinishing() || a.getWindow() == null) {
            return;
        }
        final ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        if (decor == null) {
            return;
        }
        AndroidUtilities.cancelRunOnUIThread(HIDE_RUN);
        AndroidUtilities.cancelRunOnUIThread(CYCLE_RUN);

        if (toastView != null && toastView.getParent() != null) {
            if (!toastView.isPressed()) updateCardContent(false);
            AndroidUtilities.runOnUIThread(HIDE_RUN, HIDE_MS);
            if (ACTIVE.size() > 1) {
                AndroidUtilities.runOnUIThread(CYCLE_RUN, CYCLE_MS);
            }
            return;
        }

        int[] cols = TelegyouQuestToast.cardColors();
        int surface = cols[0], onSurface = cols[1], onSurfaceVar = cols[2], tonal = cols[3];
        final boolean top = TelegyouQuestToast.isTop();

        LinearLayout card = TelegyouQuestToast.buildCard(a, surface);

        avatarView = new BackupImageView(a);
        avatarView.setRoundRadius(AndroidUtilities.dp(20));
        card.addView(avatarView, new LinearLayout.LayoutParams(AndroidUtilities.dp(40), AndroidUtilities.dp(40)));

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);

        subView = new TextView(a);
        subView.setTextSize(12.5f);
        subView.setTextColor(onSurfaceVar);
        subView.setSingleLine(true);
        subView.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(subView);

        titleView = new TextView(a);
        titleView.setTextSize(16f);
        titleView.setTextColor(onSurface);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(titleView);

        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cp.leftMargin = AndroidUtilities.dp(12);
        cp.rightMargin = AndroidUtilities.dp(8);
        card.addView(col, cp);

        countView = new TextView(a);
        countView.setTextSize(13f);
        countView.setTextColor(onSurface);
        countView.setTypeface(AndroidUtilities.bold());
        countView.setGravity(Gravity.CENTER);
        countView.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(5), AndroidUtilities.dp(10), AndroidUtilities.dp(5));
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(tonal);
        badgeBg.setCornerRadius(AndroidUtilities.dp(14));
        countView.setBackground(badgeBg);
        countView.setVisibility(View.GONE);
        card.addView(countView);

        toastView = card;
        updateCardContent(false);

        try {
            decor.addView(toastView, TelegyouQuestToast.cardLayoutParams(top));
        } catch (Throwable t) {
            toastView = null;
            return;
        }
        toastView.setAlpha(0f);
        toastView.setTranslationY(top ? -AndroidUtilities.dp(90) : AndroidUtilities.dp(8));
        toastView.setScaleX(0.92f);
        toastView.setScaleY(0.92f);
        toastView.animate().alpha(1f).translationY(0).scaleX(1f).scaleY(1f)
                .setDuration(420).setInterpolator(new OvershootInterpolator(1.4f)).start();
        try {
            toastView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
        } catch (Throwable ignored) {
        }

        TelegyouQuestToast.attachSwipeAndClick(toastView, top, () -> {
            AndroidUtilities.cancelRunOnUIThread(HIDE_RUN);
            AndroidUtilities.cancelRunOnUIThread(CYCLE_RUN);
            if (displayed != null) {
                mute(displayed.account, displayed.userId);
                ACTIVE.remove(displayed);
            }
            displayed = null;
            toastView = null;
            prune();
            if (!ACTIVE.isEmpty()) AndroidUtilities.runOnUIThread(() -> {
                prune();
                if (toastView == null && !ACTIVE.isEmpty() && !TelegyouQuestToast.isShowing()
                        && !ApplicationLoader.mainInterfacePaused) showOrUpdateToast();
            }, 180);
        }, () -> {
            Typer cur = displayed;
            hideToast();
            if (cur != null) {
                openChat(cur);
            }
        });

        AndroidUtilities.runOnUIThread(HIDE_RUN, HIDE_MS);
        if (ACTIVE.size() > 1) {
            AndroidUtilities.runOnUIThread(CYCLE_RUN, CYCLE_MS);
        }
    }

    private static void updateCardContent(boolean animateSwap) {
        Typer cur = currentTyper();
        if (cur == null || toastView == null) {
            return;
        }
        final View owner = toastView;
        Runnable apply = () -> {
            if (toastView != owner) return;
            if (owner.isPressed()) return;
            displayed = cur;
            if (titleView == null || subView == null || avatarView == null || countView == null) {
                return;
            }
            AvatarDrawable ad = new AvatarDrawable(cur.user);
            avatarView.setForUserOrChat(cur.user, ad);
            titleView.setText(cur.name);
            subView.setText(TelegyouLang.t(cur.kind));
            int n = ACTIVE.size();
            if (n > 1) {
                countView.setText(String.valueOf(n));
                countView.setVisibility(View.VISIBLE);
            } else {
                countView.setVisibility(View.GONE);
            }
        };
        if (animateSwap) {
            titleView.animate().alpha(0f).setDuration(140).withEndAction(() -> {
                apply.run();
                if (titleView != null) {
                    titleView.animate().alpha(1f).setDuration(160).start();
                }
                if (subView != null) {
                    subView.setAlpha(0f);
                    subView.animate().alpha(1f).setDuration(160).start();
                }
                if (avatarView != null) {
                    avatarView.setAlpha(0f);
                    avatarView.animate().alpha(1f).setDuration(160).start();
                }
            }).start();
            subView.animate().alpha(0f).setDuration(140).start();
            avatarView.animate().alpha(0f).setDuration(140).start();
        } else {
            apply.run();
        }
    }

    private static void hideToast() {
        if (toastView != null && toastView.isPressed()) {
            AndroidUtilities.runOnUIThread(HIDE_RUN, 250);
            return;
        }
        AndroidUtilities.cancelRunOnUIThread(HIDE_RUN);
        AndroidUtilities.cancelRunOnUIThread(CYCLE_RUN);
        final View view = toastView;
        toastView = null;
        displayed = null;
        ACTIVE.clear();
        if (view == null || view.getParent() == null) {
            return;
        }
        boolean top = TelegyouQuestToast.isTop();
        view.animate().alpha(0f).translationY(top ? -AndroidUtilities.dp(70) : AndroidUtilities.dp(8))
                .setDuration(240).setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        if (view.getParent() instanceof ViewGroup) {
                            ((ViewGroup) view.getParent()).removeView(view);
                        }
                    }
                }).start();
    }

    private static void openChat(Typer cur) {
        try {
            BaseFragment f = LaunchActivity.getSafeLastFragment();
            if (f == null || f.getParentActivity() == null) {
                return;
            }
            if (f instanceof ChatActivity && ((ChatActivity) f).getDialogId() == cur.userId) {
                return;
            }
            Bundle args = new Bundle();
            args.putLong("user_id", cur.userId);
            f.presentFragment(new ChatActivity(args));
        } catch (Throwable t) {
            FileLog.e(t);
        }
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
