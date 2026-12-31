package org.telegram.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.TelegyouLang;
import org.telegram.messenger.TelegyouQuests;
import org.telegram.ui.ActionBar.Theme;

/**
 * Telegyou: окошко «Выполнен квест» снизу экрана в стиле Material 3
 * (скруглённая тональная карточка, иконка-медаль, справа нарисована награда).
 */
public class TelegyouQuestToast {

    private static View current;

    private static int dp(float v) {
        return AndroidUtilities.dp(v);
    }

    private static int accent() {
        try {
            return org.telegram.messenger.TelegyouTheme.accent();
        } catch (Throwable t) {
            return 0xFF7C6CF2;
        }
    }

    private static int mix(int a, int b, float k) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return 0xFF000000
                | ((int) (ar + (br - ar) * k) << 16)
                | ((int) (ag + (bg - ag) * k) << 8)
                | (int) (ab + (bb - ab) * k);
    }

    private static Runnable currentHide;

    public static void dismissCurrent() {
        if (currentHide != null) {
            AndroidUtilities.cancelRunOnUIThread(currentHide);
            currentHide = null;
        }
        if (current != null && current.getParent() instanceof ViewGroup) {
            ((ViewGroup) current.getParent()).removeView(current);
        }
        current = null;
    }

    public static boolean isTop() {
        try {
            return org.telegram.messenger.TelegyouTheme.notifTop();
        } catch (Throwable t) {
            return false;
        }
    }

    public static int[] cardColors() {
        boolean dark = true;
        try {
            dark = Theme.isCurrentThemeDark();
        } catch (Throwable ignored) {
        }
        return new int[]{TelegyouPalette.high(),TelegyouPalette.ink(),TelegyouPalette.muted(),
                TelegyouPalette.tonal(),dark ? 1 : 0};
    }

    public static LinearLayout buildCard(Context c, int surface) {
        LinearLayout card = new NoticeCard(c);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(surface);
        bg.setCornerRadius(dp(24));
        card.setBackground(bg);
        card.setElevation(dp(6));
        return card;
    }

    public static FrameLayout.LayoutParams cardLayoutParams(boolean top) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                top ? Gravity.TOP : Gravity.BOTTOM);
        lp.leftMargin = dp(16);
        lp.rightMargin = dp(16);
        if (top) {
            lp.topMargin = dp(12) + AndroidUtilities.statusBarHeight;
        } else {
            lp.bottomMargin = cardLayoutBottom();
        }
        return lp;
    }

    private static final long HOLD_MS = 1000L;

    private static final class NoticeCard extends LinearLayout {
        final Paint progress = new Paint(Paint.ANTI_ALIAS_FLAG);
        long started;
        boolean holding;

        NoticeCard(Context context) {
            super(context);
            progress.setColor(accent());
            progress.setStrokeWidth(dp(3));
            progress.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override protected void dispatchDraw(Canvas canvas) {
            super.dispatchDraw(canvas);
            if (!holding) return;
            float fraction = Math.min(1f, (android.os.SystemClock.uptimeMillis() - started) / (float) HOLD_MS);
            float left = dp(22), y = getHeight() - dp(5);
            canvas.drawLine(left, y, left + fraction * (getWidth() - 2 * left), y, progress);
            postInvalidateOnAnimation();
        }
    }

    // Decor overlays do not resize with Telegram's custom keyboard and emoji panel.
    private static void followInput(View card) {
        final int[] pos = new int[2];
        final android.graphics.Rect visible = new android.graphics.Rect();
        android.view.ViewTreeObserver observer = card.getViewTreeObserver();
        android.view.ViewTreeObserver.OnPreDrawListener anchor = () -> {
            if (!(card.getParent() instanceof ViewGroup)) return true;
            ViewGroup root = (ViewGroup) card.getParent();
            root.getLocationOnScreen(pos);
            int origin = pos[1];
            int bottom = root.getHeight() - cardLayoutBottom();
            root.getWindowVisibleDisplayFrame(visible);
            if (visible.bottom > origin) bottom = Math.min(bottom, visible.bottom - origin - dp(10));
            Object page = LaunchActivity.getSafeLastFragment();
            if (page instanceof ChatActivity) {
                View input = ((ChatActivity) page).telegyouNoticeInput();
                if (input != null && input.isShown() && input.getHeight() > 0) {
                    input.getLocationOnScreen(pos);
                    bottom = Math.min(bottom, pos[1] - origin - dp(10));
                }
            }
            int target = Math.max(AndroidUtilities.statusBarHeight + dp(8), bottom - card.getHeight());
            card.offsetTopAndBottom(target - card.getTop());
            return true;
        };
        observer.addOnPreDrawListener(anchor);
        card.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            public void onViewAttachedToWindow(View v) {}
            public void onViewDetachedFromWindow(View v) {
                if (observer.isAlive()) observer.removeOnPreDrawListener(anchor);
            }
        });
    }

    private static int cardLayoutBottom() {
        return dp(24) + AndroidUtilities.navigationBarHeight;
    }

    public static void attachSwipeAndClick(View view, boolean top, Runnable onDismiss, Runnable onClick) {
        NoticeCard card = (NoticeCard) view;
        if (!top) followInput(card);
        card.setOnClickListener(v -> {
            v.setOnTouchListener(null);
            v.setOnClickListener(null);
            onClick.run();
        });
        card.setOnTouchListener(new View.OnTouchListener() {
            final int slop = android.view.ViewConfiguration.get(card.getContext()).getScaledTouchSlop();
            float x, y;
            boolean active, dragging;
            final Runnable finish = () -> {
                if (!active || !card.holding) return;
                if (!card.isShown() || !card.hasWindowFocus()) {
                    clear();
                    return;
                }
                clear();
                card.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                card.performClick();
            };

            void clear() {
                card.removeCallbacks(finish);
                active = card.holding = false;
                card.setPressed(false);
                card.invalidate();
            }

            @Override public boolean onTouch(View v, android.view.MotionEvent e) {
                int action = e.getActionMasked();
                if (action == android.view.MotionEvent.ACTION_DOWN) {
                    v.animate().cancel();
                    v.setAlpha(1f);
                    v.setScaleX(1f);
                    v.setScaleY(1f);
                    v.setTranslationX(0);
                    v.setTranslationY(0);
                    x = e.getRawX();
                    y = e.getRawY();
                    active = card.holding = true;
                    dragging = false;
                    card.started = android.os.SystemClock.uptimeMillis();
                    card.setPressed(true);
                    card.invalidate();
                    card.postDelayed(finish, HOLD_MS);
                    return true;
                }
                if (!active) return true;
                float dx = e.getRawX() - x, dy = e.getRawY() - y;
                if (action == android.view.MotionEvent.ACTION_MOVE) {
                    if (Math.hypot(dx, dy) > slop) dragging = true;
                    if (dragging) {
                        card.holding = false;
                        card.removeCallbacks(finish);
                        v.setTranslationX(dx);
                        v.setTranslationY(dy);
                        v.setAlpha(Math.max(.25f, 1f - (float)Math.hypot(dx, dy) / dp(160)));
                    }
                } else if (action == android.view.MotionEvent.ACTION_UP ||
                        action == android.view.MotionEvent.ACTION_CANCEL ||
                        action == android.view.MotionEvent.ACTION_POINTER_DOWN) {
                    clear();
                    if (action == android.view.MotionEvent.ACTION_UP && dragging &&
                            Math.max(Math.abs(dx), Math.abs(dy)) >= dp(46)) {
                        onDismiss.run();
                        v.setOnTouchListener(null);
                        v.setOnClickListener(null);
                        v.animate().translationX(dx * 1.6f).translationY(dy * 1.6f)
                                .alpha(0f).setDuration(150).withEndAction(() -> {
                            if (v.getParent() instanceof ViewGroup) ((ViewGroup) v.getParent()).removeView(v);
                            if (current == v) current = null;
                        }).start();
                    } else if (dragging) {
                        v.animate().translationX(0).translationY(0).alpha(1f).setDuration(160).start();
                    }
                }
                return true;
            }
        });
    }

    private static View rewardImage(Context c, String key, String url, Drawable fallback) {
        android.widget.ImageView image = new android.widget.ImageView(c);
        image.setImageDrawable(fallback);
        if (TextUtils.isEmpty(url) && !TextUtils.isEmpty(key)) {
            url = TelegyouBadgeModelConfig.resolveStaticIconUrl(key, -1L, null);
        }
        TelegyouBadgeImage.load(c, key, url, image, dp(80));
        return image;
    }

    public static void show(String questTitle, TelegyouQuests.Reward reward) {
        showCard(questTitle, reward, null, "", "");
    }

    public static boolean isShowing() {
        return current != null && current.isAttachedToWindow();
    }

    public static boolean showGrant(String account, String name, String key, String url) {
        return showCard(name, null, account, key, url);
    }

    private static boolean showCard(String questTitle, TelegyouQuests.Reward reward,
                                    String account, String badgeKey, String url) {
        Activity a = LaunchActivity.instance;
        if (a == null || a.isFinishing() || a.getWindow() == null) {
            return false;
        }
        final ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        if (decor == null) {
            return false;
        }
        boolean inventory = account != null;
        if (inventory && !a.hasWindowFocus()) return false;
        TelegyouTyping.dismissForReward();
        dismissCurrent();
        int[] cols = cardColors();
        int surface = cols[0], onSurface = cols[1], onSurfaceVar = cols[2], tonal = cols[3];
        boolean dark = cols[4] != 0;
        int acc = accent();
        final boolean top = isTop();

        Context c = a;
        LinearLayout card = buildCard(c, surface);

        String key=inventory ? badgeKey : reward==null ? null : reward.value;
        boolean nick=key!=null && key.startsWith("nick:");
        if (nick) {
            card.addView(TelegyouNick.reward(c,key,true),new LinearLayout.LayoutParams(dp(56),dp(40)));
        } else {
            View medal = new View(c);
            medal.setBackground(new MedalDrawable(tonal, dark ? 0xFFFFFFFF : mix(0xFF000000, acc, 0.75f)));
            if (inventory) medal = rewardImage(c, badgeKey, url, medal.getBackground());
            card.addView(medal, new LinearLayout.LayoutParams(dp(40), dp(40)));
        }

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView small = new TextView(c);
        small.setText(inventory ? TelegyouLang.t("Новая награда в инвентаре") : TelegyouLang.t("Выполнен квест"));
        small.setTextSize(12.5f);
        small.setTextColor(onSurfaceVar);
        col.addView(small);
        TextView title = new TextView(c);
        title.setText("\u00ab" + questTitle + "\u00bb");
        title.setTextSize(16f);
        title.setTextColor(onSurface);
        title.setTypeface(AndroidUtilities.bold());
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(title);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cp.leftMargin = dp(12);
        cp.rightMargin = dp(8);
        card.addView(col, cp);

        // награда справа (если есть)
        if (reward != null) {
            LinearLayout rw = new LinearLayout(c);
            rw.setOrientation(LinearLayout.VERTICAL);
            rw.setGravity(Gravity.CENTER_HORIZONTAL);
            if (!nick) {
                View pic = new View(c);
                pic.setBackground(new RewardDrawable(reward, tonal));
                if (reward.type == TelegyouQuests.TYPE_BADGE || !TextUtils.isEmpty(reward.iconUrl)) {
                    pic = rewardImage(c, TextUtils.isEmpty(key) ? reward.id : key, reward.iconUrl, pic.getBackground());
                }
                rw.addView(pic, new LinearLayout.LayoutParams(dp(36), dp(36)));
            }
            TextView lbl = new TextView(c);
            String l = reward.label != null ? reward.label : "";
            if (reward.icon != null && reward.icon.length() > 0 && l.startsWith(reward.icon)) {
                l = l.substring(reward.icon.length()).trim();
            }
            lbl.setText(l);
            lbl.setTextSize(10.5f);
            lbl.setTextColor(onSurfaceVar);
            lbl.setMaxWidth(dp(84));
            lbl.setSingleLine(true);
            lbl.setEllipsize(TextUtils.TruncateAt.END);
            lbl.setGravity(Gravity.CENTER);
            rw.addView(lbl);
            card.addView(rw);
        }

        final View view = card;
        try {
            decor.addView(view, cardLayoutParams(top));
        } catch (Throwable t) {
            return false;
        }
        current = view;
        view.setAlpha(0f);
        view.setTranslationY(top ? -dp(90) : dp(8));
        view.setScaleX(0.92f);
        view.setScaleY(0.92f);
        view.animate().alpha(1f).translationY(0).scaleX(1f).scaleY(1f)
                .setDuration(420).setInterpolator(new OvershootInterpolator(1.4f)).start();
        try {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
        } catch (Throwable ignored) {
        }
        final Runnable hide = new Runnable() {
            @Override
            public void run() {
                if (view.isPressed()) {
                    AndroidUtilities.runOnUIThread(this, 250);
                    return;
                }
                if (view.getParent() == null) {
                    return;
                }
                view.animate().alpha(0f).translationY(top ? -dp(70) : dp(8)).setDuration(260).setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        if (view.getParent() instanceof ViewGroup) {
                            ((ViewGroup) view.getParent()).removeView(view);
                        }
                        if (current == view) {
                            current = null;
                        }
                    }
                }).start();
            }
        };
        currentHide = hide;
        attachSwipeAndClick(view, top, () -> AndroidUtilities.cancelRunOnUIThread(hide), () -> {
            AndroidUtilities.cancelRunOnUIThread(hide);
            hide.run();
            if (!inventory && !(LaunchActivity.getLastFragment() instanceof TelegyouQuestsFragment)) {
                ((LaunchActivity) a).presentFragment(new TelegyouQuestsFragment());
            }
            if (inventory && account.equals(TelegyouAccountSession.currentAccountId())
                    && !(LaunchActivity.getLastFragment() instanceof TelegyouInventoryFragment)) {
                ((LaunchActivity) a).presentFragment(new TelegyouInventoryFragment());
            }
        });
        AndroidUtilities.runOnUIThread(hide, 3800);
        return true;
    }

    /** Значок для шапки профиля: кубок (уважает цвет иконок шапки). */
    public static Drawable profileIcon() {
        return new CupDrawable();
    }

    private static class CupDrawable extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        CupDrawable() {
            p.setColor(0xFFFFFFFF);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2));
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        public void draw(Canvas canvas) {
            android.graphics.Rect b = getBounds();
            float s = Math.min(b.width(), b.height()) / 24f;
            float ox = b.centerX() - 12 * s, oy = b.centerY() - 12 * s;
            path.rewind();
            // чаша
            path.moveTo(ox + 7 * s, oy + 4 * s);
            path.lineTo(ox + 17 * s, oy + 4 * s);
            path.lineTo(ox + 17 * s, oy + 9 * s);
            path.cubicTo(ox + 17 * s, oy + 12.5f * s, ox + 14.8f * s, oy + 14.5f * s, ox + 12 * s, oy + 14.5f * s);
            path.cubicTo(ox + 9.2f * s, oy + 14.5f * s, ox + 7 * s, oy + 12.5f * s, ox + 7 * s, oy + 9 * s);
            path.close();
            // ручки
            path.moveTo(ox + 7 * s, oy + 6 * s);
            path.lineTo(ox + 4.5f * s, oy + 6 * s);
            path.cubicTo(ox + 4.5f * s, oy + 9.5f * s, ox + 6 * s, oy + 10.5f * s, ox + 7.4f * s, oy + 10.6f * s);
            path.moveTo(ox + 17 * s, oy + 6 * s);
            path.lineTo(ox + 19.5f * s, oy + 6 * s);
            path.cubicTo(ox + 19.5f * s, oy + 9.5f * s, ox + 18 * s, oy + 10.5f * s, ox + 16.6f * s, oy + 10.6f * s);
            // ножка и подставка
            path.moveTo(ox + 12 * s, oy + 14.5f * s);
            path.lineTo(ox + 12 * s, oy + 18 * s);
            path.moveTo(ox + 8.5f * s, oy + 20 * s);
            path.lineTo(ox + 15.5f * s, oy + 20 * s);
            canvas.drawPath(path, p);
        }

        @Override
        public void setAlpha(int alpha) {
            p.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
            p.setColorFilter(cf);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }

        @Override
        public int getIntrinsicWidth() {
            return dp(24);
        }

        @Override
        public int getIntrinsicHeight() {
            return dp(24);
        }
    }

    /** Медаль: тональный круг, внутри звезда. */
    private static class MedalDrawable extends Drawable {
        private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path star = new Path();

        MedalDrawable(int bgColor, int fgColor) {
            bg.setColor(bgColor);
            fg.setColor(fgColor);
        }

        @Override
        public void draw(Canvas canvas) {
            android.graphics.Rect b = getBounds();
            float cx = b.exactCenterX(), cy = b.exactCenterY();
            float r = Math.min(b.width(), b.height()) / 2f;
            canvas.drawCircle(cx, cy, r, bg);
            star.rewind();
            float ro = r * 0.52f, ri = ro * 0.45f;
            for (int i = 0; i < 10; i++) {
                double ang = -Math.PI / 2 + i * Math.PI / 5;
                float rr = (i % 2 == 0) ? ro : ri;
                float x = cx + (float) Math.cos(ang) * rr;
                float y = cy + (float) Math.sin(ang) * rr;
                if (i == 0) {
                    star.moveTo(x, y);
                } else {
                    star.lineTo(x, y);
                }
            }
            star.close();
            canvas.drawPath(star, fg);
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /** Рисунок награды: цвет ника — кружок цвета, остальное — значок награды в круге. */
    private static class RewardDrawable extends Drawable {
        private final TelegyouQuests.Reward r;
        private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        RewardDrawable(TelegyouQuests.Reward r, int tonal) {
            this.r = r;
            bg.setColor(tonal);
            tp.setTextAlign(Paint.Align.CENTER);
        }

        @Override
        public void draw(Canvas canvas) {
            android.graphics.Rect b = getBounds();
            float cx = b.exactCenterX(), cy = b.exactCenterY();
            float rad = Math.min(b.width(), b.height()) / 2f;
            if (r.type == TelegyouQuests.TYPE_COLOR) {
                int col = 0xFF888888;
                try {
                    col = android.graphics.Color.parseColor(r.value);
                } catch (Throwable ignored) {
                }
                canvas.drawCircle(cx, cy, rad, bg);
                Paint cp = new Paint(Paint.ANTI_ALIAS_FLAG);
                cp.setColor(col);
                canvas.drawCircle(cx, cy, rad * 0.62f, cp);
                return;
            }
            rect.set(b);
            canvas.drawRoundRect(rect, rad * 0.6f, rad * 0.6f, bg);
            String icon = r.icon != null && r.icon.length() > 0 ? r.icon : "\u2b50";
            tp.setTextSize(rad * 1.1f);
            Paint.FontMetrics fm = tp.getFontMetrics();
            canvas.drawText(icon, cx, cy - (fm.ascent + fm.descent) / 2f, tp);
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
