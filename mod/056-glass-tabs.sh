#!/bin/bash
# Telegyou: чёрное стекло на нижней панели и пузырь, который можно тянуть пальцем.
set -e
python3 - <<'PY'
B = "TMessagesProj/src/main/java/org/telegram/ui/"

def patch(path, old, new, what):
    s = open(path, encoding="utf-8").read()
    if new in s:
        return
    if old not in s:
        raise SystemExit("Telegyou tabglass: не найдено место: " + what)
    s = s.replace(old, new, 1)
    open(path, "w", encoding="utf-8").write(s)

# 1) цвет самой панели: чёрное стекло поверх размытия
p = B + "Components/blur3/drawable/color/impl/BlurredBackgroundProviderImpl.java"
s = open(p, encoding="utf-8").read()
if "telegyou tabglass" not in s:
    a = s.index("BlurredBackgroundProvider mainTabs(")
    b = s.index(".build();", a)
    head = s[:a]
    body = """BlurredBackgroundProvider mainTabs(Theme.ResourcesProvider resourcesProvider) {
        // telegyou tabglass
        return new BlurredBackgroundProviderBuilder(resourcesProvider)
            .setBackgroundColor((r, isDark) -> isDark ? 0xB3000000 : 0xD9E4E6EA)
            .setStrokeColorTop(0x80FFFFFF, 0x66FFFFFF)
            .setStrokeColorBottom(0x40FFFFFF, 0x2EFFFFFF)
            .setShadowColor(0x30000000, 0x30000000)
            .setShadowLayer(dpf2(2.667f), 0, dpf2(0.85f))
            .setStrokeWidth(dpf2(1f), dpf2(0.8f))
            """
    open(p, "w", encoding="utf-8").write(head + body + s[b:])

# 2) вкладка отдаёт, насколько она выбрана (для положения пузыря)
p = B + "Components/glass/GlassTabView.java"
patch(p, "    public void setSkipDrawSelector(boolean skipDrawSelector) {",
"""    public float getTelegyouSelectedFactor() {
        return hasGestureSelectedOverride ? gestureSelectedOverride : isSelectedAnimator.getFloatValue();
    }

    @Override
    public void invalidate() {
        super.invalidate();
        if (getParent() instanceof android.view.View) {
            ((android.view.View) getParent()).invalidate();
        }
    }

    public void setSkipDrawSelector(boolean skipDrawSelector) {""", "GlassTabView")

# 3) пузырь виден всегда и тянется пальцем
p = B + "MainTabsLayout.java"
s = open(p, encoding="utf-8").read()
if "telegyouDrag" not in s:
    a = s.index("        if (drawCustomSelector) {\n            final float x = animatedLongSelectedViewCenterX")
    b = s.index("        super.dispatchDraw(canvas);", a)
    s = s[:a] + "        drawTelegyouPill(canvas);\n\n" + s[b:]

    a = s.index("    @Override\n    public boolean dispatchTouchEvent(MotionEvent ev) {")
    b = s.index("    private static float clampXToChildrenCenters", a)
    new = """    private final Paint telegyouStroke = new Paint(Paint.ANTI_ALIAS_FLAG);

    private void drawTelegyouPill(Canvas canvas) {
        float sum = 0, cx = 0, cw = 0;
        for (int a = 0, N = getChildCount(); a < N; a++) {
            final View child = getChildAt(a);
            if (child.getVisibility() != View.VISIBLE || !(child instanceof GlassTabView)) {
                continue;
            }
            ((GlassTabView) child).setSkipDrawSelector(true);
            final float f = Math.max(0f, ((GlassTabView) child).getTelegyouSelectedFactor());
            sum += f;
            cx += f * (child.getX() + child.getWidth() / 2f);
            cw += f * child.getWidth();
        }
        final float x, w;
        if (drawCustomSelector) {
            x = animatedLongSelectedViewCenterX + animatedLongSelectedViewOffsetX;
            w = getInterpolatedWidthByX(x, this);
        } else if (sum > 0.001f) {
            x = cx / sum;
            w = cw / sum;
        } else {
            return;
        }
        // пока тянут, пузырь чуть крупнее и ярче
        final float grow = drawCustomSelector ? AndroidUtilities.dp(3) : 0;
        final float h = getHeight() - getPaddingTop() - getPaddingBottom() + grow * 2;
        final float l = x - w / 2f - grow, r = x + w / 2f + grow;
        final float t = (getHeight() - h) / 2f, b = (getHeight() + h) / 2f;
        final boolean dark = Theme.isCurrentThemeDark();
        if (org.telegram.messenger.TelegyouExpressive.design()) {
            final int acc = org.telegram.messenger.TelegyouExpressive.m3Accent(dark);
            selectorPaint.setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(acc, drawCustomSelector ? 112 : 76));
            canvas.drawRoundRect(l, t, r, b, h / 2f, h / 2f, selectorPaint);
            telegyouStroke.setStyle(Paint.Style.STROKE);
            telegyouStroke.setStrokeWidth(AndroidUtilities.dp(1));
            telegyouStroke.setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(acc, 145));
            canvas.drawRoundRect(l, t, r, b, h / 2f, h / 2f, telegyouStroke);
            return;
        }
        selectorPaint.setColor(dark ? (drawCustomSelector ? 0x70E9EBEF : 0x50E9EBEF) : (drawCustomSelector ? 0x38000000 : 0x22000000));
        canvas.drawRoundRect(l, t, r, b, h / 2f, h / 2f, selectorPaint);
        telegyouStroke.setStyle(Paint.Style.STROKE);
        telegyouStroke.setStrokeWidth(AndroidUtilities.dp(1));
        telegyouStroke.setColor(dark ? 0x99FFFFFF : 0x55000000);
        canvas.drawRoundRect(l, t, r, b, h / 2f, h / 2f, telegyouStroke);
    }

    private float telegyouDownX, telegyouDownY;
    private boolean telegyouDrag;
    private View telegyouPageTab;

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        final int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            telegyouDownX = ev.getX();
            telegyouDownY = ev.getY();
            telegyouDrag = false;
        }
        if (telegyouDrag) {
            checkPivot(this, ev.getX(), ev.getY());
            if (action == MotionEvent.ACTION_MOVE) {
                checkLongMove(ev.getX(), ev.getY(), false, false);
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                telegyouDrag = false;
                checkLongMove(ev.getX(), ev.getY(), false, true);
                AndroidUtilities.runOnUIThread(restoreDrawSelector, 450);
                animatorIsScaled.setValue(false, true);
                if (action == MotionEvent.ACTION_UP) {
                    if (lastLongSelectedView != null && lastLongSelectedView != telegyouPageTab) {
                        lastLongSelectedView.performClick();
                    }
                } else if (telegyouPageTab != null) {
                    setTabSelected(telegyouPageTab, true);
                }
                telegyouPageTab = null;
                lastLongSelectedView = null;
            }
            invalidate();
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE && !isInLongPress
                && ev.getEventTime() - ev.getDownTime() < android.view.ViewConfiguration.getLongPressTimeout() * 3 / 4) {
            final float dx = Math.abs(ev.getX() - telegyouDownX);
            if (dx > android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop() && dx > Math.abs(ev.getY() - telegyouDownY)) {
                final MotionEvent cancel = MotionEvent.obtain(ev);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                clickHelper.onTouchEvent(this, cancel);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
                telegyouDrag = true;
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                AndroidUtilities.cancelRunOnUIThread(restoreDrawSelector);
                setSkipDrawSelector(true);
                animatorIsScaled.setValue(true, true);
                checkLongMove(ev.getX(), ev.getY(), true, false);
                telegyouPageTab = lastLongSelectedView;
                invalidate();
                return true;
            }
        }
        clickHelper.onTouchEvent(this, ev);
        return super.dispatchTouchEvent(ev);
    }


"""
    s = s[:a] + new + s[b:]
    open(p, "w", encoding="utf-8").write(s)
print("Telegyou tabglass: чёрное стекло и перетаскивание подключены")
PY
