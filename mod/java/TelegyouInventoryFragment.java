package org.telegram.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.TelegyouExpressive;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

/** Личный инвентарь текущего аккаунта. */
public final class TelegyouInventoryFragment extends BaseFragment {
    private LinearLayout content;
    private TelegyouNickInventory nick;
    private TextView status;
    private LinearLayout badgeList;
    private TelegyouPins.Editor pins;
    private boolean saving;
    private long activeBadgeId = -1;
    private boolean destroyed;
    private boolean startOnNick;
    private boolean badgesLoaded, loading, reconnect;
    private int generation;
    private String owner;

    static TelegyouInventoryFragment nickTab() {
        TelegyouInventoryFragment page = new TelegyouInventoryFragment();
        page.startOnNick = true;
        return page;
    }

    @Override
    public View createView(Context context) {
        boolean expressive = TelegyouExpressive.design();
        actionBar.setTitle(expressive ? "" : "Мой инвентарь");
        actionBar.setBackButtonImage(org.telegram.messenger.R.drawable.ic_ab_back);
        actionBar.setActionBarMenuOnItemClick(new org.telegram.ui.ActionBar.ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) { if (id == -1) finishFragment(); }
        });
        if (expressive) {
            actionBar.setBackgroundColor(TelegyouPalette.background());
            actionBar.setItemsColor(TelegyouPalette.ink(), false);
        }
        if (!TelegyouDataConsent.isPaired(context)) {
            ScrollView gateScroll = new ScrollView(context);
            gateScroll.setFillViewport(true);
            LinearLayout gateContent = new LinearLayout(context);
            gateContent.setOrientation(LinearLayout.VERTICAL);
            gateContent.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(28));
            gateScroll.addView(gateContent, new ScrollView.LayoutParams(-1, -2));
            addHeading(context, gateScroll, gateContent);
            addEditor(context,gateContent);
            android.widget.Switch effects = new android.widget.Switch(context);
            effects.setText("Показывать чужие дизайны ников");
            effects.setTextColor(TelegyouPalette.ink());
            effects.setMinHeight(AndroidUtilities.dp(52));
            effects.setChecked(TelegyouNick.enabled());
            effects.setOnCheckedChangeListener((button,checked) -> TelegyouNick.enable(checked));
            gateContent.addView(effects);
            TelegyouDataConsent.addGate(context, gateContent, () -> {
                View oldView = fragmentView;
                View nextView = createInventoryView(context);
                if (oldView != null && oldView.getParent() instanceof android.view.ViewGroup) {
                    android.view.ViewGroup parent = (android.view.ViewGroup) oldView.getParent();
                    int index = parent.indexOfChild(oldView);
                    android.view.ViewGroup.LayoutParams params = oldView.getLayoutParams();
                    parent.removeView(oldView);
                    parent.addView(nextView, Math.max(0, index), params);
                }
            });
            fragmentView = gateScroll;
            return gateScroll;
        }
        return createInventoryView(context);
    }

    private static void addHeading(Context context, ScrollView scroll, LinearLayout list) {
        if (!TelegyouExpressive.design()) return;
        scroll.setBackgroundColor(TelegyouPalette.background());
        TextView heading = TelegyouUi.textRaw(context, "Мой инвентарь", 28, TelegyouPalette.ink(), true);
        heading.setLetterSpacing(-0.025f);
        heading.setPadding(0, 0, 0, AndroidUtilities.dp(14));
        list.addView(heading);
    }

    private void addEditor(Context context, LinearLayout list) {
        TextView edit=TelegyouUi.textRaw(context,"Редактор профиля",16,TelegyouPalette.onPrimary(),true);
        edit.setGravity(Gravity.CENTER);
        edit.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(24),TelegyouPalette.primary()));
        edit.setOnClickListener(v -> TelegyouProfileEditor.open(this));
        LinearLayout.LayoutParams editParams=new LinearLayout.LayoutParams(-1,AndroidUtilities.dp(48));
        editParams.bottomMargin=AndroidUtilities.dp(10);
        list.addView(edit,editParams);
    }

    private View createInventoryView(Context context) {
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(AndroidUtilities.dp(16),AndroidUtilities.dp(10),AndroidUtilities.dp(16),AndroidUtilities.dp(12));
        root.setBackgroundColor(TelegyouPalette.background());
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        addHeading(context, scroll, root);

        addEditor(context,root);
        LinearLayout tabs = new LinearLayout(context);
        tabs.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        TelegyouNickInventory.Tab badges = new TelegyouNickInventory.Tab(context,"Бейджи",true);
        TelegyouNickInventory.Tab names = new TelegyouNickInventory.Tab(context,"Ник",false);
        tabs.addView(badges,new LinearLayout.LayoutParams(0,-1,1));
        tabs.addView(names,new LinearLayout.LayoutParams(0,-1,1));
        root.addView(tabs,new LinearLayout.LayoutParams(-1,AndroidUtilities.dp(50)));
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        if (nick!=null) nick.dispose();
        nick=new TelegyouNickInventory(context,this);
        nick.setVisibility(View.GONE);
        root.addView(nick,new LinearLayout.LayoutParams(-1,0,1));
        View.OnClickListener switchTab = v -> {
            boolean showNick=v==names;
            badges.activate(!showNick);
            names.activate(showNick);
            scroll.setVisibility(showNick ? View.GONE : View.VISIBLE);
            nick.setVisibility(showNick ? View.VISIBLE : View.GONE);
            startOnNick=showNick;
            if (showNick) nick.refresh();
            else {
                AndroidUtilities.hideKeyboard(nick);
                if (!badgesLoaded && !reconnect && !saving) load();
            }
        };
        badges.setOnClickListener(switchTab);
        names.setOnClickListener(switchTab);
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0,AndroidUtilities.dp(12),0,AndroidUtilities.dp(24));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        TextView intro = text(context, "Только ваши полученные награды. Бейджи добавляются после подтверждения владельцем или сервером.", 15, Theme.key_windowBackgroundWhiteBlackText);
        intro.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(16));
        intro.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(24), tonal()));
        if (TelegyouExpressive.design()) {
            intro.setText("Здесь собраны твои награды. Выбери один бейдж для профиля или нажми на него, чтобы узнать подробности.");
            intro.setTextSize(14);
            intro.setTextColor(TelegyouPalette.onTonal());
            intro.setLineSpacing(AndroidUtilities.dp(2), 1f);
        }
        content.addView(intro, new LinearLayout.LayoutParams(-1, -2));
        generation++;
        loading = saving = reconnect = false;
        owner = TelegyouAccountSession.accountId(currentAccount);
        pins = new TelegyouPins.Editor(context, currentAccount, this::retry);
        LinearLayout.LayoutParams pinParams = new LinearLayout.LayoutParams(-1, -2);
        pinParams.topMargin = AndroidUtilities.dp(12);
        content.addView(pins, pinParams);
        status = text(context, "Загружаю инвентарь…", 14, Theme.key_windowBackgroundWhiteGrayText);
        status.setPadding(AndroidUtilities.dp(4), AndroidUtilities.dp(14), AndroidUtilities.dp(4), AndroidUtilities.dp(8));
        content.addView(status, new LinearLayout.LayoutParams(-1, -2));
        badgeList = new LinearLayout(context);
        badgeList.setOrientation(LinearLayout.VERTICAL);
        content.addView(badgeList, new LinearLayout.LayoutParams(-1, -2));
        fragmentView = root;
        badgesLoaded=false;
        if (startOnNick) names.performClick();
        else load();
        return root;
    }

    private static int tonal() { return TelegyouExpressive.design() ? TelegyouPalette.tonal() : Theme.getColor(Theme.key_windowBackgroundGray); }
    private static int surface() { return TelegyouExpressive.design() ? TelegyouPalette.surface() : Theme.getColor(Theme.key_windowBackgroundWhite); }
    private static int surfaceHigh() { return TelegyouExpressive.design() ? TelegyouPalette.high() : Theme.getColor(Theme.key_windowBackgroundGray); }

    private static TextView text(Context c, String value, int size, int colorKey) {
        TextView t = new TextView(c);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(TelegyouExpressive.design()
                ? (colorKey == Theme.key_windowBackgroundWhiteGrayText ? TelegyouPalette.muted() : TelegyouPalette.ink())
                : Theme.getColor(colorKey));
        return t;
    }

    private boolean active(int request) {
        return !destroyed && generation == request && getParentActivity() != null
                && owner.equals(TelegyouAccountSession.currentAccountId());
    }

    private void retry() {
        if (!active(generation) || saving) return;
        if (reconnect) {
            TelegyouDataConsent.openFromSettings(getParentActivity());
            return;
        }
        pins.retryRead();
        load();
    }

    private void showFailure(Throwable error) {
        loading = saving = badgesLoaded = false;
        int http = error instanceof TelegyouBannerFragment.ServiceError
                ? ((TelegyouBannerFragment.ServiceError) error).status : 0;
        reconnect = http == 401 || error instanceof TelegyouSessionStore.PairingRequired
                || error instanceof java.security.GeneralSecurityException
                || "Pairing required".equals(error.getMessage()) || "Invalid session".equals(error.getMessage());
        if (reconnect) status.setText("Сессия недействительна. Нажмите, чтобы подключить аккаунт заново.");
        else if (http == 429) status.setText("Слишком много запросов. Подождите и нажмите для повтора.");
        else if (http > 0 || error instanceof org.json.JSONException)
            status.setText("Не удалось получить данные сервера. Нажмите для повтора.");
        else status.setText("Проверьте соединение и нажмите для повтора.");
        if (http > 0) status.append(" (HTTP " + http + ")");
        status.setOnClickListener(v -> retry());
        status.setClickable(true);
    }

    private void load() {
        if (loading || destroyed) return;
        loading = true;
        final int requestId = generation;
        status.setOnClickListener(null);
        status.setClickable(false);
        status.setText("Загружаю инвентарь…");
        new Thread(() -> {
            try {
                Context context = org.telegram.messenger.ApplicationLoader.applicationContext;
                String token = TelegyouBannerFragment.anonymousAccessToken(context);
                byte[] query = new JSONObject().put("action", "inventory_badges").toString().getBytes("UTF-8");
                HttpURLConnection connection = TelegyouBannerFragment.request(
                        "/functions/v1/test-quest", "POST", token, "application/json", query);
                JSONObject inventory = new JSONObject(TelegyouBannerFragment.read(connection));
                JSONArray rows = inventory.getJSONArray("badges");
                long selectedId = inventory.optLong("active_badge_id", -1);
                AndroidUtilities.runOnUIThread(() -> {
                    if (!active(requestId) || content == null) return;
                    loading = reconnect = false;
                    badgesLoaded = true;
                    pins.resetButtons();
                    badgeList.removeAllViews();
                    saving = false;
                    activeBadgeId = selectedId;
                    nick.setBadge(null);
                    if (rows.length() == 0) {
                        status.setText("Инвентарь пока пуст. Награды появятся здесь после выдачи.");
                        return;
                    }
                    status.setText("Получено бейджей: " + rows.length());
                    for (int i = 0; i < rows.length(); i++) addBadge(rows.optJSONObject(i));
                    if (TelegyouExpressive.design()) {
                        int n = badgeList.getChildCount();
                        for (int i = 0; i < n; i++) {
                            View item = badgeList.getChildAt(i);
                            item.setBackground(TelegyouPalette.card(i == 0, i == n - 1, item.isActivated()));
                        }
                    }
                });
            } catch (Exception e) {
                AndroidUtilities.runOnUIThread(() -> {
                    if (active(requestId)) showFailure(e);
                });
            }
        }, "telegyou-inventory-load").start();
    }

    private void addBadge(JSONObject row) {
        if (row == null || content == null) return;
        JSONObject badge = row.optJSONObject("badges");
        if (badge == null) return;
        long badgeId = badge.optLong("id", row.optLong("badge_id", -1));
        if (badgeId <= 0) return;
        boolean equipped = activeBadgeId == badgeId;
        if (equipped) nick.setBadge(badge);
        LinearLayout card = new LinearLayout(getParentActivity());
        card.setOrientation(LinearLayout.HORIZONTAL);
        boolean expressive = TelegyouExpressive.design();
        card.setActivated(equipped);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(14));
        card.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(26), surface()));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = expressive ? (badgeList.getChildCount() == 0 ? 0 : AndroidUtilities.dp(3)) : AndroidUtilities.dp(10);
        badgeList.addView(card, lp);

        FrameLayout iconHolder = new FrameLayout(getParentActivity());
        if (TelegyouExpressive.design()) {
            iconHolder.setBackground(new android.graphics.drawable.Drawable() {
                private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                private final android.graphics.Path shape = new android.graphics.Path();
                @Override protected void onBoundsChange(android.graphics.Rect bounds) {
                    shape.reset();
                    float cx = bounds.exactCenterX(), cy = bounds.exactCenterY();
                    float radius = Math.min(bounds.width(), bounds.height()) * 0.48f;
                    for (int i = 0; i <= 144; i++) {
                        double angle = i * Math.PI * 2 / 144;
                        double rr = radius * (0.94 + 0.06 * Math.cos(12 * angle));
                        float x = cx + (float)(rr * Math.cos(angle)), y = cy + (float)(rr * Math.sin(angle));
                        if (i == 0) shape.moveTo(x, y); else shape.lineTo(x, y);
                    }
                    shape.close();
                }
                @Override public void draw(android.graphics.Canvas canvas) {
                    paint.setColor(equipped ? TelegyouPalette.sage() : tonal());
                    canvas.drawPath(shape, paint);
                }
                @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
                @Override public void setColorFilter(android.graphics.ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
                @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
            });
        } else {
            iconHolder.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(22), tonal()));
        }
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(AndroidUtilities.dp(58), AndroidUtilities.dp(58));
        ip.rightMargin = AndroidUtilities.dp(14);
        card.addView(iconHolder, ip);
        TextView fallback = text(getParentActivity(), badge.optString("icon_emoji", "🏅"), 24, Theme.key_windowBackgroundWhiteBlackText);
        fallback.setGravity(Gravity.CENTER);
        iconHolder.addView(fallback, new FrameLayout.LayoutParams(-1, -1));
        ImageView icon = new ImageView(getParentActivity());
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        TelegyouBadgeImage.fitTile(icon, badge.optString("name"));
        iconHolder.addView(icon, new FrameLayout.LayoutParams(-1, -1));
        String iconUrl = badge.optString("icon_url", "");
        if (iconUrl.startsWith("https://") || TelegyouBadgeImage.bundled(badge.optString("name")) != 0) {
            fallback.setVisibility(View.GONE);
            TelegyouBadgeImage.load(getParentActivity(), badge.optString("name", ""), iconUrl, icon, AndroidUtilities.dp(128));
        }

        LinearLayout labels = new LinearLayout(getParentActivity());
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.addView(text(getParentActivity(), badge.optString("display_name", badge.optString("name", "Бейдж")), 16, Theme.key_windowBackgroundWhiteBlackText));
        String description = badge.optString("description", "Бейдж Telegyou.");
        labels.addView(text(getParentActivity(), description, 12, Theme.key_windowBackgroundWhiteGrayText));
        if (expressive) {
            TextView name = (TextView) labels.getChildAt(0);
            name.setTypeface(AndroidUtilities.bold());
            labels.getChildAt(1).setPadding(0, AndroidUtilities.dp(4), 0, AndroidUtilities.dp(4));
            if (equipped) {
                TextView active = text(getParentActivity(), "✓ В профиле", 12, Theme.key_windowBackgroundWhiteBlackText);
                TelegyouPalette.pill(active, true);
                labels.addView(active, new LinearLayout.LayoutParams(-2, -2));
            }
        } else {
            labels.addView(text(getParentActivity(), equipped ? "Сейчас установлен в профиле" : "Получен и сохранён в инвентаре", 12, Theme.key_windowBackgroundWhiteGrayText));
        }
        if (!expressive) card.addView(labels, new LinearLayout.LayoutParams(0, -2, 1f));
        final String badgeKey = badge.optString("name", "");
        final String badgeTitle = badge.optString("display_name", badgeKey.isEmpty() ? "Бейдж" : badgeKey);
        View.OnClickListener details = v -> {
            if (TelegyouBadgeModelConfig.supports3D(badgeKey, badgeId)) {
                TelegyouBadge3DDialog.open(
                        getParentActivity(),
                        TelegyouInventoryFragment.this,
                        badgeKey,
                        badgeId,
                        badgeTitle,
                        description,
                        badge);
                return;
            }
            new org.telegram.ui.ActionBar.AlertDialog.Builder(getParentActivity())
                    .setTitle(badgeTitle)
                    .setMessage(description)
                    .setPositiveButton("Понятно", null)
                    .show();
        };
        iconHolder.setOnClickListener(details);
        labels.setOnClickListener(details);
        TextView action = text(getParentActivity(), equipped ? "Снять" : "Надеть", 14, Theme.key_windowBackgroundWhiteBlackText);
        action.setGravity(Gravity.CENTER);
        action.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(9), AndroidUtilities.dp(12), AndroidUtilities.dp(9));
        android.graphics.drawable.GradientDrawable buttonShape = new android.graphics.drawable.GradientDrawable();
        if (expressive) {
            buttonShape.setColor(equipped ? TelegyouPalette.tonal() : TelegyouPalette.primary());
            action.setTextColor(equipped ? TelegyouPalette.onTonal() : TelegyouPalette.onPrimary());
            action.setTypeface(AndroidUtilities.bold());
            action.setMinHeight(AndroidUtilities.dp(44));
            action.setContentDescription(action.getText() + " · " + badgeTitle);
        } else buttonShape.setColor(equipped ? tonal() : surfaceHigh());
        buttonShape.setCornerRadius(AndroidUtilities.dp(equipped ? 14 : 28));
        action.setBackground(buttonShape);
        action.setOnClickListener(v -> {
            if (saving) return;
            android.animation.ValueAnimator morph = android.animation.ValueAnimator.ofFloat(
                    AndroidUtilities.dp(equipped ? 14 : 28), AndroidUtilities.dp(equipped ? 28 : 14));
            morph.setDuration(240);
            if (expressive) morph.setInterpolator(new android.view.animation.PathInterpolator(.22f, 1f, .36f, 1f));
            morph.setRepeatCount(1);
            morph.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            morph.addUpdateListener(a -> buttonShape.setCornerRadius((Float) a.getAnimatedValue()));
            morph.start();
            equip(badgeId, equipped);
        });
        LinearLayout actions = new LinearLayout(card.getContext());
        actions.setOrientation(LinearLayout.VERTICAL);
        actions.addView(action, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams pinLayout = new LinearLayout.LayoutParams(-1, -2);
        pinLayout.topMargin = AndroidUtilities.dp(4);
        actions.addView(pins.action(badgeId), pinLayout);
        if (expressive) {
            // Keep descriptions readable on narrow screens and with large fonts.
            LinearLayout stack = new LinearLayout(card.getContext());
            stack.setOrientation(LinearLayout.VERTICAL);
            stack.addView(labels, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams button = new LinearLayout.LayoutParams(-1, -2);
            button.topMargin = AndroidUtilities.dp(10);
            stack.addView(actions, button);
            card.addView(stack, new LinearLayout.LayoutParams(0, -2, 1f));
        } else card.addView(actions, new LinearLayout.LayoutParams(-2, -2));
    }

    private void equip(long badgeId, boolean currentlyEquipped) {
        if (saving || loading || !active(generation)) return;
        final int requestId = generation;
        saving = true;
        if (status != null) status.setText("Сохраняю выбор бейджа…");
        new Thread(() -> {
            try {
                Context context = org.telegram.messenger.ApplicationLoader.applicationContext;
                String token = TelegyouBannerFragment.anonymousAccessToken(context);
                Object selected = currentlyEquipped ? JSONObject.NULL : badgeId;
                JSONObject body = new JSONObject().put("p_badge_id", selected);
                HttpURLConnection request = TelegyouBannerFragment.request(
                        "/rest/v1/rpc/equip_badge", "POST", token, "application/json", body.toString().getBytes("UTF-8"));
                TelegyouBannerFragment.read(request);
                AndroidUtilities.runOnUIThread(() -> {
                    if (active(requestId)) {
                        org.telegram.messenger.BadgeManager.refreshServerProfileBadge(
                                org.telegram.messenger.UserConfig.getInstance(currentAccount).getClientUserId());
                        load();
                    }
                });
            } catch (Exception e) {
                AndroidUtilities.runOnUIThread(() -> {
                    if (active(requestId)) showFailure(e);
                });
            }
        }, "telegyou-inventory-equip").start();
    }

    @Override public void onResume() {
        super.onResume();
        if (nick!=null && nick.getVisibility()==View.VISIBLE) nick.refresh();
        if (reconnect && active(generation) && TelegyouDataConsent.isPaired(getParentActivity())
                && !TelegyouAccountSession.sessionPrefs(getParentActivity(), owner).contains("challenge")) {
            reconnect = false;
            retry();
        }
    }

    @Override
    public void onFragmentDestroy() {
        destroyed = true;
        if (nick!=null) nick.dispose();
        super.onFragmentDestroy();
    }
}
