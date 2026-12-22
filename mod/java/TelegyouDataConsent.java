package org.telegram.ui;

import android.app.AlertDialog;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;

/** Explicit opt-in and Telegram-backed Supabase account pairing for quests and inventory. */
public final class TelegyouDataConsent {
    private static final String PREFS = "telegyou_data_consent";
    private TelegyouDataConsent() {}
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }
    public static boolean isPaired(Context c) { return prefs(c).getBoolean("paired", false); }

    public static void maybeShowFirstRun() {
        AndroidUtilities.runOnUIThread(() -> {
            Activity activity = LaunchActivity.instance;
            if (activity == null || isPaired(activity) || prefs(activity).getBoolean("prompt_seen", false)) return;
            try {
                if (org.telegram.messenger.UserConfig.getInstance(org.telegram.messenger.UserConfig.selectedAccount).getClientUserId() <= 0) return;
            } catch (Throwable ignored) { return; }
            prefs(activity).edit().putBoolean("prompt_seen", true).apply();
            showConsent(activity, () -> start(activity));
        });
    }

    public static void addGate(Context c, LinearLayout list, Runnable onPaired) {
        TextView info = new TextView(c);
        info.setText("Квесты и инвентарь доступны после подключения. Telegram ID будет передан Supabase для сохранения бейджей, прогресса квестов, уведомлений и наград. Подтверждение выполняется ботом Telegyou. При переустановке восстановление возможно после повторного входа в тот же Telegram аккаунт.");
        info.setTextSize(15);
        info.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(16));
        list.addView(info, TelegyouUi.matchWrap());
        TextView connect = button(c, "Подключить сохранение", () -> showConsent(c, () -> start(c)));
        list.addView(connect, TelegyouUi.matchWrap());
        TextView check = button(c, "Я подтвердил в Telegram — проверить", () ->
                TelegyouTestQuest.pairingStatus((result, error) -> {
                    if (error == null && result != null && result.optBoolean("linked", false)) {
                        prefs(c).edit().putBoolean("paired", true).apply();
                        if (onPaired != null) onPaired.run();
                    } else {
                        new AlertDialog.Builder(c).setMessage("Привязка ещё не подтверждена. Откройте бота по ссылке из Telegyou и нажмите Start.").setPositiveButton("Понятно", null).show();
                    }
                }));
        list.addView(check, TelegyouUi.matchWrap());
    }

    public static void addSettings(Context c, LinearLayout list) {
        TextView settings = button(c, "Сохранение и привязка Telegram", () ->
                showConsent(c, () -> start(c)));
        LinearLayout.LayoutParams p = TelegyouUi.matchWrap();
        p.topMargin = AndroidUtilities.dp(8);
        list.addView(settings, p);
    }

    private static TextView button(Context c, String label, Runnable action) {
        TextView v = new TextView(c);
        v.setText(label);
        v.setTextSize(15);
        v.setGravity(Gravity.CENTER);
        v.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(14));
        v.setOnClickListener(view -> action.run());
        return v;
    }

    private static void showConsent(Context c, Runnable accepted) {
        new AlertDialog.Builder(c)
                .setTitle("Сохранение прогресса Telegyou")
                .setMessage("С вашего согласия приложение передаст Telegram ID в Supabase и свяжет его с текущим профилем. Это нужно для сохранения бейджей, квестов, уведомлений и наград и для попытки восстановить их после переустановки. Подтвердить ID нужно в официальном боте Telegyou. Без согласия Квесты и Инвентарь останутся закрыты.")
                .setNegativeButton("Отказаться", null)
                .setPositiveButton("Согласен и продолжить", (dialog, which) -> {
                    prefs(c).edit().putBoolean("consent", true).apply();
                    accepted.run();
                }).show();
    }

    private static void start(Context c) {
        TelegyouTestQuest.startTelegramPairing((result, error) -> {
            if (error != null || result == null || result.optString("bot_url").isEmpty()) {
                new AlertDialog.Builder(c).setMessage("Не удалось открыть безопасное подключение. Проверьте соединение и повторите попытку.").setPositiveButton("Понятно", null).show();
                return;
            }
            try {
                c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(result.getString("bot_url"))));
            } catch (Throwable ignored) {}
        });
    }
}
