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

    private void shortcut(Context c, LinearLayout list, String title, String symbol,
                          boolean first, Runnable open) {
        LinearLayout item = new LinearLayout(c);
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setBackground(TelegyouPalette.card(first, !first, false));
        item.setPadding(TelegyouUi.dp(16), TelegyouUi.dp(12), TelegyouUi.dp(16), TelegyouUi.dp(12));
        TextView icon = TelegyouUi.textRaw(c, symbol, 20, TelegyouPalette.onTonal(), true);
        icon.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(Theme.createRoundRectDrawable(TelegyouUi.dp(13), TelegyouPalette.tonal()));
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        item.addView(icon, new LinearLayout.LayoutParams(TelegyouUi.dp(38), TelegyouUi.dp(38)));
        TextView label = TelegyouUi.textRaw(c, title, 15, TelegyouPalette.ink(), true);
        label.setPadding(TelegyouUi.dp(12), 0, TelegyouUi.dp(8), 0);
        item.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
        item.addView(TelegyouUi.textRaw(c, "›", 23, TelegyouPalette.muted(), false));
        item.setOnClickListener(v -> { TelegyouUi.tick(v); open.run(); });
        TelegyouUi.press(item);
        add(list, item, first ? 14 : 3);
    }

    private boolean ownerStatusRequested;
    private boolean isOwnerAdmin;

    private static class QuestProgress extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float fraction;
        private float reveal = 1f;
        private final int trackColor, fillColor;

        QuestProgress(Context context, float fraction, int trackColor, int fillColor) {
            super(context);
            this.fraction = Math.max(0f, Math.min(1f, fraction));
            this.trackColor = trackColor;
            this.fillColor = fillColor;
            if (TelegyouExpressive.design() && fraction > 0f) {
                android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(0f, 1f);
                a.setDuration(520);
                a.setInterpolator(new android.view.animation.PathInterpolator(.22f, 1f, .36f, 1f));
                a.addUpdateListener(v -> { reveal = (float) v.getAnimatedValue(); invalidate(); });
                a.start();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float radius = getHeight() / 2f;
            paint.setColor(trackColor);
            canvas.drawRoundRect(0, 0, getWidth(), getHeight(), radius, radius, paint);
            if (fraction > 0f && reveal > 0f) {
                float width = Math.min(getWidth(), Math.max(getHeight(), getWidth() * fraction * reveal));
                paint.setColor(fillColor);
                float left = getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? getWidth() - width : 0;
                canvas.drawRoundRect(left, 0, left + width, getHeight(), radius, radius, paint);
            }
        }
    }

    @Override
    protected String pageTitle() {
        return TelegyouExpressive.design() ? null : TelegyouLang.t("Квесты");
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
        boolean m3 = TelegyouExpressive.design();
        if (m3) {
            root.setBackgroundColor(TelegyouPalette.background());
            bg.setVisibility(View.GONE);
            list.setPadding(TelegyouUi.dp(16), TelegyouUi.dp(8), TelegyouUi.dp(16), TelegyouUi.dp(28));
            TextView title = TelegyouUi.textRaw(c, TelegyouLang.t("Квесты"), 28, TelegyouPalette.ink(), true);
            title.setLetterSpacing(-0.025f);
            title.setPadding(0, 0, 0, TelegyouUi.dp(14));
            list.addView(title);
        } else {
            bg.setVisibility(View.VISIBLE);
            root.setBackgroundColor(Color.TRANSPARENT);
        }
        if (!TelegyouDataConsent.isPaired(c)) {
            TelegyouDataConsent.addGate(c, list, () -> { if (fragmentView != null) rebuild(); });
            return;
        }
        if (!refreshedOnOpen) {
            refreshedOnOpen = true;
            TelegyouQuests.reportWelcome();
            TelegyouPersonalGoal.refresh(currentAccount, () -> {
                if (fragmentView != null) rebuild();
            });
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

        int accent = m3 ? TelegyouPalette.primary() : TelegyouTheme.accent();
        int onAccent = m3 ? TelegyouPalette.onPrimary() : TelegyouTheme.onAccent();
        int progressTrack = m3 ? TelegyouPalette.track() : Theme.getColor(Theme.key_windowBackgroundGray);
        int surface = m3 ? TelegyouPalette.surface() : Theme.getColor(Theme.key_windowBackgroundWhite);
        int ink = m3 ? TelegyouPalette.ink() : Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);

        List<TelegyouQuests.Quest> qs = new java.util.ArrayList<>(TelegyouQuests.all());
        org.json.JSONObject goal = TelegyouPersonalGoal.snapshot(currentAccount);
        TelegyouQuests.Quest personal = null;
        TelegyouQuests.Reward personalReward = null;
        int personalProgress = 0;
        if (goal != null) {
            personal = new TelegyouQuests.Quest();
            personal.id = personal.rewardId = TelegyouPersonalGoal.KEY;
            personal.title = TelegyouLang.t(goal.optString("title"));
            personal.desc = TelegyouLang.t(goal.optString("description")) + "\n" + TelegyouLang.t("Засчитывается одно сообщение в секунду.");
            personal.target = goal.optInt("target");
            personalProgress = goal.optInt("progress");
            personalReward = new TelegyouQuests.Reward();
            personalReward.id = personalReward.value = personal.id;
            personalReward.label = "1M";
            personalReward.iconUrl = TelegyouEdgeClient.edgeBaseUrl() + "/static/badges/million_messages.png";
            qs.add(0, personal);
        }
        int doneCount = 0;
        for (TelegyouQuests.Quest q : qs) {
            if ((q == personal ? personalProgress : TelegyouQuests.progress(q.id)) >= q.target) {
                doneCount++;
            }
        }

        LinearLayout owner = null;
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
            if (m3) {
                adminCard.setBackground(TelegyouPalette.card(true, true, false));
                adminButton.setBackground(Theme.createRoundRectDrawable(TelegyouUi.dp(22), accent));
            }
            if (m3) owner = adminCard;
            else add(list, adminCard, 12);
        }

        // Верхняя карточка сводки
        LinearLayout hero = TelegyouUi.card(c);
        hero.setBackground(Theme.createRoundRectDrawable(TelegyouUi.dp(26), surface));
        hero.setPadding(TelegyouUi.dp(20), TelegyouUi.dp(18), TelegyouUi.dp(20), TelegyouUi.dp(18));
        if (m3) {
            hero.setBackground(TelegyouPalette.card(true, true, false));
            hero.setLayoutParams(TelegyouUi.matchWrap());
            LinearLayout summary = new LinearLayout(c);
            summary.setGravity(Gravity.CENTER_VERTICAL);
            summary.addView(TelegyouUi.textRaw(c, TelegyouLang.t("Прогресс и награды"), 16, ink, true),
                    new LinearLayout.LayoutParams(0, -2, 1f));
            TextView ratio = TelegyouUi.textRaw(c, doneCount + " / " + qs.size(), 12, ink, true);
            TelegyouPalette.pill(ratio, !qs.isEmpty() && doneCount == qs.size());
            summary.addView(ratio);
            hero.addView(summary);
        } else {
            hero.addView(TelegyouUi.text(c, TelegyouLang.t("Прогресс и награды"), 19, Theme.getColor(Theme.key_windowBackgroundWhiteBlackText), true));
            TextView sub = TelegyouUi.text(c,
                    TelegyouLang.t("Выполнено: ") + doneCount + " / " + qs.size(),
                    14, Theme.getColor(Theme.key_windowBackgroundWhiteGrayText), false);
            add(hero, sub, 6);
        }
        View overall = new QuestProgress(c, qs.isEmpty() ? 0f : (float) doneCount / qs.size(), progressTrack, accent);
        LinearLayout.LayoutParams overallParams = new LinearLayout.LayoutParams(-1, TelegyouUi.dp(8));
        overallParams.topMargin = TelegyouUi.dp(12);
        hero.addView(overall, overallParams);

        TextView refreshBtn = TelegyouUi.textRaw(c, TelegyouLang.t("Обновить квесты"), 14, ink, true);
        refreshBtn.setGravity(Gravity.CENTER);
        refreshBtn.setPadding(TelegyouUi.dp(16), TelegyouUi.dp(10), TelegyouUi.dp(16), TelegyouUi.dp(10));
        refreshBtn.setBackground(Theme.createRoundRectDrawable(TelegyouUi.dp(999), m3 ? TelegyouPalette.tonal() : progressTrack));
        if (m3) {
            TelegyouPalette.pill(refreshBtn, false);
            refreshBtn.setMinHeight(TelegyouUi.dp(44));
        }
        refreshBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TelegyouUi.tick(v);
                TelegyouPersonalGoal.refresh(currentAccount, () -> {
                    if (fragmentView != null) rebuild();
                });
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
        if (m3) {
            list.addView(hero);
            if (owner != null) add(list, owner, 12);
            shortcut(c, list, TelegyouLang.t("Мой инвентарь"), "◇", true,
                    () -> presentFragment(new TelegyouInventoryFragment()));
            shortcut(c, list, TelegyouLang.t("Стрики"), "✈", false,
                    () -> presentFragment(new TelegyouStreakListFragment()));
        } else list.addView(hero);

        // Список квестов
        if (m3) {
            TextView section = TelegyouUi.textRaw(c, TelegyouLang.t("Задания"), 12, TelegyouPalette.muted(), true);
            section.setAllCaps(true);
            section.setLetterSpacing(0.04f);
            section.setPadding(TelegyouUi.dp(4), TelegyouUi.dp(16), 0, TelegyouUi.dp(8));
            list.addView(section);
        } else list.addView(TelegyouUi.section(c, TelegyouLang.t("Квесты")));
        if (qs.isEmpty()) {
            list.addView(TelegyouUi.note(c, TelegyouLang.t("Квесты пока не загрузились. Нажми «Обновить квесты».")));
        } else {
            LinearLayout qCard = new LinearLayout(c);
            qCard.setOrientation(LinearLayout.VERTICAL);
            for (int i = 0; i < qs.size(); i++) {
                TelegyouQuests.Quest q = qs.get(i);
                
                int cur = q == personal ? personalProgress : Math.min(TelegyouQuests.progress(q.id), q.target);
                boolean done = cur >= q.target;
                TelegyouQuests.Reward rw = q == personal ? personalReward : TelegyouQuests.reward(q.rewardId);
                boolean nickReward = q.rewardId != null && q.rewardId.startsWith("nick:");
                String rwText = rw != null ? (nickReward ? "Дизайн ника · " : "") + rw.label : "";

                LinearLayout row = new LinearLayout(c);
                row.setOrientation(LinearLayout.VERTICAL);
                android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
                shape.setColor(surface);
                if (m3) shape.setStroke(TelegyouUi.dp(1), TelegyouPalette.outline());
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
                        done ? accent : ink, true),
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView amount = TelegyouUi.text(c, cur + " / " + q.target, 13, Theme.getColor(Theme.key_windowBackgroundWhiteGrayText), true);
                if (m3) TelegyouPalette.pill(amount, done);
                if (q != personal) top.addView(amount);
                else {
                    java.text.NumberFormat format = java.text.NumberFormat.getIntegerInstance();
                    amount.setText(format.format(cur) + " / " + format.format(q.target));
                }
                if (rw != null) {
                    if (nickReward) {
                        top.addView(TelegyouNick.reward(c,q.rewardId,done),new LinearLayout.LayoutParams(TelegyouUi.dp(54),TelegyouUi.dp(36)));
                    } else if ((rw.iconUrl != null && rw.iconUrl.startsWith("https://")) || TelegyouBadgeImage.bundled(rw.id) != 0) {
                        ImageView rewardIcon = new ImageView(c);
                        rewardIcon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                        rewardIcon.setContentDescription(TelegyouLang.t("Награда: ") + rw.label);
                        LinearLayout.LayoutParams rewardIconParams = new LinearLayout.LayoutParams(TelegyouUi.dp(32), TelegyouUi.dp(32));
                        rewardIconParams.leftMargin = TelegyouUi.dp(8);
                        rewardIconParams.rightMargin = TelegyouUi.dp(8);
                        top.addView(rewardIcon, rewardIconParams);
                        if (q == personal) {
                            rewardIcon.setOnClickListener(v -> TelegyouBadge3DDialog.open(
                                    getParentActivity(), TelegyouQuestsFragment.this, TelegyouPersonalGoal.KEY,
                                    -1L, "1M", "За 1 миллион отправленных сообщений", null));
                        }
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
                if (m3) d.setTextColor(TelegyouPalette.muted());
                add(row, d, 4);
                if (q == personal) {
                    LinearLayout.LayoutParams countParams = new LinearLayout.LayoutParams(-2, -2);
                    countParams.topMargin = TelegyouUi.dp(10);
                    row.addView(amount, countParams);
                }

                float frac = q.target > 0 ? Math.min(1f, (float) cur / q.target) : 0f;
                View track = new QuestProgress(c, frac, progressTrack, accent);
                LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, TelegyouUi.dp(6));
                tp.topMargin = TelegyouUi.dp(8);
                row.addView(track, tp);
                if (nickReward && done) {
                    TextView open=TelegyouUi.textRaw(c,"Открыть во вкладке «Ник»",15,TelegyouPalette.onTonal(),true);
                    open.setBackground(Theme.createRoundRectDrawable(TelegyouUi.dp(24),TelegyouPalette.tonal()));
                    open.setGravity(Gravity.CENTER);
                    open.setMinHeight(TelegyouUi.dp(48));
                    open.setOnClickListener(v -> presentFragment(TelegyouInventoryFragment.nickTab()));
                    add(row,open,10);
                }

                LinearLayout.LayoutParams rowParams = TelegyouUi.matchWrap();
                rowParams.topMargin = i == 0 ? 0 : TelegyouUi.dp(3);
                qCard.addView(row, rowParams);
            }
            list.addView(qCard);
        }
    }
}
