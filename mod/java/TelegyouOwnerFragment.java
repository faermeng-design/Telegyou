package org.telegram.ui;

import android.content.Context;
import android.graphics.Color;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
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

/** Server-authorized owner tools. No owner Telegram ID is embedded in this client class. */
public final class TelegyouOwnerFragment extends BaseFragment {
    private LinearLayout content;
    private TextView status;
    private JSONArray users = new JSONArray();
    private JSONArray badges = new JSONArray();
    private int nextOffset = -1;
    private boolean destroyed;

    @Override
    public View createView(Context context) {
        actionBar.setTitle("Панель владельца");
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(28));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));

        TextView intro = text(context, "Список Supabase-профилей, выдача бейджей и безопасная привязка Telegram ID.", 14, Theme.key_windowBackgroundWhiteGrayText);
        content.addView(intro, lp(0));
        status = text(context, "Проверяю доступ владельца…", 14, Theme.key_windowBackgroundWhiteGrayText);
        content.addView(status, lp(10));
        fragmentView = scroll;
        TelegyouTestQuest.call("admin_users", (result, error) -> {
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
        b.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        b.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(18), Theme.getColor(Theme.key_featuredStickers_addButton)));
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private EditText input(Context c, String hint, int type) {
        EditText e = new EditText(c);
        e.setSingleLine(true);
        e.setHint(hint);
        e.setInputType(type);
        e.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        e.setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        return e;
    }

    private void render() {
        if (content == null || destroyed) return;
        if (content.getChildCount() > 2) content.removeViews(2, content.getChildCount() - 2);
        EditText telegramId = input(getParentActivity(), "Telegram ID", InputType.TYPE_CLASS_NUMBER);
        EditText code = input(getParentActivity(), "Одноразовый код из приложения", InputType.TYPE_CLASS_TEXT);
        content.addView(telegramId, lp(8));
        content.addView(code, lp(4));
        content.addView(button(getParentActivity(), "Связать Telegram и Supabase", () -> {
            JSONObject args = new JSONObject();
            try {
                args.put("telegram_user_id", Long.parseLong(telegramId.getText().toString().trim()));
                args.put("code", code.getText().toString().trim());
            } catch (Throwable e) {
                status.setText("Проверь Telegram ID и код.");
                return;
            }
            status.setText("Связываю аккаунт…");
            TelegyouTestQuest.call("admin_link_account", args, (result, error) -> {
                if (result == null) {
                    status.setText("Не удалось связать аккаунт. Код мог истечь или уже использоваться.");
                } else {
                    status.setText(result.optBoolean("test_account", false)
                            ? "Аккаунт связан и добавлен в тестовый квест."
                            : "Аккаунт связан.");
                    reload();
                }
            });
        }), lp(8));

        content.addView(button(getParentActivity(), "Перенести старые бейджи в инвентари", () -> {
            status.setText("Переношу старые выдачи…");
            TelegyouTestQuest.call("legacy_sync", (result, error) -> {
                status.setText(result == null ? "Не удалось перенести старые бейджи."
                        : "Сохранено старых выдач: " + result.optInt("migrated", 0));
                reload();
            });
        }), lp(8));

        content.addView(button(getParentActivity(), "Обновить список", this::reload), lp(8));
        for (int i = 0; i < users.length(); i++) {
            JSONObject user = users.optJSONObject(i);
            if (user == null) continue;
            String id = user.optString("id", "");
            String username = user.optString("username", "");
            long telegram = user.isNull("telegram_user_id") ? 0 : user.optLong("telegram_user_id", 0);
            String title = username.isEmpty() ? "Supabase-профиль" : username;
            String subtitle = "ID " + shortId(id) + (telegram > 0 ? " • Telegram " + telegram : " • Telegram не привязан");
            LinearLayout card = new LinearLayout(getParentActivity());
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
            card.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(16), Theme.getColor(Theme.key_windowBackgroundWhite)));
            card.addView(text(getParentActivity(), title, 15, Theme.key_windowBackgroundWhiteBlackText));
            card.addView(text(getParentActivity(), subtitle, 12, Theme.key_windowBackgroundWhiteGrayText));
            card.addView(button(getParentActivity(), "Выдать бейдж", () -> chooseBadge(id, title)), lp(8));
            content.addView(card, lp(8));
        }
        if (nextOffset >= 0) content.addView(button(getParentActivity(), "Загрузить ещё", this::loadMore), lp(10));
    }

    private void loadMore() {
        final int requestedOffset = nextOffset;
        if (requestedOffset < 0) return;
        status.setText("Загружаю следующие аккаунты…");
        try {
            TelegyouTestQuest.call("admin_users", new JSONObject().put("offset", requestedOffset), (result, error) -> {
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

    private String shortId(String id) {
        return id.length() > 12 ? id.substring(0, 8) + "…" + id.substring(id.length() - 4) : id;
    }

    private void chooseBadge(String userId, String userName) {
        if (badges.length() == 0) {
            status.setText("Каталог бейджей пуст.");
            return;
        }
        String[] labels = new String[badges.length()];
        for (int i = 0; i < badges.length(); i++) {
            JSONObject badge = badges.optJSONObject(i);
            labels[i] = badge == null ? "" : badge.optString("name", "Бейдж");
        }
        new AlertDialog.Builder(getParentActivity())
                .setTitle("Выдать бейдж: " + userName)
                .setItems(labels, (dialog, which) -> {
                    JSONObject badge = badges.optJSONObject(which);
                    if (badge == null) return;
                    try {
                        JSONObject args = new JSONObject().put("user_id", userId).put("badge_name", badge.optString("name"));
                        status.setText("Выдаю " + badge.optString("name") + "…");
                        TelegyouTestQuest.call("admin_grant", args, (result, error) -> {
                            status.setText(result == null ? "Сервер не выдал бейдж."
                                    : "Бейдж выдан и сохранён в инвентаре.");
                            reload();
                        });
                    } catch (Throwable e) {
                        FileLog.e(e);
                    }
                }).show();
    }

    private void reload() {
        TelegyouTestQuest.call("admin_users", (result, error) -> {
            if (destroyed || result == null) return;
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
