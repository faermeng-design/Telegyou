package org.telegram.ui;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.TelegyouExpressive;
import org.telegram.messenger.TelegyouIcons;
import org.telegram.messenger.TelegyouLang;
import org.telegram.messenger.TelegyouTheme;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

/** Telegyou: выбор иконки приложения — большой предпросмотр, плавный фон, сетка и «Сохранить». */
public class TelegyouIconFragment extends TelegyouPage {

    private int selected;
    private int current;
    private GradientDrawable heroBg;
    private int[] heroColors;
    private ImageView bigIcon;
    private TextView bigName;
    private TextView bigState;
    private TextView save;
    private final View[] cells = new View[TelegyouIcons.LIST.length];
    private ValueAnimator colorAnim;
    private TelegyouIconFx fx;

    @Override
    protected String pageTitle() {
        return TelegyouLang.t("Иконка приложения");
    }

    // ---------- данные ----------

    public static String name(int i) {
        return TelegyouLang.t(TelegyouIcons.LIST[i][2]);
    }

    public static Drawable preview(Context c, int i) {
        int id = c.getResources().getIdentifier("tgy_ic_" + TelegyouIcons.LIST[i][0] + "_preview", "drawable", c.getPackageName());
        return id != 0 ? c.getResources().getDrawable(id) : null;
    }

    private static int color(int i, int k) {
        try {
            return Color.parseColor(TelegyouIcons.LIST[i][3 + k]);
        } catch (Throwable t) {
            return TelegyouUi.accentColor();
        }
    }

    private static ComponentName component(Context c, int i) {
        return new ComponentName(c.getPackageName(), "org.telegram.messenger." + TelegyouIcons.LIST[i][1]);
    }

    /** Какая иконка сейчас включена (0 — «Классика»). */
    public static int currentIndex(Context c) {
        PackageManager pm = c.getPackageManager();
        for (int i = 1; i < TelegyouIcons.LIST.length; i++) {
            try {
                if (pm.getComponentEnabledSetting(component(c, i)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                    return i;
                }
            } catch (Throwable ignored) {
            }
        }
        return 0;
    }

    /** Включает выбранную иконку и выключает остальные (в том числе старые иконки Telegram). */
    public static void apply(Context c, int index) {
        PackageManager pm = c.getPackageManager();
        try {
            pm.setComponentEnabledSetting(component(c, index), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
        } catch (Throwable ignored) {
        }
        for (int i = 0; i < TelegyouIcons.LIST.length; i++) {
            if (i != index) {
                try {
                    pm.setComponentEnabledSetting(component(c, i), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
                } catch (Throwable ignored) {
                }
            }
        }
        try {
            for (LauncherIconController.LauncherIcon icon : LauncherIconController.LauncherIcon.values()) {
                if (!"DefaultIcon".equals(icon.key)) {
                    pm.setComponentEnabledSetting(icon.getComponentName(c), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    // ---------- пункт в «Оформлении» Telegram ----------

    public static View entryCell(Context c, final BaseFragment fragment) {
        FrameLayout row = new FrameLayout(c);
        row.setBackground(Theme.getSelectorDrawable(true));
        row.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(84)));
        final ImageView img = new ImageView(c);
        int cur = currentIndex(c);
        img.setImageDrawable(preview(c, cur));
        row.addView(img, new FrameLayout.LayoutParams(AndroidUtilities.dp(56), AndroidUtilities.dp(56), Gravity.CENTER_VERTICAL | Gravity.LEFT));
        ((FrameLayout.LayoutParams) img.getLayoutParams()).leftMargin = AndroidUtilities.dp(18);
        LinearLayout texts = new LinearLayout(c);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(c);
        t.setTextSize(16);
        t.setTypeface(AndroidUtilities.bold());
        boolean m3 = TelegyouExpressive.design();
        boolean dark = Theme.isCurrentThemeDark();
        t.setTextColor(m3 ? TelegyouExpressive.onSurface(dark)
                : Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        t.setText(name(cur));
        texts.addView(t);
        TextView s = new TextView(c);
        s.setTextSize(14);
        s.setTextColor(m3 ? TelegyouExpressive.onSurfaceVariant(dark)
                : Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
        s.setText(TelegyouLang.t("Нажмите, чтобы выбрать из " + TelegyouIcons.LIST.length + " иконок"));
        texts.addView(s);
        FrameLayout.LayoutParams tl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL);
        tl.leftMargin = AndroidUtilities.dp(90);
        tl.rightMargin = AndroidUtilities.dp(40);
        row.addView(texts, tl);
        TextView chev = new TextView(c);
        chev.setText("\u203A");
        chev.setTextSize(26);
        chev.setTextColor(m3 ? TelegyouExpressive.onSurfaceVariant(dark)
                : Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL | Gravity.RIGHT);
        cl.rightMargin = AndroidUtilities.dp(18);
        row.addView(chev, cl);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                fragment.presentFragment(new TelegyouIconFragment());
            }
        });
        return row;
    }

    // ---------- страница ----------

    @Override
    protected void build(final Context c, LinearLayout list) {
        current = currentIndex(c);
        selected = current;

        FrameLayout hero = new FrameLayout(c);
        heroColors = new int[]{color(selected, 0), color(selected, 1)};
        heroBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, heroColors);
        heroBg.setCornerRadius(TelegyouUi.dp(32));
        hero.setBackground(heroBg);
        hero.setClipToOutline(true);
        hero.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                if (colorAnim != null) {
                    colorAnim.cancel();
                    colorAnim = null;
                }
                if (bigIcon != null) {
                    bigIcon.animate().cancel();
                }
            }
        });
        fx = new TelegyouIconFx(c);
        hero.addView(fx, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout heroIn = new LinearLayout(c);
        heroIn.setOrientation(LinearLayout.VERTICAL);
        heroIn.setGravity(Gravity.CENTER_HORIZONTAL);
        heroIn.setPadding(0, TelegyouUi.dp(30), 0, TelegyouUi.dp(24));
        bigIcon = new ImageView(c);
        bigIcon.setElevation(TelegyouUi.dp(10));
        bigIcon.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), view.getWidth() * 0.225f);
            }
        });
        heroIn.addView(bigIcon, new LinearLayout.LayoutParams(TelegyouUi.dp(136), TelegyouUi.dp(136)));
        bigName = TelegyouUi.textRaw(c, "", 26, Color.WHITE, true);
        bigName.setPadding(0, TelegyouUi.dp(18), 0, 0);
        bigName.setShadowLayer(TelegyouUi.dp(6), 0, TelegyouUi.dp(1), 0x66000000);
        heroIn.addView(bigName);
        bigState = TelegyouUi.textRaw(c, "", 14, 0xE6FFFFFF, true);
        bigState.setPadding(TelegyouUi.dp(12), TelegyouUi.dp(4), TelegyouUi.dp(12), TelegyouUi.dp(5));
        bigState.setBackground(TelegyouUi.round(0x33000000, 50));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sl.topMargin = TelegyouUi.dp(8);
        heroIn.addView(bigState, sl);
        hero.addView(heroIn, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        list.addView(hero, TelegyouUi.matchWrap());

        list.addView(TelegyouUi.section(c, TelegyouLang.t("Выберите иконку")));
        LinearLayout grid = TelegyouUi.card(c);
        grid.setPadding(TelegyouUi.dp(8), TelegyouUi.dp(10), TelegyouUi.dp(8), TelegyouUi.dp(10));
        LinearLayout row = null;
        for (int i = 0; i < TelegyouIcons.LIST.length; i++) {
            if (i == TelegyouIcons.SEASON_START) {
                if (row != null && i % 3 != 0) {
                    for (int k = i % 3; k < 3; k++) {
                        row.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1f));
                    }
                }
                grid.addView(TelegyouUi.divider(c), TelegyouUi.matchWrap());
                TextView seasonTitle = TelegyouUi.section(c, TelegyouLang.t("Пора года"));
                seasonTitle.setPadding(0, TelegyouUi.dp(2), 0, 0);
                grid.addView(seasonTitle, TelegyouUi.matchWrap());
                row = null;
            }
            if (row == null || i % 3 == 0) {
                row = new LinearLayout(c);
                row.setOrientation(LinearLayout.HORIZONTAL);
                grid.addView(row, TelegyouUi.matchWrap());
            }
            cells[i] = cell(c, i);
            row.addView(cells[i], new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        int seasonalCount = TelegyouIcons.LIST.length - TelegyouIcons.SEASON_START;
        int trailing = seasonalCount > 0 ? seasonalCount % 3 : TelegyouIcons.LIST.length % 3;
        if (trailing != 0 && row != null) {
            for (int k = trailing; k < 3; k++) {
                row.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1f));
            }
        }
        list.addView(grid, TelegyouUi.matchWrap());

        save = TelegyouUi.textRaw(c, TelegyouLang.t("Сохранить"), 17, TelegyouUi.onAccentColor(), true);
        save.setGravity(Gravity.CENTER);
        save.setMinHeight(TelegyouUi.dp(56));
        save.setBackground(TelegyouUi.accentGrad(28));
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (selected == current) {
                    return;
                }
                TelegyouUi.tick(v);
                apply(ApplicationLoader.applicationContext, selected);
                current = selected;
                update(false);
                try {
                    org.telegram.ui.Components.BulletinFactory.of(TelegyouIconFragment.this).createSimpleBulletin(
                            org.telegram.messenger.R.raw.contact_check,
                            TelegyouLang.t("Готово! Иконка на рабочем столе сменится через несколько секунд")).show();
                } catch (Throwable ignored) {
                }
            }
        });
        TelegyouUi.press(save);
        LinearLayout.LayoutParams bl = TelegyouUi.matchWrap();
        bl.topMargin = TelegyouUi.dp(16);
        list.addView(save, bl);
        list.addView(TelegyouUi.note(c, TelegyouLang.t("Некоторые лаунчеры обновляют иконку не сразу. Если иконка пропала — подождите немного или перезагрузите телефон.")));
        update(false);
    }

    private View cell(Context c, final int i) {
        LinearLayout v = new LinearLayout(c);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        v.setPadding(TelegyouUi.dp(4), TelegyouUi.dp(10), TelegyouUi.dp(4), TelegyouUi.dp(10));
        FrameLayout ring = new FrameLayout(c);
        ring.setPadding(TelegyouUi.dp(4), TelegyouUi.dp(4), TelegyouUi.dp(4), TelegyouUi.dp(4));
        ImageView img = new ImageView(c);
        img.setImageDrawable(preview(c, i));
        ring.addView(img, new FrameLayout.LayoutParams(TelegyouUi.dp(64), TelegyouUi.dp(64)));
        v.addView(ring, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView t = TelegyouUi.text(c, name(i), 13, TelegyouExpressive.design()
                ? TelegyouExpressive.onSurfaceVariant(Theme.isCurrentThemeDark()) : 0xCCFFFFFF, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, TelegyouUi.dp(6), 0, 0);
        v.addView(t);
        v.setTag(ring);
        v.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (selected != i) {
                    TelegyouUi.tick(view);
                    selected = i;
                    update(true);
                }
            }
        });
        TelegyouUi.press(v);
        return v;
    }

    private void update(boolean animated) {
        Context c = getParentActivity() != null ? getParentActivity() : ApplicationLoader.applicationContext;
        bigIcon.setImageDrawable(preview(c, selected));
        if (fx != null) {
            fx.setKey(TelegyouIcons.LIST[selected][0]);
        }
        bigName.setText(name(selected));
        bigState.setText(selected == current ? TelegyouLang.t("Сейчас на рабочем столе") : TelegyouLang.t("Предпросмотр"));
        save.setAlpha(selected == current ? 0.45f : 1f);
        for (int i = 0; i < cells.length; i++) {
            if (cells[i] == null) {
                continue;
            }
            View ring = (View) cells[i].getTag();
            GradientDrawable d = new GradientDrawable();
            d.setCornerRadius(TelegyouUi.dp(22));
            d.setColor(Color.TRANSPARENT);
            if (i == selected) {
                d.setStroke(TelegyouUi.dp(2.5f), TelegyouExpressive.design() ? TelegyouExpressive.m3Accent(Theme.isCurrentThemeDark()) : TelegyouTheme.accent());
            }
            ring.setBackground(d);
        }
        final int from0 = heroColors[0];
        final int from1 = heroColors[1];
        final int to0 = color(selected, 0);
        final int to1 = color(selected, 1);
        if (colorAnim != null) {
            colorAnim.cancel();
            colorAnim = null;
        }
        if (!animated) {
            heroColors[0] = to0;
            heroColors[1] = to1;
            heroBg.setColors(heroColors);
            return;
        }
        final ArgbEvaluator ev = new ArgbEvaluator();
        colorAnim = ValueAnimator.ofFloat(0f, 1f);
        colorAnim.setDuration(520);
        colorAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                float k = (float) a.getAnimatedValue();
                heroColors[0] = (int) ev.evaluate(k, from0, to0);
                heroColors[1] = (int) ev.evaluate(k, from1, to1);
                heroBg.setColors(heroColors);
            }
        });
        colorAnim.start();
        bigIcon.setScaleX(0.82f);
        bigIcon.setScaleY(0.82f);
        bigIcon.animate().scaleX(1f).scaleY(1f).setDuration(420).setInterpolator(new OvershootInterpolator(2.2f)).start();
    }
}
