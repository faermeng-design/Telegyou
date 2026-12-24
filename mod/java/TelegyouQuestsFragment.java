package org.telegram.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ImageView;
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
    private boolean ownerStatusRequested;
    private boolean isOwnerAdmin;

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
        if (!TelegyouDataConsent.isPaired(c)) {
            TelegyouDataConsent.addGate(c, list, () -> { if (fragmentView != null) rebuild(); });
            return;
        }
        TelegyouDataConsent.addSettings(c, list);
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
        int progressTrack = m3 ? TelegyouExpressive.surfaceContainerHigh(dark) : Theme.getColor(Theme.key_windowBackgroundGray);
        int surface = m3 ? TelegyouExpressive.surfaceContainer(dark) : Theme.getColor(Theme.key_windowBackgroundWhite);
        int ink = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);

        List<TelegyouQuests.Quest> qs = TelegyouQuests.all();
        int doneCount = 0;
        for (TelegyouQuests.Quest q : qs) {
            if (TelegyouQuests.progress(q.id) >= q.target) {
                doneCount++;
            }
        }

        if (isOwnerAdmin) {
            LinearLayout adminCard = TelegyouUi.card(c);
            adminCard.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(14), TelegyouUi.dp(18), TelegyouUi.dp(14));
            adminCard.addView(TelegyouUi.text(c, TelegyouLang.t("Панель владельца"), 16, ink, true));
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

        // Верхняя карточка сводки
        LinearLayout hero = TelegyouUi.card(c);
        hero.setBackground(Theme.createRoundRectDrawable(TelegyouUi.dp(26), surface));
        hero.setPadding(TelegyouUi.dp(20), TelegyouUi.dp(18), TelegyouUi.dp(20), TelegyouUi.dp(18));
        hero.addView(TelegyouUi.text(c, TelegyouLang.t("Прогресс и награды"), 19, Theme.getColor(Theme.key_windowBackgroundWhiteBlackText), true));
        TextView sub = TelegyouUi.text(c,
                TelegyouLang.t("Выполнено: ") + doneCount + " / " + qs.size(),
                14, Theme.getColor(Theme.key_windowBackgroundWhiteGrayText), false);
        add(hero, sub, 6);
        View overall = new QuestProgress(c, qs.isEmpty() ? 0f : (float) doneCount / qs.size(), progressTrack, accent);
        LinearLayout.LayoutParams overallParams = new LinearLayout.LayoutParams(-1, TelegyouUi.dp(8));
        overallParams.topMargin = TelegyouUi.dp(12);
        hero.addView(overall, overallParams);

        TextView refreshBtn = TelegyouUi.textRaw(c, TelegyouLang.t("Обновить квесты"), 14, ink, true);
        refreshBtn.setGravity(Gravity.CENTER);
        refreshBtn.setPadding(TelegyouUi.dp(16), TelegyouUi.dp(10), TelegyouUi.dp(16), TelegyouUi.dp(10));
        refreshBtn.setBackground(Theme.createRoundRectDrawable(TelegyouUi.dp(999), m3 ? TelegyouExpressive.primaryContainer(dark) : progressTrack));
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

        // Список квестов
        list.addView(TelegyouUi.section(c, TelegyouLang.t("Квесты")));
        if (qs.isEmpty()) {
            list.addView(TelegyouUi.note(c, TelegyouLang.t("Квесты пока не загрузились. Нажми «Обновить квесты».")));
        } else {
            LinearLayout qCard = new LinearLayout(c);
            qCard.setOrientation(LinearLayout.VERTICAL);
            for (int i = 0; i < qs.size(); i++) {
                TelegyouQuests.Quest q = qs.get(i);
                
                int cur = Math.min(TelegyouQuests.progress(q.id), q.target);
                boolean done = cur >= q.target;
                TelegyouQuests.Reward rw = TelegyouQuests.reward(q.rewardId);
                String rwText = rw != null ? rw.label : "";

                LinearLayout row = new LinearLayout(c);
                row.setOrientation(LinearLayout.VERTICAL);
                android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
                shape.setColor(surface);
                float outer = TelegyouUi.dp(24), inner = TelegyouUi.dp(10);
                float topRadius = i == 0 ? outer : inner;
                float bottomRadius = i == qs.size() - 1 ? outer : inner;
                shape.setCornerRadii(new float[]{topRadius, topRadius, topRadius, topRadius, bottomRadius, bottomRadius, bottomRadius, bottomRadius});
                row.setBackground(shape);
                row.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(14), TelegyouUi.dp(18), TelegyouUi.dp(14));

                LinearLayout top = new LinearLayout(c);
                top.setOrientation(LinearLayout.HORIZONTAL);
                top.setGravity(Gravity.CENTER_VERTICAL);
                top.addView(TelegyouUi.text(c, (done ? "✓ " : "") + q.title, 16,
                        done ? accent : Theme.getColor(Theme.key_windowBackgroundWhiteBlackText), true),
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                top.addView(TelegyouUi.text(c, cur + " / " + q.target, 13, Theme.getColor(Theme.key_windowBackgroundWhiteGrayText), true));
                if (rw != null) {
                    if (rw.iconUrl != null && rw.iconUrl.startsWith("https://")) {
                        ImageView rewardIcon = new ImageView(c);
                        rewardIcon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                        rewardIcon.setContentDescription(TelegyouLang.t("Награда: ") + rw.label);
                        LinearLayout.LayoutParams rewardIconParams = new LinearLayout.LayoutParams(TelegyouUi.dp(32), TelegyouUi.dp(32));
                        rewardIconParams.leftMargin = TelegyouUi.dp(8);
                        rewardIconParams.rightMargin = TelegyouUi.dp(8);
                        top.addView(rewardIcon, rewardIconParams);
                        TelegyouBadgeImage.load(c, rw.id, rw.iconUrl, rewardIcon, TelegyouUi.dp(128));
                    } else {
                        TextView rewardEmoji = TelegyouUi.text(c, rw.icon, 21, Color.WHITE, false);
                        LinearLayout.LayoutParams rewardEmojiParams = new LinearLayout.LayoutParams(TelegyouUi.dp(32), TelegyouUi.dp(32));
                        rewardEmojiParams.leftMargin = TelegyouUi.dp(8);
                        top.addView(rewardEmoji, rewardEmojiParams);
                    }
                }
                row.addView(top);

                TextView d = TelegyouUi.text(c, q.desc + (rwText.length() > 0 ? " • " + TelegyouLang.t("Награда: ") + rwText : ""),
                        13, Theme.getColor(Theme.key_windowBackgroundWhiteGrayText), false);
                add(row, d, 4);

                float frac = q.target > 0 ? Math.min(1f, (float) cur / q.target) : 0f;
                View track = new QuestProgress(c, frac, progressTrack, accent);
                LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, TelegyouUi.dp(6));
                tp.topMargin = TelegyouUi.dp(8);
                row.addView(track, tp);

                LinearLayout.LayoutParams rowParams = TelegyouUi.matchWrap();
                rowParams.topMargin = i == 0 ? 0 : TelegyouUi.dp(3);
                qCard.addView(row, rowParams);
            }
            list.addView(qCard);
        }
    }
}
