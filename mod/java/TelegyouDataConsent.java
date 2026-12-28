package org.telegram.ui;

import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.messenger.TelegyouExpressive;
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

/** Explicit opt-in and Telegram-backed Neon account pairing for quests and inventory. */
public final class TelegyouDataConsent {
    private static final String PREFS = "telegyou_neon_consent";
    // Show at most one automatic recovery prompt per process.
    private static boolean recoveryPromptShown;
    private TelegyouDataConsent() {}
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }
    public static boolean isPaired(Context c) { return prefs(c).getBoolean("paired", false) && !TelegyouBannerFragment.requiresPairing(c); }

    public static void maybeShowFirstRun() {
        AndroidUtilities.runOnUIThread(() -> {
            Activity activity = LaunchActivity.instance;
            if (activity == null || activity.isFinishing() || activity.isDestroyed()
                    || activity.getWindow() == null || !activity.getWindow().getDecorView().isAttachedToWindow()
                    || isPaired(activity) || (prefs(activity).getBoolean("prompt_seen", false) && !TelegyouBannerFragment.requiresPairing(activity))) return;
            try {
                if (org.telegram.messenger.UserConfig.getInstance(org.telegram.messenger.UserConfig.selectedAccount).getClientUserId() <= 0) return;
            } catch (Throwable ignored) { return; }
            boolean recovery = TelegyouBannerFragment.requiresPairing(activity);
            if (recovery && recoveryPromptShown) return;
            try {
                showConsent(activity, () -> start(activity));
            } catch (android.view.WindowManager.BadTokenException ignored) {
                return;
            }
            if (recovery) recoveryPromptShown = true;
            prefs(activity).edit().putBoolean("prompt_seen", true).apply();
        });
    }

    public static void addGate(Context c, LinearLayout list, Runnable onPaired) {
        final String account = TelegyouAccountSession.currentAccountId();
        TextView info = new TextView(c);
        Runnable finishGate = () -> {
            if (!info.isAttachedToWindow() || !account.equals(TelegyouAccountSession.currentAccountId())
                    || !isPaired(c)) return;
            if (onPaired != null) onPaired.run();
        };
        info.addOnAttachStateChangeListener(new android.view.View.OnAttachStateChangeListener() {
            final SharedPreferences state = prefsForAccount(c, account);
            final SharedPreferences session = TelegyouAccountSession.sessionPrefs(c, account);
            final SharedPreferences.OnSharedPreferenceChangeListener changed = (prefs, key) -> {
                if ("paired".equals(key) || "requires_pairing".equals(key)) info.post(finishGate);
            };
            final android.view.ViewTreeObserver.OnWindowFocusChangeListener focus = focused -> {
                if (!focused || !account.equals(TelegyouAccountSession.currentAccountId())) return;
                if (isPaired(c)) info.post(finishGate);
                else maybeConfirmPendingPairing(c, finishGate);
            };
            public void onViewAttachedToWindow(android.view.View v) {
                state.registerOnSharedPreferenceChangeListener(changed);
                session.registerOnSharedPreferenceChangeListener(changed);
                v.getViewTreeObserver().addOnWindowFocusChangeListener(focus);
                if (v.hasWindowFocus()) focus.onWindowFocusChanged(true);
            }
            public void onViewDetachedFromWindow(android.view.View v) {
                state.unregisterOnSharedPreferenceChangeListener(changed);
                session.unregisterOnSharedPreferenceChangeListener(changed);
                if (v.getViewTreeObserver().isAlive()) v.getViewTreeObserver().removeOnWindowFocusChangeListener(focus);
            }
        });
        info.setText("Квесты и инвентарь доступны после подключения. Telegram ID будет передан Neon для сохранения бейджей, прогресса квестов, уведомлений и наград. Подтверждение выполняется ботом Telegyou. При переустановке восстановление возможно после повторного входа в тот же Telegram аккаунт.");
        info.setTextSize(15);
        info.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(16));
        if (TelegyouExpressive.design()) {
            info.setTextColor(TelegyouPalette.ink());
            info.setLineSpacing(AndroidUtilities.dp(3), 1f);
            info.setBackground(TelegyouPalette.card(true, false, false));
        }
        list.addView(info, TelegyouUi.matchWrap());
        TextView connect = button(c, "Подключить сохранение", () -> showConsent(c, () -> start(c)));
        list.addView(connect, TelegyouUi.matchWrap());
        TextView check = button(c, "Ввести код от бота", () -> enterCode(c));
        if (TelegyouExpressive.design()) {
            connect.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(10), TelegyouPalette.primary()));
            connect.setTextColor(TelegyouPalette.onPrimary());
            LinearLayout.LayoutParams spacing = (LinearLayout.LayoutParams) connect.getLayoutParams();
            spacing.topMargin = spacing.bottomMargin = AndroidUtilities.dp(3);
            check.setBackground(TelegyouPalette.card(false, true, false));
            check.setTextColor(TelegyouPalette.ink());
        }
        list.addView(check, TelegyouUi.matchWrap());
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

    static boolean pairedForGoal(Context c, String id) {
        return TelegyouTestQuest.linked(c,id) && prefsForAccount(c, id).getBoolean("paired", false)
                && !TelegyouAccountSession.sessionPrefs(c, id).getBoolean("requires_pairing", false);
    }

    public static void openFromSettings(Context c) { showConsent(c, () -> start(c)); }

    // Called on the upload worker. Never use the currently selected slot for a pending upload.
    public static String verifiedBannerToken(Context c, String accountId) throws Exception {
        String linkRequired = "Для публикации баннера привяжи аккаунт к серверу Telegyou.";
        if (!prefsForAccount(c, accountId).getBoolean("paired", false)
                || TelegyouAccountSession.sessionPrefs(c, accountId).getBoolean("requires_pairing", false)) {
            throw new java.io.IOException(linkRequired);
        }
        String token = TelegyouTestQuest.accessToken(c, accountId);
        byte[] body = new JSONObject().put("action", "account_identity").toString().getBytes("UTF-8");
        JSONObject identity = new JSONObject(TelegyouBannerFragment.read(TelegyouBannerFragment.request(
                "/functions/v1/test-quest", "POST", token, "application/json", body)));
        if (!identity.optBoolean("linked", false)
                || !accountId.equals(identity.optString("telegram_user_id", ""))) {
            throw new java.io.IOException(linkRequired);
        }
        return token;
    }

    private static final String PRIVACY_TITLE = "Политика конфиденциальности";

    private static void section(android.text.SpannableStringBuilder text, String title, String body) {
        if (text.length() > 0) text.append("\n\n");
        int start = text.length();
        text.append(title);
        text.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
                start, text.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.append("\n").append(body);
    }

    public static void showPrivacy(Context c) {
        android.text.SpannableStringBuilder text = new android.text.SpannableStringBuilder();
        section(text, "Подключение по желанию",
                "Когда ты подтверждаешь привязку в боте Telegyou, сервер связывает твой Telegram ID с профилем в Neon. Это позволяет сохранять и восстанавливать прогресс квестов, бейджи и награды. Можно выбрать «Пока нет» и подключиться позже. Без привязки квесты и инвентарь недоступны.");
        section(text, "Что видят администраторы",
                "В панели Telegyou доступны ID профиля, привязанный Telegram ID, имя пользователя, если оно указано, дата создания профиля, активный бейдж и количество бейджей в инвентаре. Администраторы могут искать профили, выдавать и отзывать бейджи, управлять квестами.");
        section(text, "Какие данные получают квесты",
                "Для активных квестов приложение может передавать тип и число действий, например открытий приложения, отправленных и полученных сообщений. Прогресс связан с твоим профилем. В этой версии события квестов не содержат ID собеседника, диалога или сообщения.");
        section(text, "К чему есть доступ у владельцев",
                "Владельцы с доступом к базе или резервным копиям могут видеть привязки аккаунтов, инвентарь, награды и прогресс квестов. В базе также могут храниться сведения о событиях квестов. Привязка сама по себе не даёт владельцам доступа к твоему аккаунту Telegram, чатам, контактам или файлам на устройстве. Квесты не передают текст сообщений и вложения.");
        section(text, "Кто видит твои баннеры",
                "Без привязки аккаунта к серверу Telegyou новый баннер виден только тебе на этом устройстве. Сама привязка не публикует баннер. Чтобы его увидели другие, нужно отдельно опубликовать его в профиле или в галерее сообщества. Ранее опубликованные баннеры могут оставаться видимыми.");
        section(text, "Что доступно другим",
                "Выбранный бейдж может быть виден вместе с твоим Telegram ID. Закреплённые бейджи доступны всем по твоему Telegram ID. Если скрыть панель, сервер сохранит выбор. Бейдж рядом с именем останется видимым. Бот Telegyou получает сообщения, которые ты отправляешь ему напрямую.");
        section(text, "Хранение и сетевые запросы",
                "Telegyou использует Neon для хранения данных, Supabase для проверки кода бота и Cloudflare для кеширования и резервных копий. Даже без привязки приложение может загружать публичные бейджи, баннеры и статистику. При запросах сервисы получают IP-адрес. Удаление приложения не удаляет данные на сервере и в резервных копиях.");
        new AlertDialog.Builder(c).setTitle(PRIVACY_TITLE).setMessage(text)
                .setPositiveButton("Закрыть", null).show();
    }

    private static void showConsent(Context c, Runnable accepted) {
        LinearLayout panel = new LinearLayout(c);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(8), AndroidUtilities.dp(20), AndroidUtilities.dp(4));

        TextView symbol = new TextView(c);
        symbol.setText("✦");
        symbol.setTextSize(30);
        symbol.setGravity(Gravity.CENTER);
        symbol.setTextColor(TelegyouExpressive.primaryContainer());
        symbol.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(28), TelegyouExpressive.primaryContainer()));
        LinearLayout.LayoutParams symbolParams = new LinearLayout.LayoutParams(AndroidUtilities.dp(64), AndroidUtilities.dp(64));
        symbolParams.gravity = Gravity.CENTER_HORIZONTAL;
        symbolParams.bottomMargin = AndroidUtilities.dp(16);
        panel.addView(symbol, symbolParams);

        TextView heading = new TextView(c);
        heading.setText("Сохраняй прогресс и награды");
        heading.setTextSize(20);
        heading.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        heading.setGravity(Gravity.CENTER);
        heading.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        panel.addView(heading, new LinearLayout.LayoutParams(-1, -2));

        TextView message = new TextView(c);
        message.setText("С согласия Telegram ID будет передан Neon и привязан к профилю. Так сохраняются бейджи, квесты, уведомления и награды; после переустановки сервер сможет найти прежние данные, когда ты снова подтвердишь Telegram.");
        message.setTextSize(14);
        message.setLineSpacing(AndroidUtilities.dp(3), 1f);
        message.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        LinearLayout.LayoutParams messageParams = new LinearLayout.LayoutParams(-1, -2);
        messageParams.topMargin = AndroidUtilities.dp(12);
        panel.addView(message, messageParams);

        LinearLayout detail = new LinearLayout(c);
        detail.setOrientation(LinearLayout.VERTICAL);
        detail.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        detail.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(22), TelegyouExpressive.surfaceContainerHigh()));
        LinearLayout.LayoutParams detailParams = new LinearLayout.LayoutParams(-1, -2);
        detailParams.topMargin = AndroidUtilities.dp(16);
        panel.addView(detail, detailParams);
        addConsentPoint(c, detail, "✓", "Подключение только после твоего согласия");
        addConsentPoint(c, detail, "↻", "Подтверждение в официальном боте Telegyou");
        addConsentPoint(c, detail, "◇", "Квесты и инвентарь откроются после привязки");

        TextView footer = new TextView(c);
        footer.setText("Без привязки новый баннер виден только тебе. Подключиться можно позже из квестов или инвентаря.");
        footer.setTextSize(12);
        footer.setTextColor(Theme.getColor(Theme.key_dialogTextGray));
        LinearLayout.LayoutParams footerParams = new LinearLayout.LayoutParams(-1, -2);
        footerParams.topMargin = AndroidUtilities.dp(12);
        panel.addView(footer, footerParams);

        TextView privacy = button(c, PRIVACY_TITLE, () -> showPrivacy(c));
        privacy.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        privacy.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(24),
                TelegyouExpressive.surfaceContainerHigh()));
        privacy.setMinHeight(AndroidUtilities.dp(48));
        LinearLayout.LayoutParams privacyParams = new LinearLayout.LayoutParams(-1, -2);
        privacyParams.topMargin = AndroidUtilities.dp(12);
        panel.addView(privacy, privacyParams);

        new AlertDialog.Builder(c)
                .setTitle("Подключение к Telegyou")
                .setView(panel)
                .setNegativeButton("Пока нет", null)
                .setPositiveButton("Подключить", (dialog, which) -> {
                    prefs(c).edit().putBoolean("consent", true).apply();
                    accepted.run();
                }).show();
    }

    private static void addConsentPoint(Context c, LinearLayout list, String icon, String label) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView mark = new TextView(c);
        mark.setText(icon);
        mark.setTextSize(17);
        mark.setGravity(Gravity.CENTER);
        mark.setTextColor(TelegyouExpressive.primaryContainer());
        row.addView(mark, new LinearLayout.LayoutParams(AndroidUtilities.dp(30), AndroidUtilities.dp(30)));
        TextView text = new TextView(c);
        text.setText(label);
        text.setTextSize(13);
        text.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(0, -2, 1f);
        textParams.leftMargin = AndroidUtilities.dp(8);
        row.addView(text, textParams);
        list.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private static void start(Context c) {
        String account=TelegyouAccountSession.currentAccountId();
        try {
            String url=TelegyouTestQuest.beginLogin(c,account);
            enterCode(c);
            c.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));
        } catch (Exception error) {
            android.widget.Toast.makeText(c,"Не удалось открыть бота",android.widget.Toast.LENGTH_LONG).show();
        }
    }

    private static void enterCode(Context c) {
        String account=TelegyouAccountSession.currentAccountId();
        if (!TelegyouAccountSession.sessionPrefs(c,account).contains("challenge")) {
            android.widget.Toast.makeText(c,"Сначала нажмите «Подключить сохранение»",android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        android.widget.EditText code=new android.widget.EditText(c);
        code.setSingleLine(true);
        code.setHint("Код от бота");
        code.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        code.setHintTextColor(TelegyouPalette.muted());
        code.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        new AlertDialog.Builder(c).setTitle("Подключение Telegyou")
            .setMessage("Нажмите Start в боте, скопируйте код и вставьте его сюда. Код действует 10 минут.")
            .setView(code).setNegativeButton("Отмена",null)
            .setPositiveButton("Подключить",(dialog,which)->{
                if (!account.equals(TelegyouAccountSession.currentAccountId())) return;
                TelegyouTestQuest.redeem(account,code.getText().toString(),(result,error)->{
                    android.widget.Toast.makeText(c,error==null ? "Аккаунт привязан" :
                        "Код не принят. Проверьте аккаунт, код и соединение.",android.widget.Toast.LENGTH_LONG).show();
                });
            }).show();
    }
}
