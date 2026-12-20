package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.text.InputType;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BadgeManager;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.TelegyouLang;
import org.telegram.messenger.TelegyouExpressive;
import org.telegram.messenger.TelegyouTheme;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Iterator;

/**
 * Telegyou: панель владельца — выдача бейджей и проверка стриков.
 * Защита: страница открывается только владельцу (ID), а все действия требуют токен GitHub,
 * у которого есть право ЗАПИСИ в оригинальный репозиторий. Это проверяет сервер GitHub,
 * поэтому форк с переписанным кодом не сможет менять общие данные (бейджи и т. п.).
 *
 * Telegyou: выдача бейджей владельцем прямо из приложения.
 * Бейджи хранятся в badges.json в ветке «badges» репозитория; приложение меняет файл через GitHub API
 * токеном владельца (он хранится только на этом телефоне). Все пользователи мода видят бейджи
 * после обновления списка (до 30 минут или после перезапуска).
 */
public class TelegyouBadgeAdmin extends TelegyouPage {

    public static final long OWNER_ID = 8512557198L;
    private static final String REPO = "faermeng-design/Telegyou";
    private static final String BRANCH = "badges";
    public static final String RAW_URL = "https://raw.githubusercontent.com/" + REPO + "/" + BRANCH + "/badges.json";

    private JSONObject data;
    private String sha;
    private String status = "";
    private long targetId;
    private String targetName = "";
    private String targetChannel;
    private EditText who;
    /** Сервер GitHub подтвердил: у токена есть право записи в оригинальный репозиторий. */
    private static volatile String verifiedToken;
    private EditText streakWho;
    private EditText streakDays;
    private String streakStatus = "";

    public static boolean isOwner(int account) {
        try {
            return UserConfig.getInstance(account).getClientUserId() == OWNER_ID;
        } catch (Throwable t) {
            return false;
        }
    }

    /** BadgeManager: сначала ветка badges, если её нет — старый адрес. */
    public static HttpURLConnection open(String fallback) throws Exception {
        String t = "?t=" + System.currentTimeMillis();
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(RAW_URL + t).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            if (c.getResponseCode() == 200) {
                return c;
            }
            c.disconnect();
        } catch (Throwable ignored) {
        }
        return (HttpURLConnection) new URL(fallback + t).openConnection();
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("telegyou_admin", Context.MODE_PRIVATE);
    }

    private static String token() {
        return prefs().getString("gh_token", "");
    }

    @Override
    protected String pageTitle() {
        return TelegyouLang.t("Панель владельца");
    }

    @Override
    public boolean onFragmentCreate() {
        load();
        return super.onFragmentCreate();
    }

    // ---------- GitHub ----------

    private static String http(String method, String url, String body) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(15000);
        c.setReadTimeout(15000);
        c.setRequestProperty("Accept", "application/vnd.github+json");
        c.setRequestProperty("Authorization", "Bearer " + token());
        if (body != null) {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            OutputStream o = c.getOutputStream();
            o.write(body.getBytes("UTF-8"));
            o.close();
        }
        int code = c.getResponseCode();
        InputStream in = code < 400 ? c.getInputStream() : c.getErrorStream();
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        if (in != null) {
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) {
                bo.write(b, 0, n);
            }
            in.close();
        }
        String r = bo.toString("UTF-8");
        if (code >= 300) {
            String msg = r;
            try {
                msg = new JSONObject(r).optString("message", r);
            } catch (Throwable ignored) {
            }
            throw new Exception("GitHub " + code + ": " + msg);
        }
        return r;
    }

    private void load() {
        if (token().length() == 0) {
            status = TelegyouLang.t("Сначала вставьте токен GitHub");
            return;
        }
        status = TelegyouLang.t("Проверяю доступ…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                String st;
                try {
                    if (!token().equals(verifiedToken)) {
                        // проверку делает сервер GitHub — подделать её в своём форке нельзя
                        JSONObject repo = new JSONObject(http("GET", "https://api.github.com/repos/" + REPO, null));
                        JSONObject perm = repo.optJSONObject("permissions");
                        boolean canWrite = perm != null && (perm.optBoolean("admin") || perm.optBoolean("maintain") || perm.optBoolean("push"));
                        if (!canWrite) {
                            throw new Exception(TelegyouLang.t("у токена нет права записи в репозиторий ") + REPO);
                        }
                        verifiedToken = token();
                    }
                    JSONObject f = new JSONObject(http("GET", "https://api.github.com/repos/" + REPO + "/contents/badges.json?ref=" + BRANCH, null));
                    sha = f.getString("sha");
                    String content = new String(Base64.decode(f.getString("content"), Base64.DEFAULT), "UTF-8");
                    data = new JSONObject(content);
                    // Ensure this badge is available in the grant menu even before
                    // the shared badges branch has been refreshed with its definition.
                    JSONObject badgeDefs = data.optJSONObject("badges");
                    if (badgeDefs == null) {
                        badgeDefs = new JSONObject();
                        data.put("badges", badgeDefs);
                    }
                    if (!badgeDefs.has("developer")) {
                        JSONObject developer = new JSONObject();
                        developer.put("label", "Разработчик");
                        developer.put("icon", "🛠️");
                        developer.put("image", "badges/developer.png");
                        developer.put("svg", "badges/developer.svg");
                        developer.put("info", "Этот пользователь разработчик мода");
                        badgeDefs.put("developer", developer);
                    }
                    st = TelegyouLang.t("Список загружен");
                } catch (Throwable e) {
                    st = TelegyouLang.t("Ошибка: ") + e.getMessage();
                }
                final String fs = st;
                AndroidUtilities.runOnUIThread(new Runnable() {
                    @Override
                    public void run() {
                        status = fs;
                        rebuild();
                    }
                });
            }
        }).start();
    }

    private void save(final String what) {
        if (data == null || sha == null) {
            return;
        }
        status = TelegyouLang.t("Сохраняю…");
        rebuild();
        final String json;
        try {
            json = data.toString(2) + "\n";
        } catch (Throwable e) {
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                String st;
                try {
                    JSONObject body = new JSONObject();
                    body.put("message", "Badges: " + what);
                    body.put("branch", BRANCH);
                    body.put("sha", sha);
                    body.put("content", Base64.encodeToString(json.getBytes("UTF-8"), Base64.NO_WRAP));
                    JSONObject r = new JSONObject(http("PUT", "https://api.github.com/repos/" + REPO + "/contents/badges.json", body.toString()));
                    sha = r.getJSONObject("content").getString("sha");
                    st = TelegyouLang.t("Готово! Другие пользователи увидят изменения в течение 30 минут");
                    BadgeManager.forceRefresh();
                } catch (Throwable e) {
                    st = TelegyouLang.t("Ошибка: ") + e.getMessage();
                }
                final String fs = st;
                AndroidUtilities.runOnUIThread(new Runnable() {
                    @Override
                    public void run() {
                        status = fs;
                        rebuild();
                    }
                });
            }
        }).start();
    }

    // ---------- поиск пользователя ----------

    private void find(String q) {
        q = q.trim();
        targetId = 0;
        targetChannel = null;
        targetName = "";
        if (q.length() == 0) {
            return;
        }
        if (q.matches("\\d+")) {
            targetId = Long.parseLong(q);
            TLRPC.User u = MessagesController.getInstance(currentAccount).getUser(targetId);
            targetName = u != null ? UserObject.getUserName(u) : "ID " + q;
            rebuild();
            return;
        }
        final String uname = q.replace("@", "").replace("https://t.me/", "").replace("t.me/", "");
        TLRPC.TL_contacts_resolveUsername req = new TLRPC.TL_contacts_resolveUsername();
        req.username = uname;
        status = TelegyouLang.t("Ищу…");
        rebuild();
        ConnectionsManager.getInstance(currentAccount).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (response instanceof TLRPC.TL_contacts_resolvedPeer) {
                TLRPC.TL_contacts_resolvedPeer res = (TLRPC.TL_contacts_resolvedPeer) response;
                MessagesController.getInstance(currentAccount).putUsers(res.users, false);
                MessagesController.getInstance(currentAccount).putChats(res.chats, false);
                if (res.peer instanceof TLRPC.TL_peerUser && !res.users.isEmpty()) {
                    targetId = res.users.get(0).id;
                    targetName = UserObject.getUserName(res.users.get(0));
                } else if (!res.chats.isEmpty()) {
                    targetChannel = uname.toLowerCase();
                    targetName = res.chats.get(0).title;
                }
                status = TelegyouLang.t("Найдено");
            } else {
                status = TelegyouLang.t("Не найдено");
            }
            rebuild();
        }));
    }

    private void give(String badge) {
        try {
            if (targetChannel != null) {
                JSONObject ch = data.optJSONObject("channels");
                if (ch == null) {
                    ch = new JSONObject();
                    data.put("channels", ch);
                }
                if (badge == null) {
                    ch.remove(targetChannel);
                } else {
                    ch.put(targetChannel, badge);
                }
                save("@" + targetChannel + " -> " + badge);
            } else if (targetId != 0) {
                JSONObject us = data.optJSONObject("users");
                if (us == null) {
                    us = new JSONObject();
                    data.put("users", us);
                }
                if (badge == null) {
                    us.remove(String.valueOf(targetId));
                } else {
                    us.put(String.valueOf(targetId), badge);
                }
                save(targetId + " -> " + badge);
            }
        } catch (Throwable ignored) {
        }
    }

    // ---------- интерфейс ----------

    private TextView button(Context c, String s, boolean filled, View.OnClickListener l) {
        TextView t = filled ? TelegyouUi.textRaw(c, s, 15, TelegyouUi.onAccentColor(), true) : TelegyouUi.text(c, s, 15, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(TelegyouUi.dp(46));
        t.setPadding(TelegyouUi.dp(16), 0, TelegyouUi.dp(16), 0);
        t.setBackground(filled ? TelegyouUi.accentGrad(23) : TelegyouUi.glass(23));
        t.setOnClickListener(l);
        TelegyouUi.press(t);
        return t;
    }

    private EditText input(Context c, String hint, boolean secret) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setTextColor(TelegyouUi.adaptColor(Color.WHITE));
        e.setHintTextColor(TelegyouUi.adaptColor(0x80FFFFFF));
        e.setSingleLine(true);
        e.setBackground(TelegyouUi.inputBackground(18));
        e.setPadding(TelegyouUi.dp(16), TelegyouUi.dp(12), TelegyouUi.dp(16), TelegyouUi.dp(12));
        e.setInputType(secret ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD : InputType.TYPE_CLASS_TEXT);
        return e;
    }

    private void gap(LinearLayout l, View v, int dp) {
        LinearLayout.LayoutParams p = TelegyouUi.matchWrap();
        p.topMargin = TelegyouUi.dp(dp);
        l.addView(v, p);
    }

    /** Подтверждён ли доступ владельца сервером GitHub (для других экранов). */
    public static boolean verified(int account) {
        return isOwner(account) && verifiedToken != null && verifiedToken.equals(token());
    }

    private void streakAction(final boolean start) {
        String q = streakWho.getText().toString().trim();
        int days = 0;
        try {
            days = Integer.parseInt(streakDays.getText().toString().trim());
        } catch (Throwable ignored) {
        }
        if (q.length() == 0) {
            streakStatus = TelegyouLang.t("Впишите @ник");
            rebuild();
            return;
        }
        if (start && (days < 1 || days > 3650)) {
            streakStatus = TelegyouLang.t("Дней: от 1 до 3650");
            rebuild();
            return;
        }
        final int fd = days;
        final String uname = q.replace("@", "").replace("https://t.me/", "").replace("t.me/", "");
        if (uname.matches("\\d+")) {
            long id = Long.parseLong(uname);
            TLRPC.User u = MessagesController.getInstance(currentAccount).getUser(id);
            applyStreak(start, id, u != null ? UserObject.getUserName(u) : "ID " + id, fd);
            return;
        }
        streakStatus = TelegyouLang.t("Ищу…");
        rebuild();
        TLRPC.TL_contacts_resolveUsername req = new TLRPC.TL_contacts_resolveUsername();
        req.username = uname;
        ConnectionsManager.getInstance(currentAccount).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (response instanceof TLRPC.TL_contacts_resolvedPeer) {
                TLRPC.TL_contacts_resolvedPeer res = (TLRPC.TL_contacts_resolvedPeer) response;
                MessagesController.getInstance(currentAccount).putUsers(res.users, false);
                if (res.peer instanceof TLRPC.TL_peerUser && !res.users.isEmpty()) {
                    TLRPC.User u = res.users.get(0);
                    applyStreak(start, u.id, UserObject.getUserName(u), fd);
                    return;
                }
            }
            streakStatus = TelegyouLang.t("Пользователь не найден");
            rebuild();
        }));
    }

    private void applyStreak(boolean start, long id, String name, int days) {
        if (!verified(currentAccount)) {
            streakStatus = TelegyouLang.t("Нет подтверждённого доступа владельца");
            rebuild();
            return;
        }
        if (start) {
            org.telegram.messenger.TelegyouStreak.adminStart(id, name, days);
            streakStatus = TelegyouLang.t("Стрик запущен: ") + name + " \uD83D\uDD25" + days;
        } else {
            org.telegram.messenger.TelegyouStreak.adminCancel(id);
            streakStatus = TelegyouLang.t("Стрик отменён: ") + name;
        }
        try {
            org.telegram.messenger.NotificationCenter.getInstance(currentAccount).postNotificationName(org.telegram.messenger.NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_NAME);
        } catch (Throwable ignored) {
        }
        rebuild();
    }

    @Override
    protected void build(final Context c, LinearLayout list) {
        if (!isOwner(currentAccount)) {
            list.addView(TelegyouUi.note(c, TelegyouLang.t("Эта страница доступна только владельцу мода.")));
            return;
        }
        TextView st = TelegyouUi.text(c, status, 14, 0xCCFFFFFF, false);
        st.setPadding(TelegyouUi.dp(6), TelegyouUi.dp(4), TelegyouUi.dp(6), TelegyouUi.dp(4));
        list.addView(st);

        // токен
        list.addView(TelegyouUi.section(c, TelegyouLang.t("Доступ к GitHub")));
        LinearLayout tc = TelegyouUi.card(c);
        tc.setPadding(TelegyouUi.dp(14), TelegyouUi.dp(14), TelegyouUi.dp(14), TelegyouUi.dp(14));
        final EditText tok = input(c, token().length() > 0 ? TelegyouLang.t("Токен сохранён") : "github_pat_…", true);
        tc.addView(tok, TelegyouUi.matchWrap());
        gap(tc, button(c, TelegyouLang.t("Сохранить токен"), false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String s = tok.getText().toString().trim();
                if (s.length() > 0) {
                    prefs().edit().putString("gh_token", s).apply();
                    load();
                    rebuild();
                }
            }
        }), 10);
        tc.addView(TelegyouUi.note(c, TelegyouLang.t("Fine-grained токен: только репозиторий Telegyou, право Contents — Read and write. Хранится только на этом телефоне.")));
        list.addView(tc, TelegyouUi.matchWrap());

        if (data == null || !verified(currentAccount)) {
            list.addView(TelegyouUi.note(c, TelegyouLang.t("Функции владельца откроются после проверки токена сервером GitHub: нужен токен с правом записи в репозиторий faermeng-design/Telegyou.")));
            return;
        }

        // проверка стриков
        list.addView(TelegyouUi.section(c, TelegyouLang.t("Проверка стриков")));
        LinearLayout sc = TelegyouUi.card(c);
        sc.setPadding(TelegyouUi.dp(14), TelegyouUi.dp(14), TelegyouUi.dp(14), TelegyouUi.dp(14));
        streakWho = input(c, TelegyouLang.t("@ник или ID"), false);
        sc.addView(streakWho, TelegyouUi.matchWrap());
        streakDays = input(c, TelegyouLang.t("Сколько дней"), false);
        streakDays.setInputType(InputType.TYPE_CLASS_NUMBER);
        streakDays.setText("7");
        gap(sc, streakDays, 8);
        LinearLayout chips = new LinearLayout(c);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        for (final int dd : new int[]{3, 7, 30, 100, 365}) {
            TextView ch = button(c, String.valueOf(dd), false, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    streakDays.setText(String.valueOf(dd));
                }
            });
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, TelegyouUi.dp(40), 1f);
            cp.rightMargin = TelegyouUi.dp(6);
            chips.addView(ch, cp);
        }
        gap(sc, chips, 8);
        gap(sc, button(c, TelegyouLang.t("Запустить стрик"), true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                streakAction(true);
            }
        }), 10);
        gap(sc, button(c, TelegyouLang.t("Отменить стрик"), false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                streakAction(false);
            }
        }), 8);
        if (streakStatus.length() > 0) {
            TextView ss = TelegyouUi.text(c, streakStatus, 14, 0xCCFFFFFF, false);
            ss.setPadding(TelegyouUi.dp(4), TelegyouUi.dp(10), TelegyouUi.dp(4), 0);
            sc.addView(ss);
        }
        sc.addView(TelegyouUi.note(c, TelegyouLang.t("Стрик появится огоньком у имени в списке чатов (с 3 дней). Проверочный стрик хранится только на этом телефоне.")));
        list.addView(sc, TelegyouUi.matchWrap());

        // кому
        list.addView(TelegyouUi.section(c, TelegyouLang.t("Кому выдать")));
        LinearLayout wc = TelegyouUi.card(c);
        wc.setPadding(TelegyouUi.dp(14), TelegyouUi.dp(14), TelegyouUi.dp(14), TelegyouUi.dp(14));
        who = input(c, TelegyouLang.t("@ник или ID"), false);
        wc.addView(who, TelegyouUi.matchWrap());
        gap(wc, button(c, TelegyouLang.t("Найти"), false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                find(who.getText().toString());
            }
        }), 10);
        if (targetId != 0 || targetChannel != null) {
            TextView tn = TelegyouUi.text(c, targetName + (targetId != 0 ? "  \u00b7  ID " + targetId : "  \u00b7  @" + targetChannel), 16, Color.WHITE, true);
            tn.setPadding(TelegyouUi.dp(4), TelegyouUi.dp(14), TelegyouUi.dp(4), TelegyouUi.dp(6));
            wc.addView(tn);
            JSONObject badges = data.optJSONObject("badges");
            if (badges != null) {
                Iterator<String> it = badges.keys();
                while (it.hasNext()) {
                    final String k = it.next();
                    JSONObject b = badges.optJSONObject(k);
                    String label = (b != null ? b.optString("icon", "") + "  " + b.optString("label", k) : k);
                    gap(wc, button(c, TelegyouLang.t("Выдать: ") + label, true, new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            give(k);
                        }
                    }), 8);
                }
            }
            gap(wc, button(c, TelegyouLang.t("Снять бейдж"), false, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    give(null);
                }
            }), 8);
        }
        list.addView(wc, TelegyouUi.matchWrap());

        // выданные
        list.addView(TelegyouUi.section(c, TelegyouLang.t("Уже выданы")));
        LinearLayout lc = TelegyouUi.card(c);
        JSONObject us = data.optJSONObject("users");
        JSONObject ch = data.optJSONObject("channels");
        int n = 0;
        for (JSONObject map : new JSONObject[]{us, ch}) {
            if (map == null) {
                continue;
            }
            Iterator<String> it = map.keys();
            while (it.hasNext()) {
                final String k = it.next();
                String name = k;
                if (map == us) {
                    try {
                        TLRPC.User u = MessagesController.getInstance(currentAccount).getUser(Long.parseLong(k));
                        if (u != null) {
                            name = UserObject.getUserName(u) + " \u00b7 " + k;
                        }
                    } catch (Throwable ignored) {
                    }
                } else {
                    name = "@" + k;
                }
                final boolean isUser = map == us;
                if (n++ > 0) {
                    lc.addView(TelegyouUi.divider(c));
                }
                lc.addView(TelegyouUi.arrowRow(c, name, map.optString(k), new TelegyouUi.OnClick() {
                    @Override
                    public void run() {
                        if (isUser) {
                            targetId = Long.parseLong(k);
                            targetChannel = null;
                        } else {
                            targetId = 0;
                            targetChannel = k;
                        }
                        targetName = k;
                        rebuild();
                    }
                }));
            }
        }
        list.addView(lc, TelegyouUi.matchWrap());
    }
}
