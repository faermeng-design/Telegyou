package org.telegram.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BadgeManager;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.TelegyouLang;
import org.telegram.messenger.TelegyouExpressive;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;

/** Telegyou: ID и подробная статистика пользователя (из данных Telegram и памяти телефона). */
public class TelegyouUserInfoFragment extends TelegyouPage {

    private final long userId;
    private int total = -1, fromThem, fromMe, media, voice;
    private long firstDate, lastDate;

    public TelegyouUserInfoFragment(long userId) {
        this.userId = userId;
    }

    @Override
    protected String pageTitle() {
        return TelegyouLang.t("ID и статистика");
    }

    @Override
    public boolean onFragmentCreate() {
        final MessagesStorage st = MessagesStorage.getInstance(currentAccount);
        st.getStorageQueue().postRunnable(new Runnable() {
            @Override
            public void run() {
                int t = 0, them = 0, me = 0, md = 0, vc = 0;
                long first = 0, last = 0;
                try {
                    SQLiteCursor c = st.getDatabase().queryFinalized(
                            "SELECT COUNT(*), SUM(CASE WHEN out = 0 THEN 1 ELSE 0 END), MIN(date), MAX(date), SUM(CASE WHEN media != 0 THEN 1 ELSE 0 END) FROM messages_v2 WHERE uid = " + userId);
                    if (c.next()) {
                        t = c.intValue(0);
                        them = c.intValue(1);
                        first = c.longValue(2);
                        last = c.longValue(3);
                        md = c.intValue(4);
                    }
                    c.dispose();
                    me = t - them;
                } catch (Throwable ignored) {
                }
                final int ft = t, fth = them, fme = me, fmd = md, fvc = vc;
                final long ff = first, fl = last;
                AndroidUtilities.runOnUIThread(new Runnable() {
                    @Override
                    public void run() {
                        total = ft;
                        fromThem = fth;
                        fromMe = fme;
                        media = fmd;
                        voice = fvc;
                        firstDate = ff;
                        lastDate = fl;
                        if (list != null) {
                            rebuild();
                        }
                    }
                });
            }
        });
        return super.onFragmentCreate();
    }

    /** Примерная дата регистрации по ID (по открытым наблюдениям; это оценка). */
    public static String estimateRegistration(long id) {
        long[][] pts = {
                {0L, 2013, 8}, {100000000L, 2015, 1}, {300000000L, 2016, 9}, {500000000L, 2017, 12},
                {1000000000L, 2019, 10}, {1500000000L, 2020, 11}, {2000000000L, 2021, 6},
                {5000000000L, 2022, 1}, {6000000000L, 2023, 3}, {7000000000L, 2024, 3},
                {8000000000L, 2025, 2}, {9000000000L, 2026, 6}
        };
        for (int i = 1; i < pts.length; i++) {
            if (id <= pts[i][0]) {
                double k = (double) (id - pts[i - 1][0]) / (pts[i][0] - pts[i - 1][0]);
                double m0 = pts[i - 1][1] * 12 + pts[i - 1][2] - 1;
                double m1 = pts[i][1] * 12 + pts[i][2] - 1;
                int m = (int) Math.round(m0 + (m1 - m0) * k);
                return String.format("~ %02d.%d", m % 12 + 1, m / 12);
            }
        }
        return "~ 2026";
    }

    private void row(Context c, LinearLayout card, String title, String value, final String copy) {
        if (card.getChildCount() > 0) {
            card.addView(TelegyouUi.divider(c));
        }
        card.addView(TelegyouUi.arrowRow(c, title, value, new TelegyouUi.OnClick() {
            @Override
            public void run() {
                if (copy != null) {
                    AndroidUtilities.addToClipboard(copy);
                    try {
                        org.telegram.ui.Components.BulletinFactory.of(TelegyouUserInfoFragment.this).createCopyBulletin(TelegyouLang.t("Скопировано")).show();
                    } catch (Throwable ignored) {
                    }
                }
            }
        }));
    }

    private static String yes(boolean b) {
        return b ? TelegyouLang.t("да") : TelegyouLang.t("нет");
    }

    @Override
    protected void build(Context c, LinearLayout list) {
        MessagesController mc = MessagesController.getInstance(currentAccount);
        TLRPC.User u = mc.getUser(userId);
        TLRPC.UserFull full = mc.getUserFull(userId);

        String badge = BadgeManager.badgeOf(userId);
        LinearLayout hero = TelegyouUi.card(c);
        hero.setBackground(Theme.createRoundRectDrawable(TelegyouUi.dp(28), TelegyouExpressive.surfaceContainer()));
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        hero.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(22), TelegyouUi.dp(18), TelegyouUi.dp(22));
        String accountName = u != null ? UserObject.getUserName(u) : "";
        TextView avatar = TelegyouUi.text(c, accountName.isEmpty() ? "?" : accountName.substring(0, 1).toUpperCase(java.util.Locale.ROOT),
                28, Theme.getColor(Theme.key_windowBackgroundWhiteBlackText), true);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(Theme.createRoundRectDrawable(TelegyouUi.dp(38), TelegyouExpressive.primaryContainer()));
        hero.addView(avatar, new LinearLayout.LayoutParams(TelegyouUi.dp(76), TelegyouUi.dp(76)));
        TextView nm = TelegyouUi.text(c, accountName, 22,
                Theme.getColor(Theme.key_windowBackgroundWhiteBlackText), true);
        nm.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nameParams = TelegyouUi.matchWrap();
        nameParams.topMargin = TelegyouUi.dp(14);
        hero.addView(nm, nameParams);
        TextView badgePill = TelegyouUi.text(c,
                badge == null ? "Без бейджа" : BadgeManager.iconOf(badge) + " " + BadgeManager.labelOf(badge),
                13, Theme.getColor(Theme.key_windowBackgroundWhiteBlackText), true);
        badgePill.setGravity(Gravity.CENTER);
        badgePill.setPadding(TelegyouUi.dp(14), TelegyouUi.dp(7), TelegyouUi.dp(14), TelegyouUi.dp(7));
        badgePill.setBackground(Theme.createRoundRectDrawable(TelegyouUi.dp(20), TelegyouExpressive.primaryContainer()));
        LinearLayout.LayoutParams badgeParams = TelegyouUi.matchWrap();
        badgeParams.topMargin = TelegyouUi.dp(8);
        hero.addView(badgePill, badgeParams);
        String un = u != null ? UserObject.getPublicUsername(u) : null;
        if (un != null) {
            TextView ut = TelegyouUi.text(c, "@" + un, 14, Theme.getColor(Theme.key_windowBackgroundWhiteGrayText), false);
            ut.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams usernameParams = TelegyouUi.matchWrap();
            usernameParams.topMargin = TelegyouUi.dp(8);
            hero.addView(ut, usernameParams);
        }
        TextView idv = TelegyouUi.text(c, "ID " + userId, 13, Theme.getColor(Theme.key_windowBackgroundWhiteGrayText), false);
        idv.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams idParams = TelegyouUi.matchWrap();
        idParams.topMargin = TelegyouUi.dp(6);
        hero.addView(idv, idParams);
        list.addView(hero, TelegyouUi.matchWrap());

        list.addView(TelegyouUi.section(c, TelegyouLang.t("Аккаунт")));
        LinearLayout a = TelegyouUi.card(c);
        a.setBackground(Theme.createRoundRectDrawable(TelegyouUi.dp(24), TelegyouExpressive.surfaceContainer()));
        row(c, a, "ID", String.valueOf(userId), String.valueOf(userId));
        row(c, a, TelegyouLang.t("Регистрация (оценка по ID)"), estimateRegistration(userId), null);
        if (u != null) {
            if (u.photo != null && u.photo.dc_id != 0) {
                row(c, a, TelegyouLang.t("Дата-центр"), "DC " + u.photo.dc_id, null);
            }
            row(c, a, "Premium", yes(u.premium), null);
            row(c, a, TelegyouLang.t("Бот"), yes(u.bot), null);
            row(c, a, TelegyouLang.t("Подтверждён"), yes(u.verified), null);
            if (u.scam || u.fake) {
                row(c, a, TelegyouLang.t("Пометка"), u.scam ? "SCAM" : "FAKE", null);
            }
        }
        row(c, a, TelegyouLang.t("Бейдж Telegyou"), badge != null ? BadgeManager.labelOf(badge) : TelegyouLang.t("нет"), null);
        if (full != null) {
            row(c, a, TelegyouLang.t("Общие группы"), String.valueOf(full.common_chats_count), null);
        }
        list.addView(a, TelegyouUi.matchWrap());

        list.addView(TelegyouUi.section(c, TelegyouLang.t("Переписка (на этом телефоне)")));
        LinearLayout s = TelegyouUi.card(c);
        if (total < 0) {
            row(c, s, TelegyouLang.t("Считаю…"), "", null);
        } else {
            row(c, s, TelegyouLang.t("Всего сообщений"), String.valueOf(total), null);
            row(c, s, TelegyouLang.t("От него"), String.valueOf(fromThem), null);
            row(c, s, TelegyouLang.t("От вас"), String.valueOf(fromMe), null);
            row(c, s, TelegyouLang.t("С медиа"), String.valueOf(media), null);
            if (firstDate > 0) {
                row(c, s, TelegyouLang.t("Переписка началась"), LocaleController.formatDateTime(firstDate, true), null);
                row(c, s, TelegyouLang.t("Последнее сообщение"), LocaleController.formatDateTime(lastDate, true), null);
            }
        }
        list.addView(s, TelegyouUi.matchWrap());
        list.addView(TelegyouUi.note(c, TelegyouLang.t("Счётчики и дата начала переписки берутся из сообщений, уже загруженных на этот телефон. Если старых сообщений нет в истории на устройстве, дата может быть позднее реального начала. Дата регистрации — примерная оценка по номеру ID.")));
    }
}
