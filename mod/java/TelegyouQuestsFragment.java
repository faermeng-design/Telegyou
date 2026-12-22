package org.telegram.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.TelegyouExpressive;
import org.telegram.messenger.TelegyouLang;
import org.telegram.messenger.TelegyouQuests;
import org.telegram.messenger.TelegyouTheme;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.Theme;

import java.util.List;

/** Telegyou: квесты и инвентарь косметики в едином современном UI мода. */
public class TelegyouQuestsFragment extends TelegyouPage {

    private boolean refreshedOnOpen;
    private boolean testStatusRequested;
    private boolean ownerStatusRequested;
    private boolean isOwnerAdmin;
    private boolean testEligible;
    private int testTaps;
    private boolean testCompleted;

    private static class QuestProgress extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float fraction;
        private final int trackColor, fillColor;

        QuestProgress(Context context, float fraction, int trackColor, int fillColor) {
            super(context);
            this.fraction = Math.max(0f, Math.min(1f, fraction));
            this.trackColor = trackColor;
            this.fillColor = fillColor;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float radius = getHeight() / 2f;
            paint.setColor(trackColor);
            canvas.drawRoundRect(0, 0, getWidth(), getHeight(), radius, radius, paint);
            if (fraction > 0f) {
                float width = Math.min(getWidth(), Math.max(getHeight(), getWidth() * fraction));
                paint.setColor(fillColor);
                float left = getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? getWidth() - width : 0;
                canvas.drawRoundRect(left, 0, left + width, getHeight(), radius, radius, paint);
            }
        }
    }

    @Override
    protected String pageTitle() {
        return TelegyouLang.t("Квесты");
    }

    private void add(LinearLayout list, View v, int topDp) {
        LinearLayout.LayoutParams p = TelegyouUi.matchWrap();
        p.topMargin = TelegyouUi.dp(topDp);
        list.addView(v, p);
    }

    private long myId() {
        try {
            return UserConfig.getInstance(currentAccount).getClientUserId();
        } catch (Throwable t) {
            return 0;
        }
    }

    private boolean isActive(TelegyouQuests.Reward r, long uid) {
        TelegyouQuests.Reward ar = TelegyouQuests.activeReward(r.type, uid);
        return ar != null && (ar.id.equals(r.id) || ar.value.equals(r.id));
    }

    private void activate(TelegyouQuests.Reward r, long uid, boolean on) {
        if (on) {
            TelegyouQuests.setActiveValue(r.type, r.id);
            TelegyouQuests.publishActive(r.type, uid, r.id);
        } else if (isActive(r, uid)) {
            TelegyouQuests.setActiveValue(r.type, "");
            TelegyouQuests.publishActive(r.type, uid, "");
        }
    }

    private String typeLabel(int type) {
        switch (type) {
            case TelegyouQuests.TYPE_BADGE: return TelegyouLang.t("Бейдж");
            case TelegyouQuests.TYPE_COLOR: return TelegyouLang.t("Цвет ника");
            case TelegyouQuests.TYPE_BG:   return TelegyouLang.t("Фон профиля");
            case TelegyouQuests.TYPE_FX:   return TelegyouLang.t("Эффект");
            default: return TelegyouLang.t("Награда");
        }
    }

    @Override
    protected void build(Context c, LinearLayout list) {
        if (!testStatusRequested) {
            testStatusRequested = true;
            TelegyouTestQuest.call("status", (result, error) -> {
                if (result != null) {
                    testEligible = result.optBoolean("eligible", false);
                    testTaps = result.optInt("taps", 0);
                    testCompleted = result.optBoolean("completed", false);
                }
                if (fragmentView != null) rebuild();
            });
        }
        if (!refreshedOnOpen) {
            refreshedOnOpen = true;
            TelegyouQuests.refreshAsync(new Runnable() {
                @Override
                public void run() {
                    if (fragmentView != null) {
                        rebuild();
                    }
                }
            });
        }

        if (!ownerStatusRequested) {
            ownerStatusRequested = true;
            TelegyouTestQuest.call("admin_status", (result, error) -> {
                isOwnerAdmin = result != null && result.optBoolean("is_admin", false);
                if (isOwnerAdmin && fragmentView != null) rebuild();
            });
        }

        boolean m3 = TelegyouExpressive.design();
        boolean dark = Theme.isCurrentThemeDark();
        int accent = m3 ? TelegyouExpressive.m3Accent(dark) : TelegyouTheme.accent();
        int onAccent = m3 ? TelegyouExpressive.onM3Accent(dark) : TelegyouTheme.onAccent();
        int progressTrack = m3 ? TelegyouExpressive.surfaceContainerHigh(dark) : 0x22FFFFFF;

        List<TelegyouQuests.Quest> qs = TelegyouQuests.all();
        int doneCount = 0;
        for (TelegyouQuests.Quest q : qs) {
            if (TelegyouQuests.progress(q.id) >= q.target) {
                doneCount++;
            }
        }

        // Верхняя карточка сводки
        LinearLayout hero = TelegyouUi.card(c);
        hero.setPadding(TelegyouUi.dp(20), TelegyouUi.dp(18), TelegyouUi.dp(20), TelegyouUi.dp(18));
        hero.addView(TelegyouUi.text(c, TelegyouLang.t("Прогресс и награды"), 19, Color.WHITE, true));
        TextView sub = TelegyouUi.text(c,
                TelegyouLang.t("Выполнено: ") + doneCount + " / " + qs.size(),
                14, 0xB3FFFFFF, false);
        add(hero, sub, 6);

        TextView refreshBtn = TelegyouUi.textRaw(c, TelegyouLang.t("Обновить квесты"), 14, onAccent, true);
        refreshBtn.setGravity(Gravity.CENTER);
        refreshBtn.setPadding(TelegyouUi.dp(16), TelegyouUi.dp(10), TelegyouUi.dp(16), TelegyouUi.dp(10));
        refreshBtn.setBackground(TelegyouUi.accentGrad(20));
        refreshBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TelegyouUi.tick(v);
                TelegyouQuests.forceRefresh(new Runnable() {
                    @Override
                    public void run() {
                        if (fragmentView != null) {
                            rebuild();
                        }
                    }
                });
            }
        });
        TelegyouUi.press(refreshBtn);
        add(hero, refreshBtn, 12);
        list.addView(hero);

        // Стрики (огонёк у имени в чатах)
        LinearLayout st = TelegyouUi.card(c);
        st.addView(TelegyouUi.arrowRow(c, "\uD83D\uDD25 " + TelegyouLang.t("Мои стрики"), TelegyouLang.t("дни общения подряд"), new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouStreakListFragment());
            }
        }));
        add(list, st, 12);

        // Temporary account-linking entry point; the quest itself is shown only to server-linked accounts.
        LinearLayout testLinkCard = TelegyouUi.card(c);
        testLinkCard.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(14), TelegyouUi.dp(18), TelegyouUi.dp(14));
        testLinkCard.addView(TelegyouUi.text(c, TelegyouLang.t("Тестовый аккаунт"), 16, Color.WHITE, true));
        add(testLinkCard, TelegyouUi.text(c,
                TelegyouLang.t("Для привязки получи одноразовый код и передай его владельцу проекта в личном сообщении."),
                13, 0x99FFFFFF, false), 5);
        TextView linkButton = TelegyouUi.textRaw(c, TelegyouLang.t("Получить код привязки"), 14, onAccent, true);
        linkButton.setGravity(Gravity.CENTER);
        linkButton.setPadding(TelegyouUi.dp(14), TelegyouUi.dp(10), TelegyouUi.dp(14), TelegyouUi.dp(10));
        linkButton.setBackground(TelegyouUi.accentGrad(18));
        linkButton.setOnClickListener(v -> {
            TelegyouUi.tick(v);
            linkButton.setEnabled(false);
            TelegyouTestQuest.call("link_code", (result, error) -> {
                linkButton.setEnabled(true);
                String message = result == null ? TelegyouLang.t("Не удалось создать код. Проверь подключение и Supabase.") :
                        TelegyouLang.t("Передай этот код владельцу проекта только в личном сообщении. Код действует 20 минут.") +
                                "\n\n" + result.optString("code", "");
                new org.telegram.ui.ActionBar.AlertDialog.Builder(getParentActivity())
                        .setTitle(TelegyouLang.t("Код привязки"))
                        .setMessage(message)
                        .setPositiveButton(TelegyouLang.t("Готово"), null)
                        .show();
            });
        });
        add(testLinkCard, linkButton, 10);
        add(list, testLinkCard, 12);

        if (testEligible) {
            LinearLayout testCard = TelegyouUi.card(c);
            testCard.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(14), TelegyouUi.dp(18), TelegyouUi.dp(14));
            testCard.addView(TelegyouUi.text(c, TelegyouLang.t("Тестовый квест Telegyou"), 17, Color.WHITE, true));
            add(testCard, TelegyouUi.text(c,
                    testCompleted ? TelegyouLang.t("Готово! Бейдж добавлен в личный инвентарь.") :
                            TelegyouLang.t("Нажми на номер сборки три раза: ") + testTaps + " / 3",
                    13, 0xB3FFFFFF, false), 5);
            add(list, testCard, 12);
        }

        if (isOwnerAdmin) {
            LinearLayout adminCard = TelegyouUi.card(c);
            adminCard.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(14), TelegyouUi.dp(18), TelegyouUi.dp(14));
            adminCard.addView(TelegyouUi.text(c, TelegyouLang.t("Панель владельца"), 16, Color.WHITE, true));
            TextView adminButton = TelegyouUi.textRaw(c, TelegyouLang.t("Пользователи и выдача бейджей"), 14, onAccent, true);
            adminButton.setGravity(Gravity.CENTER);
            adminButton.setPadding(TelegyouUi.dp(14), TelegyouUi.dp(10), TelegyouUi.dp(14), TelegyouUi.dp(10));
            adminButton.setBackground(TelegyouUi.accentGrad(18));
            adminButton.setOnClickListener(v -> {
                TelegyouUi.tick(v);
                presentFragment(new TelegyouOwnerFragment());
            });
            add(adminCard, adminButton, 10);
            add(list, adminCard, 12);
        }

        // Список квестов
        list.addView(TelegyouUi.section(c, TelegyouLang.t("Квесты")));
        if (qs.isEmpty()) {
            list.addView(TelegyouUi.note(c, TelegyouLang.t("Квесты пока не загрузились. Нажми «Обновить квесты».")));
        } else {
            LinearLayout qCard = TelegyouUi.card(c);
            for (int i = 0; i < qs.size(); i++) {
                TelegyouQuests.Quest q = qs.get(i);
                if (i > 0) {
                    qCard.addView(TelegyouUi.divider(c));
                }
                int cur = Math.min(TelegyouQuests.progress(q.id), q.target);
                boolean done = cur >= q.target;
                TelegyouQuests.Reward rw = TelegyouQuests.reward(q.rewardId);
                String rwText = rw != null ? (rw.icon + " " + rw.label) : "";

                LinearLayout row = new LinearLayout(c);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(14), TelegyouUi.dp(18), TelegyouUi.dp(14));

                LinearLayout top = new LinearLayout(c);
                top.setOrientation(LinearLayout.HORIZONTAL);
                top.setGravity(Gravity.CENTER_VERTICAL);
                top.addView(TelegyouUi.text(c, (done ? "✓ " : "") + q.title, 16,
                        done ? accent : Color.WHITE, true),
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                top.addView(TelegyouUi.text(c, cur + " / " + q.target, 13, 0xCCFFFFFF, true));
                row.addView(top);

                TextView d = TelegyouUi.text(c, q.desc + (rwText.length() > 0 ? " • " + TelegyouLang.t("Награда: ") + rwText : ""),
                        13, 0x99FFFFFF, false);
                add(row, d, 4);

                float frac = q.target > 0 ? Math.min(1f, (float) cur / q.target) : 0f;
                View track = new QuestProgress(c, frac, progressTrack, accent);
                LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, TelegyouUi.dp(6));
                tp.topMargin = TelegyouUi.dp(8);
                row.addView(track, tp);

                qCard.addView(row);
            }
            list.addView(qCard);
        }
    }
}
