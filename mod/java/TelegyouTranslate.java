package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;

/** Telegyou: свой язык мода. Строки переводятся переводчиком Telegram один раз и сохраняются на телефоне. */
public class TelegyouTranslate {

    private static final int BATCH = 20;
    private static volatile String code;
    private static volatile String autoCode = "";
    private static volatile int run;

    /** Растёт при смене языка и по мере прихода перевода — страницы мода перестраиваются. */
    public static volatile int version = 0;

    public interface Progress {
        void step(int done, int total);

        void finish(boolean ok);
    }

    private static SharedPreferences prefs(String name) {
        return ApplicationLoader.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE);
    }

    /** "" — язык берётся из Telegram. */
    public static String code() {
        String c = code;
        if (c == null) {
            try {
                c = prefs("telegyou_lang").getString("code", "");
                code = c;
            } catch (Throwable t) {
                return "";
            }
        }
        return c;
    }

    public static void setCode(String c) {
        code = c;
        run++;
        autoCode = "";
        version++;
        prefs("telegyou_lang").edit().putString("code", c).apply();
    }

    /** Telegram's active language, normalized to the translation cache format. */
    public static String telegramCode() {
        try {
            LocaleController.LocaleInfo li = LocaleController.getInstance().getCurrentLocaleInfo();
            if (li != null) {
                String value = li.pluralLangCode != null && li.pluralLangCode.length() > 0
                        ? li.pluralLangCode : li.shortName;
                if (value != null && value.length() > 0) {
                    return value.replace('_', '-');
                }
            }
        } catch (Throwable ignored) {
        }
        return java.util.Locale.getDefault().toLanguageTag();
    }

    /** Download untranslated Telegyou strings for Telegram's current language once per language. */
    public static void ensureTelegramLanguage(int account) {
        if (code().length() > 0) return;
        String target = telegramCode();
        if (target.length() == 0 || target.toLowerCase(java.util.Locale.ROOT).startsWith("ru")
                || target.equals(autoCode)) return;
        synchronized (TelegyouTranslate.class) {
            if (code().length() > 0 || target.equals(autoCode)) return;
            autoCode = target;
        }
        download(account, target, new Progress() {
            @Override public void step(int done, int total) { }
            @Override public void finish(boolean ok) {
                if (!ok) {
                    synchronized (TelegyouTranslate.class) {
                        if (target.equals(autoCode)) autoCode = "";
                    }
                }
            }
        });
    }

    public static boolean autoTranslateChats() {
        return prefs("telegyou_lang").getBoolean("auto_translate_chats", false);
    }

    public static void setAutoTranslateChats(boolean value) {
        prefs("telegyou_lang").edit().putBoolean("auto_translate_chats", value).apply();
    }

    /** Use Telegram's own translation controller for dialogs where the account is eligible. */
    public static void maybeAutoTranslate(int account, long dialogId) {
        if (!autoTranslateChats() || dialogId == 0) return;
        try {
            TranslateController controller = MessagesController.getInstance(account).getTranslateController();
            if (controller.isDialogTranslatable(dialogId) && !controller.isTranslatingDialog(dialogId))
                controller.toggleTranslatingDialog(dialogId, true);
        } catch (Throwable ignored) { }
    }

    public static String cached(String c, String ru) {
        try {
            return prefs("telegyou_tr_" + c).getString(ru, null);
        } catch (Throwable t) {
            return null;
        }
    }

    private static ArrayList<String> missing(String c) {
        ArrayList<String> out = new ArrayList<>();
        SharedPreferences p = prefs("telegyou_tr_" + c);
        for (String k : TelegyouKeys.all()) {
            if (!p.contains(k) && !TelegyouLang.builtIn(c, k)) {
                out.add(k);
            }
        }
        return out;
    }

    public static void download(final int account, final String c, final Progress cb) {
        if (c.length() == 0 || "ru".equals(c)) {
            cb.finish(true);
            return;
        }
        final ArrayList<String> list = missing(c);
        next(account, c, list, 0, ++run, 0, cb);
    }

    private static void next(final int account, final String c, final ArrayList<String> list, final int from, final int id, final int fails, final Progress cb) {
        if (id != run) {
            return;
        }
        if (from >= list.size()) {
            cb.finish(true);
            return;
        }
        final int to = Math.min(list.size(), from + BATCH);
        TLRPC.TL_messages_translateText req = new TLRPC.TL_messages_translateText();
        req.flags |= 2;
        for (int i = from; i < to; i++) {
            TLRPC.TL_textWithEntities t = new TLRPC.TL_textWithEntities();
            t.text = list.get(i).trim();
            req.text.add(t);
        }
        req.to_lang = c;
        ConnectionsManager.getInstance(account).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            if (id != run) {
                return;
            }
            if (res instanceof TLRPC.TL_messages_translateResult) {
                ArrayList<TLRPC.TL_textWithEntities> r = ((TLRPC.TL_messages_translateResult) res).result;
                SharedPreferences.Editor e = prefs("telegyou_tr_" + c).edit();
                for (int i = 0; i < r.size() && from + i < to; i++) {
                    String key = list.get(from + i);
                    String v = r.get(i).text;
                    if (v == null || v.length() == 0) {
                        continue;
                    }
                    // пробелы по краям нужны там, где строка склеивается с числом
                    String head = key.substring(0, key.indexOf(key.trim()));
                    String tail = key.substring(head.length() + key.trim().length());
                    e.putString(key, head + v.trim() + tail);
                }
                e.apply();
                version++;
                cb.step(to, list.size());
                AndroidUtilities.runOnUIThread(() -> next(account, c, list, to, id, 0, cb), 600);
                return;
            }
            int wait = 0;
            if (err != null && err.text != null && err.text.startsWith("FLOOD_WAIT_")) {
                wait = Utilities.parseInt(err.text);
            }
            if (wait > 0 && fails < 2 && wait <= 30) {
                AndroidUtilities.runOnUIThread(() -> next(account, c, list, from, id, fails + 1, cb), (wait + 1) * 1000L);
            } else {
                FileLog.e("telegyou translate: " + (err == null ? "?" : err.text));
                fallbackHttpBatch(account, c, list, from, to, id, cb);
            }
        }));
    }

    private static void fallbackHttpBatch(final int account, final String c, final ArrayList<String> list, final int from, final int to, final int id, final Progress cb) {
        Utilities.globalQueue.postRunnable(() -> {
            SharedPreferences.Editor e = prefs("telegyou_tr_" + c).edit();
            int okCount = 0;
            String lang = c.replace('_', '-');
            for (int i = from; i < to; i++) {
                if (id != run) {
                    return;
                }
                String key = list.get(i);
                String trimmed = key.trim();
                if (trimmed.length() == 0) {
                    continue;
                }
                String tr = httpTranslate(trimmed, lang);
                if (tr != null && tr.length() > 0) {
                    String head = key.substring(0, key.indexOf(trimmed));
                    String tail = key.substring(head.length() + trimmed.length());
                    e.putString(key, head + tr.trim() + tail);
                    okCount++;
                }
            }
            if (okCount > 0) {
                e.apply();
                version++;
            }
            final boolean any = okCount > 0;
            AndroidUtilities.runOnUIThread(() -> {
                if (id != run) {
                    return;
                }
                if (any) {
                    cb.step(to, list.size());
                    AndroidUtilities.runOnUIThread(() -> next(account, c, list, to, id, 0, cb), 200);
                } else {
                    cb.finish(false);
                }
            });
        });
    }

    private static String httpTranslate(String text, String toLang) {
        java.net.HttpURLConnection conn = null;
        try {
            String url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=ru&tl="
                    + java.net.URLEncoder.encode(toLang, "UTF-8")
                    + "&dt=t&q=" + java.net.URLEncoder.encode(text, "UTF-8");
            conn = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
            conn.setConnectTimeout(4000);
            conn.setReadTimeout(5000);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0");
            if (conn.getResponseCode() != 200) {
                return null;
            }
            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(conn.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
            br.close();
            org.json.JSONArray root = new org.json.JSONArray(sb.toString());
            org.json.JSONArray segs = root.getJSONArray(0);
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < segs.length(); i++) {
                org.json.JSONArray seg = segs.getJSONArray(i);
                if (!seg.isNull(0)) {
                    out.append(seg.getString(0));
                }
            }
            return out.toString();
        } catch (Throwable t) {
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }
}
