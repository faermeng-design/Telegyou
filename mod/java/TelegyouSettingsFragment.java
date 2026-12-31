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
import org.telegram.messenger.TelegyouExpressive;
import org.telegram.messenger.TelegyouTheme;
import org.telegram.messenger.browser.Browser;

/** Главная страница настроек мода Telegyou — сгруппированные блоки. */
public class TelegyouSettingsFragment extends TelegyouPage {

    private boolean ownerChecked;
    private boolean ownerAdmin;
    private TextView serverConnectionText;
    private TextView serverConnectButton;

    private static final String CHANNEL = "https://t.me/telegyoumod";
    private static final String[] GHOST_KEYS = {"no_online", "no_typing", "no_stories", "no_read"};

    @Override
    public void onResume() {
        super.onResume();
        if (fragmentView != null) rebuild();
    }

    @Override
    protected String pageTitle() {
        return null;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (fragmentView != null) rebuild();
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
        if (!ownerChecked && TelegyouDataConsent.isPaired(c)) {
            ownerChecked = true;
            TelegyouTestQuest.call("admin_status", (result, error) -> {
                ownerAdmin = error == null && result != null && result.optBoolean("is_admin", false);
                if (ownerAdmin && fragmentView != null) rebuild();
            });
        }

        // ---- M3 Expressive profile and server status card
        LinearLayout hero = new LinearLayout(c);
        hero.setOrientation(LinearLayout.HORIZONTAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setPadding(TelegyouUi.dp(16), TelegyouUi.dp(16), TelegyouUi.dp(16), TelegyouUi.dp(16));
        hero.setBackground(org.telegram.ui.ActionBar.Theme.createRoundRectDrawable(
                TelegyouUi.dp(26), TelegyouExpressive.surfaceContainer()));

        LinearLayout.LayoutParams av = new LinearLayout.LayoutParams(TelegyouUi.dp(64), TelegyouUi.dp(64));
        av.rightMargin = TelegyouUi.dp(14);
        hero.addView(TelegyouKit.avatar(c), av);

        LinearLayout profileInfo = new LinearLayout(c);
        profileInfo.setOrientation(LinearLayout.VERTICAL);
        profileInfo.setGravity(Gravity.CENTER_VERTICAL);
        hero.addView(profileInfo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        profileInfo.addView(TelegyouUi.text(c, "Твой Telegyou", 21, Color.WHITE, true));
        TextView ver = TelegyouUi.text(c, TelegyouTheme.VERSION, 13, 0xA0FFFFFF, false);
        LinearLayout.LayoutParams verParams = TelegyouUi.matchWrap();
        verParams.topMargin = TelegyouUi.dp(3);
        profileInfo.addView(ver, verParams);
        serverConnectionText = TelegyouUi.text(c, "Проверяю подключение…", 12, 0xB3FFFFFF, false);
        LinearLayout.LayoutParams connectionParams = TelegyouUi.matchWrap();
        connectionParams.topMargin = TelegyouUi.dp(8);
        profileInfo.addView(serverConnectionText, connectionParams);
        serverConnectButton = TelegyouUi.textRaw(c, "Подключиться", 13, TelegyouTheme.onAccent(), true);
        serverConnectButton.setGravity(Gravity.CENTER);
        serverConnectButton.setPadding(TelegyouUi.dp(14), TelegyouUi.dp(8), TelegyouUi.dp(14), TelegyouUi.dp(8));
        serverConnectButton.setBackground(TelegyouUi.accentGrad(20));
        serverConnectButton.setVisibility(View.GONE);
        serverConnectButton.setOnClickListener(v -> TelegyouDataConsent.openFromSettings(c));
        LinearLayout.LayoutParams connectParams = TelegyouUi.matchWrap();
        connectParams.topMargin = TelegyouUi.dp(8);
        profileInfo.addView(serverConnectButton, connectParams);

        // Live count of linked Telegram accounts, not anonymous sessions.
        LinearLayout counter = new LinearLayout(c);
        counter.setOrientation(LinearLayout.VERTICAL);
        counter.setGravity(Gravity.CENTER);
        counter.setPadding(TelegyouUi.dp(8), TelegyouUi.dp(10), TelegyouUi.dp(8), TelegyouUi.dp(10));
        boolean counterDark = org.telegram.ui.ActionBar.Theme.isCurrentThemeDark();
        counter.setBackground(org.telegram.ui.ActionBar.Theme.createRoundRectDrawable(
                TelegyouUi.dp(20), TelegyouExpressive.primaryContainer(counterDark)));
        TextView counterValue = TelegyouUi.text(c, "—", 26, TelegyouExpressive.onSurface(counterDark), true);
        counterValue.setGravity(Gravity.CENTER);
        counter.addView(counterValue, TelegyouUi.matchWrap());
        TextView counterLabel = TelegyouUi.text(c, "Подключено", 11, TelegyouExpressive.onSurfaceVariant(counterDark), false);
        counterLabel.setGravity(Gravity.CENTER);
        counter.addView(counterLabel, TelegyouUi.matchWrap());
        LinearLayout.LayoutParams counterParams = new LinearLayout.LayoutParams(TelegyouUi.dp(92), ViewGroup.LayoutParams.WRAP_CONTENT);
        counterParams.leftMargin = TelegyouUi.dp(8);
        hero.addView(counter, counterParams);
        list.addView(hero, TelegyouUi.matchWrap());
        TelegyouTestQuest.call("server_stats", (result, error) -> {
            if (serverConnectionText == null || fragmentView == null) return;
            if (error != null || result == null) {
                serverConnectionText.setText("Не удалось проверить подключение к серверу Telegyou.");
                serverConnectButton.setVisibility(View.VISIBLE);
                return;
            }
            int count = result.optInt("connected_users", 0);
            counterValue.setText(String.valueOf(count));
            boolean connected = result.optBoolean("connected", false);
            if (result.optBoolean("unverified",false)) {
                serverConnectionText.setText("Не удалось проверить подключение к серверу Telegyou.");
                serverConnectButton.setVisibility(View.GONE);
                return;
            }
            serverConnectionText.setText(connected
                    ? (result.optBoolean("cached",false) ? "Аккаунт привязан. Данные из кеша" : "Аккаунт привязан")
                    : "Вы не подключены к серверу Telegyou");
            serverConnectButton.setVisibility(connected ? View.GONE : View.VISIBLE);
        });
        if (ownerAdmin) {
            list.addView(tile(c, TelegyouUi.STAR, "Выдача бейджей", "Пользователям, ботам, каналам и чатам", new TelegyouUi.OnClick() {
                @Override public void run() { presentFragment(new TelegyouOwnerFragment()); }
            }), TelegyouUi.matchWrap());
        }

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
        View g3 = tile(c, TelegyouUi.PALETTE, "Дизайн", TelegyouTheme.ACCENT_NAMES[TelegyouTheme.accentIndex()], new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouDesignHub(""));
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

        View gChat = tile(c, TelegyouUi.SEND, "Наш чат", "t.me/+VvfmgwAyxYM4Njcy", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                Browser.openUrl(getParentActivity(), "https://t.me/+VvfmgwAyxYM4Njcy");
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
        if (org.telegram.messenger.TelegyouPluginOpen.available()) {
            list.addView(row2(c,g7,g8));
        } else {
            list.addView(g7,TelegyouUi.matchWrap());
        }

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
