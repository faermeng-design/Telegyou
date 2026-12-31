package org.telegram.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

import java.net.HttpURLConnection;
import java.net.URL;

/** Server-authorized owner tools. Owner access is checked by the Edge Function. */
public final class TelegyouOwnerFragment extends BaseFragment {
    private LinearLayout content;
    private TextView status;
    private JSONArray users = new JSONArray();
    private JSONArray badges = new JSONArray();
    private int nextOffset = -1;
    private boolean destroyed;
    private boolean assetSyncAttempted;
    private String searchQuery = "";
    private String entityUsername = "";

    @Override
    public View createView(Context context) {
        actionBar.setTitle("Панель владельца");
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(28));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        content.addView(text(context, "Выдавайте бейджи профилям Telegyou. Каталог и выдачи хранятся в Supabase.", 14, Theme.key_windowBackgroundWhiteGrayText), lp(0));
        status = text(context, "Проверяю доступ владельца…", 14, Theme.key_windowBackgroundWhiteGrayText);
        content.addView(status, lp(10));
        fragmentView = scroll;
        reload();
        return scroll;
    }

    private LinearLayout.LayoutParams lp(int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = AndroidUtilities.dp(top);
        return p;
    }

    private TextView text(Context c, String value, int size, int colorKey) {
        TextView t = new TextView(c);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(Theme.getColor(colorKey));
        return t;
    }

    private TextView button(Context c, String label, Runnable action) {
        TextView b = text(c, label, 15, Theme.key_featuredStickers_buttonText);
        b.setGravity(Gravity.CENTER);
        b.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(11), AndroidUtilities.dp(14), AndroidUtilities.dp(11));
        b.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(18), Theme.getColor(Theme.key_featuredStickers_addButton)));
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private static final int EXPORT_D1 = 8041, EXPORT_SUPABASE = 8042, EXPORT_MIRROR = 8043;
    private String exportAccount;

    private String backupSource(int code) {
        return code == EXPORT_D1 ? "latest" : code == EXPORT_MIRROR ? "mirror" : "supabase";
    }

    private void exportBackup(int code) {
        exportAccount = TelegyouAccountSession.accountId(currentAccount);
        android.content.Intent picker = new android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("application/json")
                .putExtra(android.content.Intent.EXTRA_TITLE, "telegyou-" +
                        backupSource(code) + "-" + System.currentTimeMillis() + ".json");
        try { startActivityForResult(picker, code); }
        catch (android.content.ActivityNotFoundException e) { status.setText("Нет приложения для сохранения файла"); }
    }

    @Override public void onActivityResultFragment(int code, int result, android.content.Intent data) {
        super.onActivityResultFragment(code,result,data);
        if (code != EXPORT_D1 && code != EXPORT_SUPABASE && code != EXPORT_MIRROR) return;
        if (result != android.app.Activity.RESULT_OK || data == null || data.getData() == null) return;
        final String account = exportAccount;
        if (!TelegyouAccountSession.currentAccountId().equals(account)) return;
        final android.net.Uri uri = data.getData();
        if (!"content".equals(uri.getScheme())) return;
        status.setText("Скачиваю резервную копию…");
        TelegyouEdgeClient.downloadBackup(account,backupSource(code),uri,(answer,error) -> {
            if (!destroyed && account.equals(TelegyouAccountSession.currentAccountId()))
                status.setText(error == null ? "Копия сохранена" : "Ошибка загрузки. Удалите неполный файл и повторите.");
        });
    }

    private void render() {
        if (content == null || destroyed) return;
        if (content.getChildCount() > 2) content.removeViews(2, content.getChildCount() - 2);

        content.addView(text(getParentActivity(), "Копии содержат личные данные. Храните их в защищённом месте.", 13, Theme.key_windowBackgroundWhiteGrayText), lp(12));
        content.addView(button(getParentActivity(),"Скачать свежие данные Supabase",() -> exportBackup(EXPORT_SUPABASE)),lp(8));
        content.addView(button(getParentActivity(),"Скачать последний снимок Cloudflare D1",() -> exportBackup(EXPORT_D1)),lp(8));
        content.addView(button(getParentActivity(),"Скачать таблицы и индекс копий D1",() -> exportBackup(EXPORT_MIRROR)),lp(8));
        EditText filter = new EditText(getParentActivity());
        filter.setSingleLine(true);
        filter.setHint("Поиск по Telegram ID пользователя");
        filter.setText(searchQuery);
        filter.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        filter.setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        content.addView(filter, lp(10));
        content.addView(button(getParentActivity(), "Найти пользователя", () -> {
            searchQuery = filter.getText().toString().trim();
            searchUsers();
        }), lp(6));

        content.addView(button(getParentActivity(), "Перенести иконки бейджей в Supabase", () -> {
            status.setText("Копирую изображения в серверное хранилище…");
            TelegyouTestQuest.call("admin_sync_badge_assets", (result, error) -> {
                if (result == null) {
                    status.setText("Не удалось перенести изображения. Проверьте соединение и Supabase.");
                } else {
                    status.setText("В Supabase скопировано изображений: " + result.optInt("uploaded", 0)
                            + ". Копии на GitHub оставлены.");
                    reload();
                }
            });
        }), lp(8));
        content.addView(button(getParentActivity(), "Обновить список", this::reload), lp(8));
        EditText entityInput = new EditText(getParentActivity());
        entityInput.setSingleLine(true);
        entityInput.setHint("@username или ID чата");
        entityInput.setText(entityUsername);
        entityInput.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        entityInput.setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        content.addView(entityInput, lp(16));
        content.addView(button(getParentActivity(), "Выдать бейдж боту, каналу или чату", () -> {
            entityUsername = entityInput.getText().toString().trim();
            chooseEntityBadge(entityUsername);
        }), lp(6));

        int shown = 0;
        String needle = searchQuery.toLowerCase(java.util.Locale.ROOT);
        for (int i = 0; i < users.length(); i++) {
            JSONObject user = users.optJSONObject(i);
            if (user == null) continue;
            String id = user.optString("id", "");
            String username = user.optString("username", "");
            long telegram = user.isNull("telegram_user_id") ? 0 : user.optLong("telegram_user_id", 0);
            String identity = (username + " " + telegram + " " + id).toLowerCase(java.util.Locale.ROOT);
            if (!needle.isEmpty() && !identity.contains(needle)) continue;
            shown++;
            String title = username.isEmpty() ? "Профиль " + shortId(id) : "@" + username;
            String telegramText = telegram > 0 ? "Telegram: " + telegram : "Telegram не привязан";
            String subtitle = telegramText + " • бейджей в инвентаре: " + user.optInt("inventory_count", 0);
            LinearLayout card = new LinearLayout(getParentActivity());
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
            card.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(16), Theme.getColor(Theme.key_windowBackgroundWhite)));
            card.addView(text(getParentActivity(), title, 16, Theme.key_windowBackgroundWhiteBlackText));
            card.addView(text(getParentActivity(), subtitle, 12, Theme.key_windowBackgroundWhiteGrayText), lp(3));
            card.addView(button(getParentActivity(), "Выдать бейдж", () -> chooseBadge(id, title)), lp(8));
            content.addView(card, lp(8));
        }
        if (shown == 0) content.addView(text(getParentActivity(), "Пользователи не найдены.", 14, Theme.key_windowBackgroundWhiteGrayText), lp(12));
        if (nextOffset >= 0) content.addView(button(getParentActivity(), "Загрузить ещё", this::loadMore), lp(10));
    }

    private String shortId(String id) {
        return id.length() > 12 ? id.substring(0, 8) + "…" + id.substring(id.length() - 4) : id;
    }

    static String entityKey(String raw) {
        String key = raw == null ? "" : raw.trim().toLowerCase(java.util.Locale.ROOT);
        // Bot API encodes a channel or supergroup as -(10^12 + Telegram chat ID).
        if (key.matches("-[1-9][0-9]{12,15}")) {
            long id = -Long.parseLong(key) - 1000000000000L;
            if (id <= 0) return "";
            key = Long.toString(id);
        }
        if (key.matches("-?[1-9][0-9]{0,15}")) return "chat:" + key.replaceFirst("^-", "");
        key = key.replaceFirst("^@", "");
        return key.matches("[a-z][a-z0-9_]{3,31}") ? key : "";
    }

    private static String entityLabel(String key) {
        return key.startsWith("chat:") ? key.substring(5) : "@" + key;
    }

    private void chooseEntityBadge(String rawUsername) {
        String username = entityKey(rawUsername);
        if (username.isEmpty()) {
            status.setText("Введите @username или числовой ID чата.");
            return;
        }
        CharSequence[] options = new CharSequence[badges.length()];
        for (int i = 0; i < badges.length(); i++) {
            JSONObject badge = badges.optJSONObject(i);
            options[i] = badge == null ? "Бейдж" : badge.optString("display_name", badge.optString("name", "Бейдж"));
        }
        new AlertDialog.Builder(getParentActivity())
                .setTitle("Бейдж для " + entityLabel(username))
                .setItems(options, (dialog, which) -> {
                    JSONObject selected = badges.optJSONObject(which);
                    if (selected == null) return;
                    String badgeName = selected.optString("name", "");
                    try {
                        status.setText("Сохраняю бейдж…");
                        TelegyouTestQuest.call("admin_entity_grant",
                                new JSONObject().put("username", username).put("badge_name", badgeName),
                                (result, error) -> {
                                    if (error != null || result == null || !result.optBoolean("granted", false)) {
                                        status.setText("Не удалось изменить бейдж аккаунта.");
                                        return;
                                    }
                                    org.telegram.messenger.BadgeManager.refreshEntityBadge(username);
                                    status.setText("Бейдж выдан " + entityLabel(username) + ": " + badgeName);
                                });
                    } catch (Throwable error) {
                        status.setText("Не удалось подготовить выдачу бейджа.");
                    }
                }).show();
    }

    private void chooseBadge(String userId, String userName) {
        if (badges.length() == 0) {
            status.setText("Каталог бейджей пуст.");
            return;
        }
        LinearLayout list = new LinearLayout(getParentActivity());
        list.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(getParentActivity());
        scroll.addView(list, new ScrollView.LayoutParams(-1, -2));
        AlertDialog dialog = new AlertDialog.Builder(getParentActivity())
                .setTitle("Выдать бейдж: " + userName)
                .setView(scroll)
                .setNegativeButton("Закрыть", null)
                .create();
        for (int i = 0; i < badges.length(); i++) {
            JSONObject badge = badges.optJSONObject(i);
            if (badge == null) continue;
            final String badgeName = badge.optString("name", "");
            String fullName = badge.optString("display_name", badgeName);
            String emoji = badge.optString("icon_emoji", "🏅");
            String iconUrl = badge.optString("icon_url", "");
            LinearLayout row = new LinearLayout(getParentActivity());
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
            TextView symbol = text(getParentActivity(), emoji, 24, Theme.key_windowBackgroundWhiteBlackText);
            row.addView(symbol, new LinearLayout.LayoutParams(AndroidUtilities.dp(46), AndroidUtilities.dp(46)));
            ImageView image = new ImageView(getParentActivity());
            image.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            LinearLayout.LayoutParams imageParams = new LinearLayout.LayoutParams(AndroidUtilities.dp(46), AndroidUtilities.dp(46));
            imageParams.rightMargin = AndroidUtilities.dp(10);
            if (iconUrl.startsWith("https://")) {
                row.removeView(symbol);
                row.addView(image, imageParams);
                if (TelegyouBadgeImage.preferBundled(badgeName)) {
                    image.setImageResource(TelegyouBadgeImage.bundled(badgeName));
                } else {
                    loadIcon(iconUrl, image);
                }
            }
            TextView label = text(getParentActivity(), fullName + "\n" + badgeName, 15, Theme.key_windowBackgroundWhiteBlackText);
            row.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
            row.setOnClickListener(v -> {
                dialog.dismiss();
                grant(userId, userName, badgeName, fullName);
            });
            list.addView(row);
            if (i + 1 < badges.length()) {
                View divider = new View(getParentActivity());
                divider.setBackgroundColor(Theme.getColor(Theme.key_divider));
                list.addView(divider, new LinearLayout.LayoutParams(-1, AndroidUtilities.dp(1)));
            }
        }
        dialog.show();
    }

    private void loadIcon(String iconUrl, ImageView image) {
        new Thread(() -> {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(iconUrl).openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(10000);
                Bitmap bitmap = BitmapFactory.decodeStream(c.getInputStream());
                if (bitmap != null) AndroidUtilities.runOnUIThread(() -> { if (!destroyed) image.setImageBitmap(bitmap); });
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                if (c != null) c.disconnect();
            }
        }, "telegyou-owner-badge-icon").start();
    }

    private void grant(String userId, String userName, String badgeName, String fullName) {
        try {
            JSONObject args = new JSONObject().put("user_id", userId).put("badge_name", badgeName);
            status.setText("Выдаю «" + fullName + "» пользователю " + userName + "…");
            TelegyouTestQuest.call("admin_grant", args, (result, error) -> {
                status.setText(result == null ? "Сервер не выдал бейдж."
                        : "Бейдж «" + fullName + "» выдан пользователю " + userName + ".");
                if (result != null) reload();
            });
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private void searchUsers() {
        if (status != null) status.setText(searchQuery.isEmpty() ? "Загружаю пользователей…" : "Ищу пользователя на сервере…");
        try {
            TelegyouTestQuest.call("admin_users", new JSONObject().put("search", searchQuery), (result, error) -> {
                if (destroyed || status == null) return;
                if (result == null) {
                    status.setText("Сервер не нашёл список пользователей.");
                    return;
                }
                users = result.optJSONArray("users");
                badges = result.optJSONArray("badges");
                if (users == null) users = new JSONArray();
                if (badges == null) badges = new JSONArray();
                nextOffset = result.isNull("next_offset") ? -1 : result.optInt("next_offset", -1);
                status.setText("Найдено профилей: " + users.length());
                render();
            });
        } catch (Throwable e) {
            status.setText("Не удалось выполнить поиск.");
        }
    }

    private void loadMore() {
        final int requestedOffset = nextOffset;
        if (requestedOffset < 0) return;
        status.setText("Загружаю следующие аккаунты…");
        try {
            TelegyouTestQuest.call("admin_users", new JSONObject().put("offset", requestedOffset).put("search", searchQuery), (result, error) -> {
                if (destroyed || result == null) {
                    if (status != null) status.setText("Не удалось загрузить список.");
                    return;
                }
                JSONArray page = result.optJSONArray("users");
                if (page != null) for (int i = 0; i < page.length(); i++) users.put(page.optJSONObject(i));
                nextOffset = result.isNull("next_offset") ? -1 : result.optInt("next_offset", -1);
                status.setText("Аккаунтов загружено: " + users.length() + " • бейджей: " + badges.length());
                render();
            });
        } catch (Throwable e) {
            status.setText("Не удалось загрузить список.");
        }
    }

    private void reload() {
        if (!assetSyncAttempted) {
            assetSyncAttempted = true;
            if (status != null) status.setText("Копирую иконки бейджей в серверное хранилище…");
            TelegyouTestQuest.call("admin_sync_badge_assets", (result, error) -> {
                if (destroyed || status == null) return;
                if (result == null) status.setText("Синхронизация иконок не удалась; загружаю пользователей…");
                else status.setText("Иконки синхронизированы на сервере: " + result.optInt("uploaded", 0));
                loadUsersFromServer();
            });
            return;
        }
        loadUsersFromServer();
    }

    private void loadUsersFromServer() {
        if (status != null) status.setText("Загружаю пользователей и каталог бейджей…");
        JSONObject params = new JSONObject();
        try { params.put("search", searchQuery); } catch (Throwable ignored) {}
        TelegyouTestQuest.call("admin_users", params, (result, error) -> {
            if (destroyed || status == null) return;
            if (result == null) {
                status.setText("Доступ не подтверждён сервером.");
                return;
            }
            users = result.optJSONArray("users");
            badges = result.optJSONArray("badges");
            if (users == null) users = new JSONArray();
            if (badges == null) badges = new JSONArray();
            nextOffset = result.isNull("next_offset") ? -1 : result.optInt("next_offset", -1);
            status.setText("Аккаунтов загружено: " + users.length() + " • бейджей: " + badges.length());
            render();
        });
    }

    @Override
    public void onFragmentDestroy() {
        destroyed = true;
        super.onFragmentDestroy();
    }
}
