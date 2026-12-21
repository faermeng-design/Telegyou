package org.telegram.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;

import org.telegram.messenger.TelegyouTheme;

/** M3 Expressive streak plane. Animated only on profile, streak list and streak detail screens. */
public final class TelegyouPlaneView extends View {
    private static final String GOOD = "good";
    private static final String WARNING = "warning";
    private static final String CRASHED = "crashed";
    private static final String ENDED = "ended";
    private static final android.graphics.Typeface DAYS_TYPEFACE = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD);

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path plane = new Path();
    private final ValueAnimator animator;
    private final RectF ground = new RectF();
    private String state = GOOD;
    private int days = -1;
    private String daysLabel;
    private float phase;
    private boolean animated = false;

    public TelegyouPlaneView(Context context) {
        super(context);
        setWillNotDraw(false);
        plane.moveTo(39, 11);
        plane.lineTo(9, 23.5f);
        plane.lineTo(21, 27.5f);
        plane.lineTo(25, 39);
        plane.close();

        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(2200L);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new AccelerateDecelerateInterpolator());
        animator.addUpdateListener(a -> {
            phase = (Float) a.getAnimatedValue();
            invalidate();
        });
    }

    private int planeTint;
    public void setPlaneTint(int color) { planeTint = color; invalidate(); }

    public void setStreakDays(int value) {
        int next = Math.max(-1, value);
        if (days != next) {
            days = next;
            planeTint = org.telegram.messenger.TelegyouStreak.planeColor(days);
            daysLabel = days >= 0 ? String.valueOf(days) : null;
            invalidate();
        }
    }

    public void setState(String value, boolean animate) {
        if (value == null) value = GOOD;
        if (!GOOD.equals(value) && !WARNING.equals(value) && !CRASHED.equals(value) && !ENDED.equals(value)) {
            value = GOOD;
        }
        state = value;
        animated = animate;
        updateAnimator();
        invalidate();
    }

    /** Compatibility for existing callers. */
    public void setFlying(boolean value) {
        setState(value ? GOOD : CRASHED, false);
    }

    /** Compatibility with older mod screens; refresh never enables animation by itself. */
    public void refresh() {
        updateAnimator();
        invalidate();
    }

    private void updateAnimator() {
        if (animator == null) return;
        boolean systemMotion = android.os.Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled();
        boolean shouldRun = animated && (GOOD.equals(state) || WARNING.equals(state))
                && isAttachedToWindow() && isShown() && getWindowVisibility() == VISIBLE && systemMotion;
        if (shouldRun && !animator.isStarted()) {
            animator.start();
        } else if (!shouldRun && animator.isStarted()) {
            animator.cancel();
            phase = 0f;
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateAnimator();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        updateAnimator();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        updateAnimator();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator.isStarted()) animator.cancel();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float labelHeight = days >= 0 ? Math.min(getHeight() * .34f, org.telegram.messenger.AndroidUtilities.dp(34)) : 0f;
        float scale = Math.min(getWidth() / 64f, (getHeight() - labelHeight) / 58f);
        if (scale <= 0f) return;

        int color = org.telegram.messenger.TelegyouExpressive.design()
                ? org.telegram.messenger.TelegyouExpressive.m3Accent(org.telegram.ui.ActionBar.Theme.isCurrentThemeDark())
                : TelegyouTheme.accent();
        if (planeTint != 0) color = planeTint;
        float dx = 0f, dy = 0f, rotation = -18f, scaleY = 1f, alpha = 1f;
        if (WARNING.equals(state)) {
            color = planeTint != 0 ? planeTint : 0xFFA8A2B2;
            dx = (float) Math.sin(phase * Math.PI * 2) * 2f;
            dy = (float) Math.sin(phase * Math.PI * 2) * 3f;
            rotation = 28f + (float) Math.sin(phase * Math.PI * 2) * 5f;
        } else if (CRASHED.equals(state) || ENDED.equals(state)) {
            color = CRASHED.equals(state) ? 0xFFED8490 : 0xFFCAC4D0;
            dy = 3f;
            rotation = 112f;
            scaleY = -1f;
            if (ENDED.equals(state)) alpha = .42f;
        } else {
            dx = (float) Math.sin(phase * Math.PI * 2) * 2.4f;
            dy = -2f - (float) Math.sin(phase * Math.PI * 2) * 3f;
            rotation = -18f + (float) Math.sin(phase * Math.PI * 2) * 4f;
        }

        canvas.save();
        canvas.translate(getWidth() / 2f, (getHeight() - labelHeight) / 2f);
        canvas.scale(scale, scale);
        if (CRASHED.equals(state) || ENDED.equals(state)) {
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.5f);
            paint.setAlpha(Math.round(110 * alpha));
            canvas.drawLine(-26, 24, 26, 24, paint);
        }

        canvas.save();
        canvas.translate(dx, dy);
        canvas.rotate(rotation);
        canvas.scale(1f, scaleY);

        if (GOOD.equals(state) || WARNING.equals(state)) {
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(1.5f);
            paint.setAlpha(Math.round((WARNING.equals(state) ? 110 : 165) * alpha));
            float flow = phase * 3f;
            canvas.drawLine(-25 - flow, -2, -18 - flow, -2, paint);
            canvas.drawLine(-24 - flow, 5, -17 - flow, 5, paint);
        }

        canvas.translate(-24f, -25f);
        paint.setColor(0x80241D34);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3.5f);
        paint.setStrokeJoin(Paint.Join.ROUND);
        canvas.drawPath(plane, paint);
        fill.setColor(color);
        fill.setStyle(Paint.Style.FILL);
        fill.setAlpha(Math.round(145 * alpha));
        canvas.drawPath(plane, fill);
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.1f);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setAlpha(Math.round(255 * alpha));
        canvas.drawPath(plane, paint);
        canvas.drawLine(39, 11, 21, 27.5f, paint);
        canvas.restore();
        canvas.restore();

        if (days >= 0) {
            float textSize = labelHeight * .58f;
            paint.setStyle(Paint.Style.FILL);
            paint.setTypeface(DAYS_TYPEFACE);
            paint.setTextSize(textSize);
            paint.setColor(color);
            String label = daysLabel != null ? daysLabel : (daysLabel = String.valueOf(days));
            float textWidth = paint.measureText(label);
            float padX = textSize * .62f;
            float padY = textSize * .24f;
            float pillWidth = textWidth + padX * 2f;
            float pillHeight = textSize + padY * 2f;
            float left = (getWidth() - pillWidth) / 2f;
            float top = getHeight() - pillHeight - Math.max(1f, textSize * .12f);
            ground.set(left, top, left + pillWidth, top + pillHeight);
            fill.setColor(color);
            fill.setColor(0xCC272332);
            canvas.drawRoundRect(ground, pillHeight / 2f, pillHeight / 2f, fill);
            paint.setColor(color);
            paint.setAlpha(Math.round(255 * alpha));
            float baseline = ground.centerY() - (paint.descent() + paint.ascent()) / 2f;
            canvas.drawText(label, left + padX, baseline, paint);
            if (ENDED.equals(state)) {
                paint.setColor(0x66CAC4D0);
                paint.setStrokeWidth(1f);
                canvas.drawLine(left + 2f, top + pillHeight / 2f, left + pillWidth - 2f, top + pillHeight / 2f, paint);
            }
        }
    }
}
