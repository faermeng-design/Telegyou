package org.telegram.ui;

import android.content.Context;
import android.widget.LinearLayout;

import org.telegram.messenger.GhostMode;
import org.telegram.messenger.TelegyouLang;
import org.telegram.messenger.TelegyouStyle;

/** Telegyou: «Защита» — призрак, удалённые, изменённые и вид удалённых в одном месте. */
public class TelegyouSecurityFragment extends TelegyouPage {

    private static final String[][] GHOST = {
            {"no_online", "Скрыть статус «в сети»"},
            {"no_typing", "Скрыть «печатает…»"},
            {"no_stories", "Анонимные истории"},
            {"no_read", "Не отмечать прочитанным"},
    };

    @Override
    protected String pageTitle() {
        return TelegyouLang.t("Защита");
    }

    private int ghostCount() {
        int n = 0;
        for (int i = 0; i < GHOST.length; i++) {
            if (GhostMode.get(GHOST[i][0])) {
                n++;
            }
        }
        return n;
    }

    @Override
    protected void build(final Context c, LinearLayout list) {
        // ---- призрак
        list.addView(TelegyouUi.section(c, TelegyouLang.t("Режим призрака")));
        LinearLayout g = TelegyouUi.card(c);
        g.addView(new TelegyouUi.SwitchRow(c, TelegyouLang.t("Режим призрака"),
                TelegyouLang.t("Включает и выключает все функции ниже"),
                ghostCount() > 0, new TelegyouUi.OnBool() {
            @Override
            public void on(boolean v) {
                for (int i = 0; i < GHOST.length; i++) {
                    GhostMode.set(GHOST[i][0], v);
                }
                rebuild();
            }
        }));
        for (int i = 0; i < GHOST.length; i++) {
            final String key = GHOST[i][0];
            g.addView(TelegyouUi.divider(c));
            g.addView(new TelegyouUi.SwitchRow(c, GHOST[i][1], TelegyouLang.t("Собеседник этого не увидит"),
                    GhostMode.get(key), new TelegyouUi.OnBool() {
                @Override
                public void on(boolean v) {
                    GhostMode.set(key, v);
                    rebuild();
                }
            }));
        }
        list.addView(g);

        // ---- удалённые
        list.addView(TelegyouUi.section(c, TelegyouLang.t("Удалённые сообщения")));
        LinearLayout d = TelegyouUi.card(c);
        d.addView(new TelegyouUi.SwitchRow(c, TelegyouLang.t("Сохранять удалённые"),
                TelegyouLang.t("Что удалит собеседник, останется у тебя"),
                GhostMode.get("keep_deleted"), new TelegyouUi.OnBool() {
            @Override
            public void on(boolean v) {
                GhostMode.set("keep_deleted", v);
            }
        }));
        d.addView(TelegyouUi.divider(c));
        d.addView(new TelegyouUi.SwitchRow(c, TelegyouLang.t("Сгорающие не исчезают"),
                TelegyouLang.t("Фото и голосовые можно открывать много раз"),
                GhostMode.get("keep_burn"), new TelegyouUi.OnBool() {
            @Override
            public void on(boolean v) {
                GhostMode.set("keep_burn", v);
            }
        }));
        d.addView(TelegyouUi.divider(c));
        d.addView(new TelegyouUi.SwitchRow(c, TelegyouLang.t("Сообщения об удалённых и изменённых"),
                TelegyouLang.t("Уведомлять, когда собеседник удаляет или изменяет сообщение"),
                org.telegram.messenger.TelegyouDeletedArchive.notifyEnabled(), new TelegyouUi.OnBool() {
            @Override
            public void on(boolean v) {
                org.telegram.messenger.TelegyouDeletedArchive.setNotifyEnabled(v);
            }
        }));
        d.addView(TelegyouUi.divider(c));
        d.addView(TelegyouUi.arrowRow(c, TelegyouLang.t("Архив удалённых и изменений"), "",
                new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouArchiveFragment());
            }
        }));
        list.addView(d);

        // ---- изменённые
        list.addView(TelegyouUi.section(c, TelegyouLang.t("Изменённые сообщения")));
        LinearLayout e = TelegyouUi.card(c);
        e.addView(TelegyouUi.arrowRow(c, TelegyouLang.t("История изменений"),
                TelegyouLang.t("Что менялось в каждом сообщении"),
                new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouEditsFragment());
            }
        }));
        list.addView(e);
        list.addView(TelegyouUi.note(c, TelegyouLang.t("Правки собеседника запоминаются автоматически. В меню сообщения появится «Посмотреть изменения».")));

        // ---- вид удалённых
        list.addView(TelegyouUi.section(c, TelegyouLang.t("Вид удалённых")));
        LinearLayout v = TelegyouUi.card(c);
        v.addView(TelegyouUi.arrowRow(c, TelegyouLang.t("Пометка и прозрачность"),
                TelegyouLang.t("Прозрачность " + TelegyouStyle.dimPercent() + "%"),
                new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouMarksFragment());
            }
        }));
        list.addView(v);
    }
}
