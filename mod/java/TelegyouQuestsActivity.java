package org.telegram.messenger;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.drawable.Drawable;
import android.graphics.Path;
import android.graphics.Rect;
import androidx.core.graphics.PathParser;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * Telegyou: квесты и инвентарь косметики.
 * Показывает список квестов с прогрессом и инвентарь полученных наград.
 * Награды можно выбирать (активировать): бейдж у ника, цвет ника, фон профиля, эффект.
 */
public class TelegyouQuestsActivity extends Activity {

    private static final String ARROW = "M20,11H7.83l5.59,-5.59L12,4l-8,8 8,8 1.41,-1.41L7.83,13H20v-2z";

    private int surface, onSurface, onSurfaceVariant, primary, onPrimary, outlineVariant, container;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            setTheme(android.R.style.Theme_DeviceDefault_DayNight);
        }
        super.onCreate(savedInstanceState);
        TelegyouQuests.forceRefresh();
        initColors();
        try {
            getWindow().setStatusBarColor(surface);
            getWindow().setNavigationBarColor(surface);
        } catch (Throwable ignored) {
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(surface);
        root.setFitsSystemWindows(true);

        // верхняя панель
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        ImageView back = new ImageView(this);
        back.setImageDrawable(new PathIcon(ARROW, onSurface));
        back.setPadding(dp(16), dp(16), dp(16), dp(16));
        back.setOnClickListener(v -> finish());
        bar.addView(back, new LinearLayout.LayoutParams(dp(56), dp(56)));
        TextView title = text("Квесты и инвентарь", 22, onSurface, true);
        bar.addView(title);
        root.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)));

        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);

        // блок: прогресс
        content.addView(section("Квесты", buildQuests()));
        // блок: инвентарь
        content.addView(section("Инвентарь", buildInventory()));

        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
    }

    private View section(String title, View body) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(16), dp(12), dp(16), dp(4));
        wrap.addView(text(title, 18, onSurface, true));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        wrap.addView(body, lp);
        return wrap;
    }

    private View buildQuests() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        List<TelegyouQuests.Quest> qs = TelegyouQuests.all();
        if (qs.isEmpty()) {
            v.addView(text("Квесты пока пусты. Обновите конфиг.", 14, onSurfaceVariant, false));
            return v;
        }
        for (TelegyouQuests.Quest q : qs) {
            int cur = TelegyouQuests.progress(q.id);
            boolean done = cur >= q.target;
            boolean has = q.rewardId != null && q.rewardId.length() > 0
                    && TelegyouQuests.has(q.rewardId);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackground(cardBg());
            row.setPadding(dp(20), dp(14), dp(20), dp(14));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(8);
            v.addView(row, lp);

            TextView title = text((done ? "✅ " : "") + q.title, 15, onSurface, true);
            row.addView(title);
            TextView desc = text(q.desc + " (" + cur + "/" + q.target + ")", 13, onSurfaceVariant, false);
            row.addView(desc);
            if (done) {
                TextView state = text(has ? "Награда получена" : "Выдано", 12, onPrimary, true);
                state.setPadding(0, dp(4), 0, 0);
                row.addView(state);
            }
        }
        return v;
    }

    private View buildInventory() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        long myId = currentUserId();
        List<TelegyouQuests.Reward> inv = TelegyouQuests.inventory();
        if (inv.isEmpty()) {
            v.addView(text("Пока нет наград. Выполните квесты.", 14, onSurfaceVariant, false));
            return v;
        }
        for (TelegyouQuests.Reward r : inv) {
            boolean active = isActive(r, myId);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            GradientDrawable gd = cardBg();
            row.setBackground(gd);
            row.setPadding(dp(20), dp(14), dp(20), dp(14));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(8);
            v.addView(row, lp);

            TextView icon = text(r.icon + "  ", 18, onSurface, true);
            row.addView(icon);
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            col.addView(text(r.label, 15, onSurface, false));
            TextView desc = text(typeLabel(r.type) + (active ? " · выбрано" : ""), 12, onSurfaceVariant, false);
            col.addView(desc);
            row.addView(col);

            TextView btn = text(active ? "✓ Выбрано" : "Выбрать", 13,
                    active ? onPrimary : primary, true);
            btn.setPadding(dp(14), dp(8), dp(14), dp(8));
            GradientDrawable pill = new GradientDrawable();
            pill.setColor(active ? primary : outlineVariant);
            pill.setCornerRadius(dp(40));
            btn.setBackground(pill);
            btn.setTextColor(active ? onPrimary : onSurface);
            final TelegyouQuests.Reward rr = r;
            btn.setOnClickListener(e -> {
                activate(rr, myId, !active);
                recreate();
            });
            row.addView(btn);
        }
        return v;
    }

    private void activate(TelegyouQuests.Reward r, long myId, boolean on) {
        if (on) {
            TelegyouQuests.setActiveValue(r.type, r.id);
            TelegyouQuests.publishActive(r.type, myId, r.id);
        } else if (isActive(r, myId)) {
            TelegyouQuests.setActiveValue(r.type, "");
            TelegyouQuests.publishActive(r.type, myId, "");
        }
    }

    private boolean isActive(TelegyouQuests.Reward r, long myId) {
        TelegyouQuests.Reward ar = TelegyouQuests.activeReward(r.type, myId);
        return ar != null && (ar.id.equals(r.id) || ar.value.equals(r.id));
    }

    private String typeLabel(int type) {
        switch (type) {
            case TelegyouQuests.TYPE_BADGE: return "Бейдж";
            case TelegyouQuests.TYPE_COLOR: return "Цвет ника";
            case TelegyouQuests.TYPE_BG:   return "Фон профиля";
            case TelegyouQuests.TYPE_FX:   return "Эффект";
            default: return "Награда";
        }
    }

    private long currentUserId() {
        try {
            return UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private GradientDrawable cardBg() {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(container);
        gd.setCornerRadius(dp(20));
        return gd;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) {
            t.setTypeface(org.telegram.messenger.AndroidUtilities.bold());
        }
        return t;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private int c(int res) {
        return getResources().getColor(res, getTheme());
    }

    private void initColors() {
        boolean dark = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            if (dark) {
                surface = c(android.R.color.system_neutral1_900);
                onSurface = c(android.R.color.system_neutral1_100);
                onSurfaceVariant = c(android.R.color.system_neutral2_200);
                primary = c(android.R.color.system_accent1_200);
                onPrimary = c(android.R.color.system_accent1_800);
                outlineVariant = c(android.R.color.system_neutral2_700);
                container = c(android.R.color.system_neutral1_800);
            } else {
                surface = c(android.R.color.system_neutral1_10);
                onSurface = c(android.R.color.system_neutral1_900);
                onSurfaceVariant = c(android.R.color.system_neutral2_700);
                primary = c(android.R.color.system_accent1_600);
                onPrimary = c(android.R.color.system_accent1_0);
                outlineVariant = c(android.R.color.system_neutral2_200);
                container = c(android.R.color.system_accent2_100);
            }
        } else {
            surface = 0xFF121214;
            onSurface = 0xFFEDEDF0;
            onSurfaceVariant = 0xFFA0A0AA;
            primary = 0xFFB79CFF;
            onPrimary = 0xFF2A1A55;
            outlineVariant = 0xFF3A3A42;
            container = 0xFF1E1E24;
        }
    }

    /** Иконка из path-данных. */
    private static class PathIcon extends Drawable {
        private Path path;
        private final Path out = new Path();
        private final Matrix matrix = new Matrix();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        PathIcon(String d, int color) {
            try {
                path = PathParser.createPathFromPathData(d);
            } catch (Throwable t) {
                path = null;
            }
            paint.setColor(color);
        }

        @Override
        public void draw(Canvas canvas) {
            if (path == null) {
                return;
            }
            Rect b = getBounds();
            matrix.setScale(b.width() / 24f, b.height() / 24f);
            matrix.postTranslate(b.left, b.top);
            out.reset();
            path.transform(matrix, out);
            canvas.drawPath(out, paint);
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
