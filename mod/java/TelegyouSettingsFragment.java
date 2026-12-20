package org.telegram.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.GhostMode;
import org.telegram.messenger.TelegyouDesignSwitch;
import org.telegram.messenger.TelegyouLang;
import org.telegram.messenger.TelegyouTheme;
import org.telegram.messenger.browser.Browser;

/** Главная страница настроек мода Telegyou — сгруппированные блоки. */
public class TelegyouSettingsFragment extends TelegyouPage {

    private static final String CHANNEL = "https://t.me/telegyoumod";
    private static final String[] GHOST_KEYS = {"no_online", "no_typing", "no_stories", "no_read"};
    private static final String[][] SEARCH_ITEMS = {
            {"Защита", "Призрак онлайн прочитано истории ghost privacy"},
            {"Архив", "Удалённые изменения сообщения история archive edits"},
            {"Внешний вид", "Тема цвет дизайн стиль оформление appearance theme"},
            {"Баннер", "Профиль фон картинка banner profile"},
            {"Языки", "Перевод язык language translation"},
            {"Кто печатает", "Набор текста typing"},
            {"Расшифровка", "Голос текст аудио voice transcription"},
            {"Плагины", "exteraGram plugins"},
            {"Питомец", "Кот животное pet"},
            {"Статистика", "Стрик дни streak statistics"},
            {"Вид удалённых", "Прозрачность метка deleted style"},
            {"Что нового", "Версия обновление release changelog"},
            {"Стрики", "Серии самолётики streaks"},
            {"Дизайн", "Интерфейс папки панель ползунки material"},
            {"Прокси", "Подключение proxy"}
    };

    @Override
    protected String pageTitle() {
        return null;
    }

    private int ghostCount() {
        int n = 0;
        for (int i = 0; i < GHOST_KEYS.length; i++) {
            if (GhostMode.get(GHOST_KEYS[i])) {
                n++;
            }
        }
        return n;
    }

    private LinearLayout tile(Context c, String icon, String title, String sub, final TelegyouUi.OnClick click) {
        LinearLayout t = new LinearLayout(c);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(TelegyouUi.dp(14), TelegyouUi.dp(13), TelegyouUi.dp(14), TelegyouUi.dp(13));
        if (org.telegram.messenger.TelegyouExpressive.design()) {
            GradientDrawable surface = new GradientDrawable();
            surface.setColor(org.telegram.messenger.TelegyouExpressive.surfaceContainerLow());
            surface.setCornerRadius(TelegyouUi.dp(20));
            t.setBackground(surface);
            t.setElevation(0f);
        } else {
            t.setBackground(TelegyouUi.glass(26));
        }
        t.addView(TelegyouUi.iconBox(c, icon, 38));
        int titleColor = org.telegram.messenger.TelegyouExpressive.design()
                ? org.telegram.messenger.TelegyouExpressive.onSurface(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark())
                : Color.WHITE;
        int subtitleColor = org.telegram.messenger.TelegyouExpressive.design()
                ? org.telegram.messenger.TelegyouExpressive.onSurfaceVariant(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark())
                : 0x99FFFFFF;
        TextView tt = TelegyouUi.text(c, title, 16, titleColor, true);
        LinearLayout.LayoutParams tl = TelegyouUi.matchWrap();
        tl.topMargin = TelegyouUi.dp(9);
        t.addView(tt, tl);
        TextView ts = TelegyouUi.text(c, sub, 13.5f, subtitleColor, false);
        LinearLayout.LayoutParams sl = TelegyouUi.matchWrap();
        sl.topMargin = TelegyouUi.dp(5);
        t.addView(ts, sl);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TelegyouUi.tick(v);
                click.run();
            }
        });
        TelegyouUi.press(t);
        return t;
    }

    private LinearLayout row2(Context c, View a, View b) {
        LinearLayout r = new LinearLayout(c);
        if (c.getResources().getConfiguration().screenWidthDp < 360
                || c.getResources().getConfiguration().fontScale >= 1.3f) {
            r.setOrientation(LinearLayout.VERTICAL);
            r.addView(a, TelegyouUi.matchWrap());
            LinearLayout.LayoutParams bp = TelegyouUi.matchWrap();
            bp.topMargin = TelegyouUi.dp(12);
            r.addView(b, bp);
            LinearLayout.LayoutParams rp = TelegyouUi.matchWrap();
            rp.setMargins(TelegyouUi.dp(16), TelegyouUi.dp(12), TelegyouUi.dp(16), 0);
            r.setLayoutParams(rp);
            return r;
        }
        r.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        ap.rightMargin = TelegyouUi.dp(6);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        bp.leftMargin = TelegyouUi.dp(6);
        r.addView(a, ap);
        r.addView(b, bp);
        LinearLayout.LayoutParams rp = TelegyouUi.matchWrap();
        rp.leftMargin = TelegyouUi.dp(16);
        rp.rightMargin = TelegyouUi.dp(16);
        rp.topMargin = TelegyouUi.dp(12);
        r.setLayoutParams(rp);
        return r;
    }

    private void openSearchResult(int index, View keyboardView) {
        AndroidUtilities.hideKeyboard(keyboardView);
        switch (index) {
            case 0: presentFragment(new TelegyouSecurityFragment()); break;
            case 1: presentFragment(new TelegyouArchiveFragment()); break;
            case 2: presentFragment(new TelegyouLookFragment()); break;
            case 3: presentFragment(new TelegyouBannerFragment()); break;
            case 4: presentFragment(new TelegyouLanguageFragment()); break;
            case 5: presentFragment(new TelegyouTypingFragment()); break;
            case 6: presentFragment(new TelegyouDesignFragment.Voice()); break;
            case 7: presentFragment(new TelegyouPluginsFragment()); break;
            case 8: presentFragment(new TelegyouPetFragment()); break;
            case 9: presentFragment(new TelegyouStatsFragment()); break;
            case 10: presentFragment(new TelegyouMarksFragment()); break;
            case 12: presentFragment(new TelegyouStreakListFragment()); break;
            case 13: presentFragment(new TelegyouDesignFragment()); break;
            case 14: presentFragment(new TelegyouProxyFragment()); break;
            case 11: org.telegram.ui.Components.TelegyouWhatsNew.show(getParentActivity()); break;
        }
    }

    private void addSearch(Context c, LinearLayout root, LinearLayout dashboard) {
        LinearLayout bar = new LinearLayout(c);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(TelegyouUi.inputBackground(28));
        TelegyouUi.Icon magnifier = new TelegyouUi.Icon(c, TelegyouM3Icons.SEARCH, Color.WHITE);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(TelegyouUi.dp(22), TelegyouUi.dp(22));
        iconLp.setMarginEnd(TelegyouUi.dp(12));
        bar.addView(magnifier, iconLp);
        bar.setPadding(TelegyouUi.dp(16), 0, TelegyouUi.dp(8), 0);
        EditText input = new EditText(c);
        input.setSingleLine(true);
        input.setTextSize(16);
        input.setTextColor(TelegyouUi.adaptColor(Color.WHITE));
        input.setHintTextColor(TelegyouUi.adaptColor(0x99FFFFFF));
        input.setHint(TelegyouLang.t("Поиск настроек"));
        input.setBackgroundColor(Color.TRANSPARENT);
        input.setPadding(0, 0, 0, 0);
        bar.addView(input, new LinearLayout.LayoutParams(0, TelegyouUi.dp(52), 1f));
        TelegyouUi.Icon clear = new TelegyouUi.Icon(c, TelegyouM3Icons.CLOSE, Color.WHITE);
        clear.setPadding(TelegyouUi.dp(12), TelegyouUi.dp(12), TelegyouUi.dp(12), TelegyouUi.dp(12));
        clear.setContentDescription(TelegyouLang.t("Очистить"));
        clear.setVisibility(View.GONE);
        clear.setOnClickListener(v -> input.setText(""));
        bar.addView(clear, new LinearLayout.LayoutParams(TelegyouUi.dp(44), TelegyouUi.dp(48)));
        LinearLayout.LayoutParams bp = TelegyouUi.matchWrap();
        bp.setMargins(TelegyouUi.dp(16), TelegyouUi.dp(8), TelegyouUi.dp(16), TelegyouUi.dp(8));
        root.addView(bar, bp);

        LinearLayout results = new LinearLayout(c);
        results.setOrientation(LinearLayout.VERTICAL);
        results.setVisibility(View.GONE);
        root.addView(results, TelegyouUi.matchWrap());
        String[] titles = new String[SEARCH_ITEMS.length];
        String[] terms = new String[SEARCH_ITEMS.length];
        for (int i = 0; i < SEARCH_ITEMS.length; i++) {
            titles[i] = TelegyouLang.t(SEARCH_ITEMS[i][0]);
            terms[i] = (SEARCH_ITEMS[i][0] + " " + titles[i] + " " + SEARCH_ITEMS[i][1])
                    .toLowerCase(java.util.Locale.ROOT);
        }
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable value) {
                String query = value.toString().trim().toLowerCase(java.util.Locale.ROOT);
                boolean searching = !query.isEmpty();
                clear.setVisibility(value.length() > 0 ? View.VISIBLE : View.GONE);
                dashboard.setVisibility(searching ? View.GONE : View.VISIBLE);
                results.setVisibility(searching ? View.VISIBLE : View.GONE);
                results.removeAllViews();
                if (!searching) return;
                LinearLayout card = TelegyouUi.card(c);
                String[] words = query.split("\\s+");
                for (int i = 0; i < SEARCH_ITEMS.length; i++) {
                    boolean matches = true;
                    for (String word : words) {
                        if (!terms[i].contains(word)) { matches = false; break; }
                    }
                    if (!matches) continue;
                    final int index = i;
                    if (card.getChildCount() > 0) card.addView(TelegyouUi.divider(c));
                    card.addView(TelegyouUi.arrowRow(c, titles[i], null, () -> openSearchResult(index, input)));
                }
                if (card.getChildCount() > 0) results.addView(card);
                else results.addView(TelegyouUi.note(c, TelegyouLang.t("Ничего не найдено")));
            }
        });
    }

    @Override
    protected void build(final Context c, LinearLayout root) {
        TelegyouTheme.touch();
        LinearLayout list = new LinearLayout(c);
        list.setOrientation(LinearLayout.VERTICAL);
        addSearch(c, root, list);
        root.addView(list, TelegyouUi.matchWrap());

        // ---- шапка: аватарка, название, версия
        LinearLayout hero = new LinearLayout(c);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);

        LinearLayout.LayoutParams av = new LinearLayout.LayoutParams(TelegyouUi.dp(80), TelegyouUi.dp(80));
        av.topMargin = TelegyouUi.dp(8);
        av.bottomMargin = TelegyouUi.dp(18);
        hero.addView(TelegyouKit.avatar(c), av);

        int heroTextColor = org.telegram.messenger.TelegyouExpressive.design()
                ? org.telegram.messenger.TelegyouExpressive.onSurface(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark())
                : Color.WHITE;
        int heroSubColor = org.telegram.messenger.TelegyouExpressive.design()
                ? org.telegram.messenger.TelegyouExpressive.onSurfaceVariant(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark())
                : 0xA0FFFFFF;
        TextView name = TelegyouUi.text(c, "Telegyou", 26, heroTextColor, true);
        hero.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView ver = TelegyouUi.text(c, TelegyouTheme.VERSION, 16, heroSubColor, false);
        ver.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(8), TelegyouUi.dp(18), TelegyouUi.dp(8));
        hero.addView(ver, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        list.addView(hero, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // ---- группа: Защита
        View g1 = tile(c, TelegyouUi.GHOST, "Защита", "Призрак, удалённые, изменённые", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouSecurityFragment());
            }
        });
        View g2 = tile(c, TelegyouUi.TRASH, "Архив", "Удалённые и изменения", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouArchiveFragment());
            }
        });
        list.addView(row2(c, g1, g2));

        // ---- группа: Внешний вид
        View g3 = tile(c, TelegyouUi.PALETTE, "Внешний вид", TelegyouTheme.ACCENT_NAMES[TelegyouTheme.accentIndex()], new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouLookFragment());
            }
        });
        list.addView(g3, TelegyouUi.matchWrap());

        // ---- группа: баннер и язык
        View gb = tile(c, TelegyouM3Icons.IMAGE, "Баннер", "Картинка в твоём профиле", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouBannerFragment());
            }
        });
        View gl = tile(c, TelegyouM3Icons.LANGUAGE, "Языки", "Больше 50 языков", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouLanguageFragment());
            }
        });
        list.addView(row2(c, gb, gl));

        View gt = tile(c, TelegyouUi.EYE, "Кто печатает", "Подсказка, когда тебе пишут", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouTypingFragment());
            }
        });
        View g6 = tile(c, TelegyouUi.SEND, "Наш канал", "t.me/telegyoumod", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                Browser.openUrl(getParentActivity(), CHANNEL);
            }
        });
        list.addView(row2(c, gt, g6));

        View gChat = tile(c, TelegyouM3Icons.FORUM, "Наш чат", "t.me/+VvfmgwAyxYM4Njcy", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                Browser.openUrl(getParentActivity(), "https://t.me/+VvfmgwAyxYM4Njcy");
            }
        });
        list.addView(gChat, TelegyouUi.matchWrap());

        // ---- Расшифровка
        View g7 = tile(c, TelegyouM3Icons.MIC, "Расшифровка", "Голос в текст: Telegyou", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouDesignFragment.Voice());
            }
        });
        View g8 = tile(c, TelegyouM3Icons.APPS, "Плагины", "exteraGram", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouPluginsFragment());
            }
        });
        list.addView(row2(c, g7, g8));

        // Keep these entries in the canonical settings source: later modules install
        // this file over the earlier generated fragment.
        View pet = tile(c, TelegyouM3Icons.PETS, "Питомец", TelegyouPetFragment.shortStatus(), new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouPetFragment());
            }
        });
        View streaks = tile(c, TelegyouM3Icons.SEND, "Стрики", "Серии общения",
                () -> presentFragment(new TelegyouStreakListFragment()));
        list.addView(row2(c, streaks, pet));
        list.addView(row2(c, tile(c, TelegyouM3Icons.TUNE, "Дизайн", TelegyouDesignFragment.shortStatus(),
                () -> presentFragment(new TelegyouDesignFragment())),
                tile(c, TelegyouM3Icons.WIFI, "Прокси", "Подключение",
                () -> presentFragment(new TelegyouProxyFragment()))));

        View developer = tile(c, TelegyouUi.DASH, "Меню разработчика", "Панель мода", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouAdminFragment());
            }
        });
        list.addView(developer, TelegyouUi.matchWrap());
    }
}

