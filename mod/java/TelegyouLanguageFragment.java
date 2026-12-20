package org.telegram.ui;

import android.content.Context;
import android.graphics.Color;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.TelegyouLang;
import org.telegram.messenger.TelegyouTheme;
import org.telegram.messenger.TelegyouTranslate;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.Locale;

/** Telegyou: выбор языка приложения. */
public class TelegyouLanguageFragment extends TelegyouPage {

    private static final String[][] LANGS = {
            {"ru", "Русский", "Russian"}, {"en", "English", "English"}, {"uk", "Українська", "Ukrainian"},
            {"hy", "Հայերեն", "Armenian"}, {"ka", "ქართული", "Georgian"}, {"az", "Azərbaycanca", "Azerbaijani"},
            {"kk", "Қазақша", "Kazakh"}, {"uz", "Oʻzbekcha", "Uzbek"}, {"ky", "Кыргызча", "Kyrgyz"},
            {"tg", "Тоҷикӣ", "Tajik"}, {"be", "Беларуская", "Belarusian"}, {"tr", "Türkçe", "Turkish"},
            {"ar", "العربية", "Arabic"}, {"fa", "فارسی", "Persian"}, {"he", "עברית", "Hebrew"},
            {"hi", "हिन्दी", "Hindi"}, {"bn", "বাংলা", "Bengali"}, {"ur", "اردو", "Urdu"},
            {"ta", "தமிழ்", "Tamil"}, {"th", "ไทย", "Thai"}, {"vi", "Tiếng Việt", "Vietnamese"},
            {"id", "Bahasa Indonesia", "Indonesian"}, {"ms", "Bahasa Melayu", "Malay"}, {"tl", "Filipino", "Filipino"},
            {"zh-CN", "简体中文", "Chinese simplified"}, {"zh-TW", "繁體中文", "Chinese traditional"},
            {"ja", "日本語", "Japanese"}, {"ko", "한국어", "Korean"}, {"de", "Deutsch", "German"},
            {"fr", "Français", "French"}, {"es", "Español", "Spanish"}, {"it", "Italiano", "Italian"},
            {"pt", "Português", "Portuguese"}, {"nl", "Nederlands", "Dutch"}, {"pl", "Polski", "Polish"},
            {"cs", "Čeština", "Czech"}, {"sk", "Slovenčina", "Slovak"}, {"sl", "Slovenščina", "Slovenian"},
            {"hr", "Hrvatski", "Croatian"}, {"sr", "Српски", "Serbian"}, {"bg", "Български", "Bulgarian"},
            {"mk", "Македонски", "Macedonian"}, {"ro", "Română", "Romanian"}, {"hu", "Magyar", "Hungarian"},
            {"el", "Ελληνικά", "Greek"}, {"sq", "Shqip", "Albanian"}, {"sv", "Svenska", "Swedish"},
            {"no", "Norsk", "Norwegian"}, {"da", "Dansk", "Danish"}, {"fi", "Suomi", "Finnish"},
            {"et", "Eesti", "Estonian"}, {"lv", "Latviešu", "Latvian"}, {"lt", "Lietuvių", "Lithuanian"},
            {"ca", "Català", "Catalan"}, {"mn", "Монгол", "Mongolian"}, {"sw", "Kiswahili", "Swahili"},
    };

    private String query = "";
    private String status = "";
    private TextView statusView;
    private LinearLayout rows;

    @Override
    protected String pageTitle() {
        return "Язык";
    }

    @Override
    protected void build(final Context c, LinearLayout list) {
        statusView = TelegyouUi.note(c, status.length() > 0 ? status : "Выбери язык: интерфейс Telegram и разделы мода переключатся на него. Первый перевод мода занимает около минуты и нужен интернет.");
        TelegyouKit.add(list, statusView, 0);
        LinearLayout translateCard = TelegyouUi.card(c);
        translateCard.addView(new TelegyouUi.SwitchRow(c, TelegyouLang.t("Автоперевод сообщений"),
                TelegyouLang.t("Автоматически переводить сообщения в чатах, где перевод доступен Telegram"),
                TelegyouTranslate.autoTranslateChats(), new TelegyouUi.OnBool() {
                    @Override public void on(boolean enabled) { TelegyouTranslate.setAutoTranslateChats(enabled); }
                }));
        TelegyouKit.add(list, translateCard, 12);

        EditText search = new EditText(c);
        search.setSingleLine(true);
        search.setTextSize(16);
        search.setTextColor(TelegyouUi.adaptColor(Color.WHITE));
        search.setHintTextColor(TelegyouUi.adaptColor(0x77FFFFFF));
        search.setHint(TelegyouLang.t("Найти язык"));
        search.setText(query);
        search.setPadding(TelegyouUi.dp(20), TelegyouUi.dp(15), TelegyouUi.dp(20), TelegyouUi.dp(15));
        search.setBackground(TelegyouUi.inputBackground(24));
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int d) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int d) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                query = s.toString().trim().toLowerCase(Locale.ROOT);
                fill(c);
            }
        });
        LinearLayout.LayoutParams sp = TelegyouUi.matchWrap();
        sp.leftMargin = TelegyouUi.dp(16);
        sp.rightMargin = TelegyouUi.dp(16);
        sp.topMargin = TelegyouUi.dp(14);
        list.addView(search, sp);

        rows = new LinearLayout(c);
        rows.setOrientation(LinearLayout.VERTICAL);
        TelegyouKit.add(list, rows, 6);
        fill(c);
    }

    private void fill(Context c) {
        rows.removeAllViews();
        String cur = TelegyouTranslate.code();
        if (query.length() == 0) {
            TelegyouKit.add(rows, row(c, "", "Как в Telegram", "Авто", cur.length() == 0), 8);
        }
        for (String[] l : LANGS) {
            if (query.length() > 0 && !(l[1] + " " + l[2] + " " + l[0]).toLowerCase(Locale.ROOT).contains(query)) {
                continue;
            }
            TelegyouKit.add(rows, row(c, l[0], l[1], l[2], cur.equals(l[0])), 8);
        }
    }

    private View row(Context c, final String code, final String name, String english, boolean selected) {
        LinearLayout r = TelegyouUi.card(c);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(13), TelegyouUi.dp(18), TelegyouUi.dp(13));
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        // названия языков не переводим: каждый должен узнать свой
        TextView title = TelegyouUi.text(c, "", 17, Color.WHITE, true);
        title.setText(code.length() == 0 ? TelegyouLang.t(name) : name);
        col.addView(title);
        TextView e = TelegyouUi.text(c, "", 13, 0x99FFFFFF, false);
        e.setText(code.length() == 0 ? TelegyouLang.t(english) : english);
        e.setPadding(0, TelegyouUi.dp(4), 0, 0);
        col.addView(e);
        r.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (selected) {
            r.addView(new TelegyouUi.Icon(c, TelegyouUi.CHECK, TelegyouUi.accentColor()), new LinearLayout.LayoutParams(TelegyouUi.dp(24), TelegyouUi.dp(24)));
        }
        r.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TelegyouUi.tick(v);
                choose(code);
            }
        });
        TelegyouUi.press(r);
        return r;
    }

    private void say(String s) {
        status = s;
        if (statusView != null) {
            statusView.setText(s);
        }
    }

    private void refreshAll() {
        try {
            if (getParentLayout() != null) {
                getParentLayout().rebuildAllFragmentViews(false, false);
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
        rebuild();
    }

    private void choose(final String code) {
        TelegyouTranslate.setCode(code);
        if (code.length() == 0) {
            say("");
            refreshAll();
            final String telegramCode = TelegyouTranslate.telegramCode();
            if (telegramCode.length() > 0 && !"ru".equalsIgnoreCase(telegramCode)) {
                TelegyouTranslate.download(currentAccount, telegramCode, new TelegyouTranslate.Progress() {
                    @Override
                    public void step(int done, int total) {
                        // Cached translation progress is intentionally quiet in automatic mode.
                    }

                    @Override
                    public void finish(boolean ok) {
                        if (TelegyouTranslate.code().length() == 0) {
                            refreshAll();
                        }
                    }
                });
            }
            return;
        }
        say(TelegyouLang.t("Переключаю язык…"));
        refreshAll();
        applyTelegram(code);
        TelegyouTranslate.download(currentAccount, code, new TelegyouTranslate.Progress() {
            @Override
            public void step(int done, int total) {
                if (code.equals(TelegyouTranslate.code())) {
                    say(TelegyouLang.t("Перевожу мод") + ": " + done + " / " + total);
                }
            }

            @Override
            public void finish(boolean ok) {
                if (!code.equals(TelegyouTranslate.code())) {
                    return;
                }
                status = ok ? TelegyouLang.t("Готово") : TelegyouLang.t("Перевод мода не докачался. Нажми на язык ещё раз позже.");
                refreshAll();
            }
        });
    }

    private static volatile int telegramApplyRun = 0;

    /** Перевод самого Telegram — из его официальных и пользовательских языковых пакетов. */
    private void applyTelegram(String code) {
        final int applyId = ++telegramApplyRun;
        String ask = code.equals("zh-CN") ? "zh-hans-raw" : code.equals("zh-TW") ? "zh-hant-raw" : code.equals("pt") ? "pt-br" : code.equals("no") ? "nb" : code;
        TLRPC.TL_langpack_getLanguage req = new TLRPC.TL_langpack_getLanguage();
        req.lang_pack = "android";
        req.lang_code = ask;
        ConnectionsManager.getInstance(currentAccount).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (applyId != telegramApplyRun) {
                return;
            }
            if (!(response instanceof TLRPC.TL_langPackLanguage) || ((TLRPC.TL_langPackLanguage) response).strings_count == 0) {
                if (getParentActivity() != null) {
                    android.widget.Toast.makeText(getParentActivity(), TelegyouLang.t("У Telegram нет готового пакета для этого языка: экраны Telegram показаны на английском, разделы мода переведены полностью"), android.widget.Toast.LENGTH_LONG).show();
                }
                // telegyou: нет официального пакета — переключаем хотя бы родной Telegram на английский,
                // чтобы интерфейс не оставался в случайном старом языке, пока разделы мода уже переведены.
                if (!"en".equals(code)) {
                    applyTelegram("en");
                }
                return;
            }
            try {
                TLRPC.TL_langPackLanguage language = (TLRPC.TL_langPackLanguage) response;
                language.lang_code = language.lang_code.replace('-', '_').toLowerCase();
                language.plural_code = language.plural_code.replace('-', '_').toLowerCase();
                if (language.base_lang_code != null) {
                    language.base_lang_code = language.base_lang_code.replace('-', '_').toLowerCase();
                }
                String key = (language.official ? "remote_" : "unofficial_") + language.lang_code;
                LocaleController.LocaleInfo info = LocaleController.getInstance().getLanguageFromDict(key);
                if (info == null) {
                    info = new LocaleController.LocaleInfo();
                    info.name = language.native_name;
                    info.nameEnglish = language.name;
                    info.shortName = language.lang_code;
                    info.baseLangCode = language.base_lang_code;
                    info.pluralLangCode = language.plural_code;
                    info.isRtl = language.rtl;
                    info.pathToFile = language.official ? "remote" : "unofficial";
                }
                LocaleController.getInstance().applyLanguage(info, true, false, false, true, currentAccount, null);
                refreshAll();
            } catch (Throwable t) {
                FileLog.e(t);
            }
        }));
    }
}
