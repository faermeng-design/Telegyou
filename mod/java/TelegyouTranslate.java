package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;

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
            @Override public void finish(boolean ok) { }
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
        final int id = ++run;
        String base = c.toLowerCase(java.util.Locale.ROOT).replace('_', '-').split("-")[0];
        // Telegram translateText is account/Premium-gated on many clients. Use
        // on-device ML Kit for non-RU/EN/UK locales so the mod has a dependable
        // language path independent of Telegram account eligibility.
        if (!"en".equals(base) && !"uk".equals(base)) {
            translateLocally(c, list, 0, id, account, cb);
        } else {
            next(account, c, list, 0, id, 0, cb);
        }
    }

    private static String mlKitLanguage(String code) {
        String base = code == null ? "" : code.toLowerCase(java.util.Locale.ROOT).replace('_', '-').split("-")[0];
        if ("zh".equals(base)) return TranslateLanguage.CHINESE;
        if ("no".equals(base)) return TranslateLanguage.NORWEGIAN;
        return TranslateLanguage.fromLanguageTag(base);
    }

    private static void translateLocally(final String code, final ArrayList<String> list, final int index,
                                         final int id, final int account, final Progress cb) {
        if (id != run) return;
        if (index >= list.size()) { cb.finish(true); return; }
        final String target = mlKitLanguage(code);
        if (target == null) { next(account, code, list, index, id, 0, cb); return; }
        final Translator translator = Translation.getClient(new TranslatorOptions.Builder()
                .setSourceLanguage(TranslateLanguage.RUSSIAN).setTargetLanguage(target).build());
        DownloadConditions conditions = new DownloadConditions.Builder().build();
        translator.downloadModelIfNeeded(conditions).addOnSuccessListener(v -> {
            if (id == run) translateLocalOne(translator, code, list, index, id, account, cb);
            else translator.close();
        }).addOnFailureListener(error -> {
            translator.close();
            FileLog.e(error);
            if (id == run) next(account, code, list, 0, id, 0, cb);
        });
    }

    private static void translateLocalOne(final Translator translator, final String code,
                                          final ArrayList<String> list, final int index,
                                          final int id, final int account, final Progress cb) {
        if (id != run) { translator.close(); return; }
        if (index >= list.size()) { translator.close(); cb.finish(true); return; }
        final String key = list.get(index);
        translator.translate(key.trim()).addOnSuccessListener(value -> {
            if (id != run) { translator.close(); return; }
            if (value != null && value.trim().length() > 0) {
                String trimmed = key.trim();
                int head = key.indexOf(trimmed);
                String translated = key.substring(0, head) + value.trim() + key.substring(head + trimmed.length());
                prefs("telegyou_tr_" + code).edit().putString(key, translated).apply();
                version++;
            }
            if ((index + 1) % 10 == 0 || index + 1 == list.size()) cb.step(index + 1, list.size());
            translateLocalOne(translator, code, list, index + 1, id, account, cb);
        }).addOnFailureListener(error -> {
            FileLog.e(error);
            // Keep going: one unsupported phrase must not stop the rest of the UI.
            translateLocalOne(translator, code, list, index + 1, id, account, cb);
        });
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
            if (fails < 3 && wait <= 60) {
                AndroidUtilities.runOnUIThread(() -> next(account, c, list, from, id, fails + 1, cb), (Math.max(2, wait) + 1) * 1000L);
            } else {
                FileLog.e("telegyou translate: " + (err == null ? "?" : err.text));
                cb.finish(false);
            }
        }));
    }
}
