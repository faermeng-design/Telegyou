package org.telegram.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.GhostMode;
import org.telegram.messenger.TelegyouDesignSwitch;
import org.telegram.messenger.TelegyouTheme;
import org.telegram.messenger.browser.Browser;

/** Главная страница настроек мода Telegyou — сгруппированные блоки. */
public class TelegyouSettingsFragment extends TelegyouPage {

    private static final String CHANNEL = "https://t.me/telegyoumod";
    private static final String CHAT = "https://t.me/+VvfmgwAyxYM4Njcy";
    private static final String[] GHOST_KEYS = {"no_online", "no_typing", "no_stories", "no_read"};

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
        t.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(18), TelegyouUi.dp(14), TelegyouUi.dp(18));
        t.setBackground(TelegyouUi.glass(26));
        t.addView(TelegyouUi.iconBox(c, icon, 46));
        TextView tt = TelegyouUi.text(c, title, 18, Color.WHITE, true);
        LinearLayout.LayoutParams tl = TelegyouUi.matchWrap();
        tl.topMargin = TelegyouUi.dp(26);
        t.addView(tt, tl);
        TextView ts = TelegyouUi.text(c, sub, 13.5f, 0x99FFFFFF, false);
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

    @Override
    protected void build(final Context c, LinearLayout list) {
        TelegyouTheme.touch();

        // ---- шапка: аватарка, название, версия
        LinearLayout hero = new LinearLayout(c);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);

        LinearLayout.LayoutParams av = new LinearLayout.LayoutParams(TelegyouUi.dp(156), TelegyouUi.dp(156));
        av.topMargin = TelegyouUi.dp(8);
        av.bottomMargin = TelegyouUi.dp(18);
        hero.addView(TelegyouKit.avatar(c), av);

        TextView name = TelegyouUi.text(c, "Telegyou", 38, Color.WHITE, true);
        hero.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView ver = TelegyouUi.text(c, TelegyouTheme.VERSION, 16, 0xA0FFFFFF, false);
        ver.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(8), TelegyouUi.dp(18), TelegyouUi.dp(8));
        hero.addView(ver, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        list.addView(hero, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Главный пункт сразу открывает архив удалённых и изменённых сообщений.
        View archive = tile(c, TelegyouUi.ARCHIVE, "Архив удалённых", "Удалённые и изменённые сообщения", new TelegyouUi.OnClick() {
            @Override public void run() {
                presentFragment(new TelegyouArchiveFragment());
            }
        });
        list.addView(archive, TelegyouUi.matchWrap());

        View security = tile(c, TelegyouUi.GHOST, "Защита", "Призрак и параметры сохранения", new TelegyouUi.OnClick() {
            @Override public void run() {
                presentFragment(new TelegyouSecurityFragment());
            }
        });
        list.addView(security, TelegyouUi.matchWrap());

        // ---- группа: Внешний вид
        View g3 = tile(c, TelegyouUi.PALETTE, "Внешний вид", TelegyouTheme.ACCENT_NAMES[TelegyouTheme.accentIndex()], new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouLookFragment());
            }
        });
        list.addView(g3, TelegyouUi.matchWrap());

        // ---- группа: баннер и язык
        View gb = tile(c, TelegyouUi.DASH, "Баннер", "Картинка в твоём профиле", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouBannerFragment());
            }
        });
        View gl = tile(c, TelegyouUi.STAR, "Языки", "Больше 50 языков", new TelegyouUi.OnClick() {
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

        View gChat = tile(c, TelegyouUi.SEND, "Чат Telegyou", "Общение с сообществом", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                Browser.openUrl(getParentActivity(), CHAT);
            }
        });
        list.addView(gChat, TelegyouUi.matchWrap());

        // ---- Расшифровка
        View g7 = tile(c, TelegyouUi.DASH, "Расшифровка", "Голос в текст: Telegyou", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouDesignFragment.Voice());
            }
        });
        View g8 = tile(c, TelegyouUi.PALETTE, "Плагины", "exteraGram", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouPluginsFragment());
            }
        });
        list.addView(row2(c, g7, g8));

        // Keep these entries in the canonical settings source: later modules install
        // this file over the earlier generated fragment.
        View pet = tile(c, TelegyouUi.PALETTE, "Питомец", TelegyouPetFragment.shortStatus(), new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouPetFragment());
            }
        });
        list.addView(pet, TelegyouUi.matchWrap());

        View developer = tile(c, TelegyouUi.DASH, "Меню разработчика", "Панель мода", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouAdminFragment());
            }
        });
        list.addView(developer, TelegyouUi.matchWrap());
    }
}
