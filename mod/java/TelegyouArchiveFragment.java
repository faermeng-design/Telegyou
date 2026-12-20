package org.telegram.ui;

import android.content.Context;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.TelegyouDeletedArchive;
import org.telegram.messenger.TelegyouExpressive;
import org.telegram.messenger.TelegyouTheme;
import org.telegram.messenger.Utilities;

import java.util.ArrayList;

/** Telegyou: архив удалённых и изменённых сообщений. */
public class TelegyouArchiveFragment extends TelegyouPage {

    private ArrayList<JSONObject> items;
    private String filter = "all";
    private String query = "";
    private int visibleLimit = 50;
    private int seenArchVer;

    @Override
    protected String pageTitle() {
        return "Архив удалённых и изменений";
    }

    private void add(LinearLayout list, View v, int topDp) {
        TelegyouKit.add(list, v, topDp);
    }

    private static String mediaLabel(String kind) {
        switch (kind) {
            case "photo": return "Фото";
            case "round": return "Кружок";
            case "voice": return "Голосовое";
            case "sticker": return "Стикер";
            case "gif": return "GIF";
            case "video": return "Видео";
            case "music": return "Музыка";
            case "file": return "Файл";
            case "other": return "Вложение";
            default: return "";
        }
    }

    private boolean match(JSONObject o) {
        if ("all".equals(filter)) {
            return true;
        }
        if ("edited".equals(filter)) {
            return o.optInt("edited", 0) != 0;
        }
        if ("photo".equals(filter)) {
            return "photo".equals(o.optString("media"));
        }
        if ("text".equals(filter)) {
            String m = o.optString("media");
            return m.length() == 0;
        }
        return true;
    }

    private View chip(Context c, String id, String label, boolean on) {
        TextView t = on ? TelegyouUi.textRaw(c, label, 13.5f, TelegyouUi.onAccentColor(), true) : TelegyouUi.text(c, label, 13.5f, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setPadding(TelegyouUi.dp(14), TelegyouUi.dp(10), TelegyouUi.dp(14), TelegyouUi.dp(10));
        t.setSelected(on);
        t.setBackground(on ? TelegyouUi.accentGrad(18) : TelegyouUi.glass(18));
        final String fid = id;
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TelegyouUi.tick(v);
                filter = fid;
                visibleLimit = 50;
                rebuild();
            }
        });
        TelegyouUi.press(t);
        return t;
    }

    private View stat(Context c, int value, String label) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.addView(TelegyouUi.text(c, String.valueOf(value), 26, Color.WHITE, true), TelegyouKit.wrap());
        TextView l = TelegyouUi.text(c, label, 12.5f, 0x99FFFFFF, false);
        l.setPadding(0, TelegyouUi.dp(5), 0, 0);
        box.addView(l, TelegyouKit.wrap());
        return box;
    }

    private static int activeAccounts() {
        try {
            return org.telegram.messenger.UserConfig.getActivatedAccountsCount();
        } catch (Throwable t) {
            return 1;
        }
    }

    @Override
    public boolean onFragmentCreate() {
        Utilities.globalQueue.postRunnable(() -> {
            final ArrayList<JSONObject> r = TelegyouDeletedArchive.latest(300);
            org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
                items = r;
                rebuild();
            });
        });
        return super.onFragmentCreate();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (seenArchVer != TelegyouDeletedArchive.configVersion) {
            rebuild();
        }
    }

    @Override
    protected void build(final Context c, LinearLayout list) {
        seenArchVer = TelegyouDeletedArchive.configVersion;
        LinearLayout notifyCard = TelegyouUi.card(c);
        notifyCard.addView(new TelegyouUi.SwitchRow(c,
                org.telegram.messenger.TelegyouLang.t("Сообщения об удалённых и изменённых"),
                org.telegram.messenger.TelegyouLang.t("Уведомлять, когда собеседник удаляет или изменяет сообщение"),
                TelegyouDeletedArchive.notifyEnabled(), new TelegyouUi.OnBool() {
                    @Override
                    public void on(boolean v) {
                        TelegyouDeletedArchive.setNotifyEnabled(v);
                    }
                }));
        int forcedCount = TelegyouDeletedArchive.forcedChats().size();
        notifyCard.addView(TelegyouUi.divider(c));
        notifyCard.addView(TelegyouUi.arrowRow(c,
                org.telegram.messenger.TelegyouLang.t("Детальная настройка"),
                forcedCount > 0 ? String.valueOf(forcedCount) : "",
                new TelegyouUi.OnClick() {
                    @Override
                    public void run() {
                        presentFragment(new TelegyouArchiveSettingsFragment());
                    }
                }));
        add(list, notifyCard, 0);

        if (items == null) {
            add(list, TelegyouUi.note(c, "Загрузка..."), 8);
            return;
        }
        // сводка
        int edited = 0, media = 0;
        for (JSONObject o : items) {
            if (o.optInt("edited", 0) != 0) {
                edited++;
            }
            if (o.optString("media").length() > 0) {
                media++;
            }
        }
        LinearLayout stats = TelegyouUi.card(c);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        stats.setPadding(TelegyouUi.dp(8), TelegyouUi.dp(18), TelegyouUi.dp(8), TelegyouUi.dp(18));
        LinearLayout.LayoutParams third = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        stats.addView(stat(c, items.size() - edited, "Удалённые"), third);
        stats.addView(stat(c, edited, "Изменённые"), new LinearLayout.LayoutParams(third));
        stats.addView(stat(c, media, "С файлами"), new LinearLayout.LayoutParams(third));
        add(list, stats, 12);

        if (!items.isEmpty()) {
            add(list, deleteAllButton(c), 12);
        }

        // фильтры
        LinearLayout chips = TelegyouUi.card(c);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setPadding(TelegyouUi.dp(5), TelegyouUi.dp(5), TelegyouUi.dp(5), TelegyouUi.dp(5));
        for (String[] ch : new String[][]{{"all", "Все"}, {"photo", "Фото"}, {"text", "Текст"}, {"edited", "Изменённые"}}) {
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cp.setMargins(TelegyouUi.dp(3), 0, TelegyouUi.dp(3), 0);
            chips.addView(chip(c, ch[0], org.telegram.messenger.TelegyouLang.t(ch[1]), filter.equals(ch[0])), cp);
        }
        HorizontalScrollView chipScroll = new HorizontalScrollView(c);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipScroll.addView(chips, new HorizontalScrollView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams chipParams = TelegyouUi.matchWrap();
        chipParams.setMargins(TelegyouUi.dp(16), TelegyouUi.dp(12), TelegyouUi.dp(16), 0);
        list.addView(chipScroll, chipParams);

        EditText search = new EditText(c);
        search.setSingleLine(true);
        search.setTextSize(16);
        search.setTextColor(TelegyouUi.adaptColor(Color.WHITE));
        search.setHintTextColor(TelegyouUi.adaptColor(0x99FFFFFF));
        search.setHint(org.telegram.messenger.TelegyouLang.t("Поиск в архиве"));
        search.setBackground(TelegyouUi.inputBackground(20));
        search.setPadding(TelegyouUi.dp(16), 0, TelegyouUi.dp(16), 0);
        search.setText(query);
        search.setSelection(search.length());
        LinearLayout.LayoutParams searchParams = TelegyouUi.matchWrap();
        searchParams.setMargins(TelegyouUi.dp(16), TelegyouUi.dp(12), TelegyouUi.dp(16), 0);
        searchParams.height = TelegyouUi.dp(52);
        list.addView(search, searchParams);

        LinearLayout results = new LinearLayout(c);
        results.setOrientation(LinearLayout.VERTICAL);
        list.addView(results, TelegyouUi.matchWrap());
        renderItems(c, results);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            private final Runnable update = () -> {
                if (results.isAttachedToWindow()) renderItems(c, results);
            };
            @Override public void afterTextChanged(Editable value) {
                query = value.toString();
                visibleLimit = 50;
                search.removeCallbacks(update);
                search.postDelayed(update, 250);
            }
        });
    }

    private void renderItems(Context c, LinearLayout list) {
        list.removeAllViews();
        if (items == null) return;
        String needle = query.trim().toLowerCase(java.util.Locale.ROOT);
        ArrayList<JSONObject> shown = new ArrayList<>();
        for (JSONObject o : items) {
            String searchable = (o.optString("text") + " " + o.optString("from_name") + " "
                    + o.optString("chat_name") + " " + o.optString("acc_name")).toLowerCase(java.util.Locale.ROOT);
            if (match(o) && (needle.isEmpty() || searchable.contains(needle))) {
                shown.add(o);
            }
        }
        if (shown.isEmpty()) {
            add(list, TelegyouKit.empty(c, TelegyouUi.ARCHIVE, items.isEmpty() ? "Архив пуст" : "Здесь пусто",
                    items.isEmpty() ? "Сюда попадёт копия того, что удалят или изменят собеседники: текст и уже скачанные фото, видео и голосовые." : "По этому фильтру записей нет."), 16);
        } else {
            add(list, TelegyouUi.note(c, "Нажми на запись, чтобы открыть чат. Смахни влево, чтобы удалить."), 12);
        }
        for (int i = 0; i < Math.min(shown.size(), visibleLimit); i++) {
            final JSONObject o = shown.get(i);
            LinearLayout row = TelegyouUi.card(c);
            row.setPadding(TelegyouUi.dp(14), TelegyouUi.dp(14), TelegyouUi.dp(16), TelegyouUi.dp(14));
            String who = o.optString("from_name");
            String chat = o.optString("chat_name");
            String name = who.length() > 0 ? who : (chat.length() > 0 ? chat : "?");

            LinearLayout head = new LinearLayout(c);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.addView(TelegyouKit.letter(c, name, o.optLong("dialog")), new LinearLayout.LayoutParams(TelegyouUi.dp(40), TelegyouUi.dp(40)));
            LinearLayout col = new LinearLayout(c);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView n = TelegyouUi.text(c, name, 15.5f, Color.WHITE, true);
            n.setSingleLine(true);
            n.setEllipsize(android.text.TextUtils.TruncateAt.END);
            col.addView(n);
            String sub = "";
            try {
                sub = LocaleController.formatDateTime(o.optLong("date"), true);
            } catch (Throwable ignored) {
            }
            if (chat.length() > 0 && !chat.equals(name)) {
                sub = chat + "  ·  " + sub;
            }
            String accName = o.optString("acc_name");
            if (accName.length() > 0) {
                sub += "  ·  " + org.telegram.messenger.TelegyouLang.t("Аккаунт") + ": " + accName;
            }
            TextView d = TelegyouUi.text(c, sub, 12, 0x88FFFFFF, false);
            d.setSingleLine(true);
            d.setEllipsize(android.text.TextUtils.TruncateAt.END);
            d.setPadding(0, TelegyouUi.dp(5), 0, 0);
            col.addView(d);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            cp.leftMargin = TelegyouUi.dp(12);
            head.addView(col, cp);
            boolean isEdit = o.optInt("edited", 0) != 0;
            TextView tag = TelegyouUi.textRaw(c, isEdit ? "Изменено" : "Удалено", 11.5f, 0xFFFEFEFF, true);
            tag.setPadding(TelegyouUi.dp(11), TelegyouUi.dp(6), TelegyouUi.dp(11), TelegyouUi.dp(6));
            tag.setBackground(TelegyouUi.round(isEdit ? 0xFF1D4ED8 : 0xFFB91C1C, 999));
            LinearLayout.LayoutParams gp = TelegyouKit.wrap();
            gp.leftMargin = TelegyouUi.dp(8);
            head.addView(tag, gp);
            row.addView(head, TelegyouUi.matchWrap());

            String body = o.optString("text");
            String label = mediaLabel(o.optString("media"));
            if (label.length() > 0) {
                body = "[" + org.telegram.messenger.TelegyouLang.t(label) + "] " + body;
            }
            if (body.length() > 400) {
                body = body.substring(0, 400) + "...";
            }
            if (body.trim().length() > 0) {
                TextView t = TelegyouUi.text(c, "", 15, 0xEEFFFFFF, false);
                t.setText(body);
                t.setLineSpacing(0, 1.12f);
                t.setPadding(TelegyouUi.dp(2), TelegyouUi.dp(12), 0, 0);
                row.addView(t, TelegyouUi.matchWrap());
            }
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openChat(o);
                }
            });
            TelegyouKit.swipe(row, new Runnable() {
                @Override
                public void run() {
                    removeItem(o);
                }
            });
            add(list, row, 10);
        }
        if (shown.size() > visibleLimit) {
            add(list, TelegyouKit.button(c, org.telegram.messenger.TelegyouLang.t("Показать ещё"), false, () -> {
                visibleLimit += 50;
                renderItems(c, list);
            }), 12);
        }
    }

    private View deleteAllButton(Context c) {
        return TelegyouKit.button(c, org.telegram.messenger.TelegyouLang.t("Удалить всё") + " (" + items.size() + ")", true, new TelegyouUi.OnClick() {
            @Override
            public void run() {
                askClear();
            }
        });
    }

    private void removeItem(final JSONObject o) {
        if (items == null || !items.remove(o)) {
            return;
        }
        rebuild();
        Utilities.globalQueue.postRunnable(() -> TelegyouDeletedArchive.remove(TelegyouDeletedArchive.id(o)));
    }

    private void openChat(JSONObject o) {
        try {
            if (o.optInt("acc") != currentAccount) {
                return;
            }
            long dialog = o.optLong("dialog");
            Bundle args = new Bundle();
            if (dialog > 0) {
                args.putLong("user_id", dialog);
            } else {
                args.putLong("chat_id", -dialog);
            }
            args.putInt("message_id", o.optInt("mid"));
            presentFragment(new ChatActivity(args));
        } catch (Throwable ignored) {
        }
    }

    private void askClear() {
        try {
            org.telegram.ui.ActionBar.AlertDialog.Builder b = new org.telegram.ui.ActionBar.AlertDialog.Builder(getParentActivity());
            b.setTitle("Удалить всё из архива?");
            b.setMessage("Копии удалённых и изменённых сообщений и файлов будут стёрты. Пометки в чатах останутся.");
            b.setPositiveButton("Удалить всё", new org.telegram.ui.ActionBar.AlertDialog.OnButtonClickListener() {
                @Override
                public void onClick(org.telegram.ui.ActionBar.AlertDialog dialog, int which) {
                    TelegyouDeletedArchive.clear();
                    items = new ArrayList<>();
                    rebuild();
                }
            });
            b.setNegativeButton("Отмена", null);
            showDialog(b.create());
        } catch (Throwable ignored) {
        }
    }
}
