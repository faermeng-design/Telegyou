#!/bin/bash
# Segmented navigation for the default Expressive style. Keep optional glass styles.
set -e
python3 - <<'PY'
from pathlib import Path

ui = Path("TMessagesProj/src/main/java/org/telegram/ui")
def patch(file, anchor, replacement):
    path = ui / file
    code = path.read_text()
    if replacement in code:
        return
    if code.count(anchor) != 1:
        raise SystemExit(f"Missing or ambiguous navigation hook in {file}: {anchor}")
    path.write_text(code.replace(anchor, replacement))

tabs = "MainTabsLayout.java"
glass = "Components/glass/GlassTabView.java"
patch(tabs, "    private void drawTelegyouPill(Canvas canvas) {", """
    private boolean telegyouSegments;

    public void enableSegments() {
        telegyouSegments = true;
        int inset = 10 - 4 * org.telegram.messenger.TelegyouExpressive.panelSize();
        setPadding(dp(6), dp(inset), dp(6), dp(inset));
        setMaxWidth(dp(368));
        setBackground(null);
        requestLayout();
    }

    public boolean hasSegments() {
        return telegyouSegments;
    }

    private static float segmentWeight(float progress) {
        return 1f + .38f * progress;
    }

    // Shift only the display list. The pager never has to remeasure during a swipe.
    @Override protected boolean drawChild(Canvas canvas, View child, long time) {
        if (!telegyouSegments || !(child instanceof GlassTabView) || !isViewVisible(child))
            return super.drawChild(canvas, child, time);
        GlassTabView tab = (GlassTabView) child;
        int saved = canvas.save();
        canvas.clipRect(tab.segmentLeft, 0, tab.segmentRight, getHeight());
        canvas.translate((tab.segmentLeft + tab.segmentRight - child.getWidth()) * .5f - child.getX(), 0);
        boolean result = super.drawChild(canvas, child, time);
        canvas.restoreToCount(saved);
        return result;
    }

    private float segmentTouchOffset;

    private void drawTelegyouPill(Canvas canvas) {
        if (telegyouSegments) {
            float weight = 0;
            int remaining = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (child instanceof GlassTabView && isViewVisible(child)) {
                    weight += segmentWeight(((GlassTabView) child).getTelegyouSelectedFactor());
                    remaining++;
                }
            }
            if (remaining == 0) return;
            float unit = (getWidth() - getPaddingLeft() - getPaddingRight()) / weight;
            float left = getPaddingLeft();
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                if (!(v instanceof GlassTabView) || !isViewVisible(v)) continue;
                GlassTabView tab = (GlassTabView) v;
                tab.setSkipDrawSelector(true);
                float progress = tab.getTelegyouSelectedFactor();
                float right = remaining == 1 ? getWidth() - getPaddingRight() : left + unit * segmentWeight(progress);
                tab.segmentLeft = left;
                tab.segmentRight = right;
                float press = v.isPressed() ? dp(1.5f) : 0;
                org.telegram.messenger.TelegyouExpressive.segment(canvas,
                        left + press, v.getY() + press, right - press, v.getY() + v.getHeight() - press,
                        left == getPaddingLeft(), remaining == 1, progress);
                left = right;
                remaining--;
            }
            return;
        }""")
patch(tabs, "        int l = 0;\n        for (int a = 0, N = getChildCount(); a < N; a++) {",
"""        if (telegyouSegments && visibleChildCount > 0) {
            float available = Math.min(dp(356), maxTotalWidthForTabs);
            float slot = available / visibleChildCount;
            for (int i = 0; i < getChildCount(); i++) {
                tabsTextWidthWithMargin[i] = isViewVisible(getChildAt(i)) ? slot : 0;
            }
        }
        int l = 0;
        for (int a = 0, N = getChildCount(); a < N; a++) {""")
patch(glass, "    public float getTelegyouSelectedFactor() {", """    public float segmentLeft, segmentRight;

    public float getTelegyouSelectedFactor() {""")
patch(tabs, "            if (x >= child.getLeft() && x <= child.getRight()", """            if (parent instanceof MainTabsLayout && ((MainTabsLayout) parent).hasSegments()
                    && child instanceof GlassTabView) {
                GlassTabView tab = (GlassTabView) child;
                if (((MainTabsLayout) parent).isViewVisible(tab) && x >= tab.segmentLeft && x < tab.segmentRight
                        && y >= tab.getY() && y < tab.getY() + tab.getHeight()) return tab;
                continue;
            }
            if (x >= child.getLeft() && x <= child.getRight()""")
patch(tabs, """        clickHelper.onTouchEvent(this, ev);
        return super.dispatchTouchEvent(ev);""", """        clickHelper.onTouchEvent(this, ev);
        if (telegyouSegments) {
            if (action == MotionEvent.ACTION_DOWN) {
                View target = findChildUnder(this, ev.getX(), ev.getY());
                segmentTouchOffset = target == null ? 0 : target.getX() + target.getWidth() * .5f - ev.getX();
            }
            ev.offsetLocation(segmentTouchOffset, 0);
            try { return super.dispatchTouchEvent(ev); }
            finally { ev.offsetLocation(-segmentTouchOffset, 0); }
        }
        return super.dispatchTouchEvent(ev);""")
patch(glass, "        textView.setTypeface(selected ? AndroidUtilities.getTypeface(AndroidUtilities.TYPEFACE_ROBOTO_EXTRA_BOLD) : AndroidUtilities.bold());",
      "        if (!inSegments()) textView.setTypeface(selected ? AndroidUtilities.getTypeface(AndroidUtilities.TYPEFACE_ROBOTO_EXTRA_BOLD) : AndroidUtilities.bold());")
patch(glass, "    private void applyColors() {", """    private boolean inSegments() {
        return getParent() instanceof MainTabsLayout && ((MainTabsLayout) getParent()).hasSegments();
    }

    private void applyColors() {""")
patch(glass, """        final int color = ColorUtils.blendARGB(colorDefault, colorSelected, isSelectedAnimator.getFloatValue());
        final int colorText = ColorUtils.blendARGB(colorDefault, colorSelectedText, isSelectedAnimator.getFloatValue());""",
"""        float f = inSegments() ? getTelegyouSelectedFactor() : isSelectedAnimator.getFloatValue();
        boolean segments = inSegments();
        final int color = segments ? org.telegram.messenger.TelegyouExpressive.segmentInk(f)
                : ColorUtils.blendARGB(colorDefault, colorSelected, f);
        final int colorText = segments ? color : ColorUtils.blendARGB(colorDefault, colorSelectedText, f);
        if (segments) {
            imageView.setScaleX(1 + 0.12f * f);
            imageView.setScaleY(1 + 0.12f * f);
            imageView.setTranslationY(dp(7) - dp(1) * f);
            textView.setTranslationY(dp(9));
            if (backupImageView != null) backupImageView.setTranslationY(dp(7) - dp(1) * f);
        }""")
patch(glass, "    private boolean needUpdateBackupViewColor;", """    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (inSegments() && (textView.getTranslationY() == 0 ||
                textView.getCurrentTextColor() != org.telegram.messenger.TelegyouExpressive.segmentInk(getTelegyouSelectedFactor()))) {
            applyColors();
        }
    }

    private boolean needUpdateBackupViewColor;""")
patch(glass, "            final float cy = dpf2(10);",
      "            final float cy = dpf2(inSegments() ? 16 : 10);")
patch(glass, "        this.hasGestureSelectedOverride = allow;",
"""        this.hasGestureSelectedOverride = allow;
        if (inSegments() && (allow || textView.getCurrentTextColor() != org.telegram.messenger.TelegyouExpressive.segmentInk(getTelegyouSelectedFactor()))) {
            applyColors();
        }""")
patch(tabs, "        applyPassTextSize(chosenPass);",
"""        applyPassTextSize(chosenPass);
        if (telegyouSegments) {
            float size = maxTotalWidthForTabs < dp(330) ? 9f : 10.5f;
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (child instanceof Tab) ((Tab) child).setTextSizeDp(size);
            }
        }""")

# Only the main activity owns the segmented bar. Media and attachment pickers
# also use MainTabsLayout and must keep their own measurements and selectors.
main = "MainTabsActivity.java"
patch(main, "        org.telegram.messenger.TelegyouExpressive.styleTabs(tabsView, tabsViewBackground, DialogsActivity.MAIN_TABS_MARGIN);",
"""        if (org.telegram.messenger.TelegyouExpressive.tabsStyle() == 0) {
            tabsView.enableSegments();
        } else {
            org.telegram.messenger.TelegyouExpressive.styleTabs(tabsView, tabsViewBackground, DialogsActivity.MAIN_TABS_MARGIN);
        }""")
patch(main, "    public static final int TABS_COUNT = 4;", "    public static final int TABS_COUNT = 5;")
patch(main, """    /** Settings, or Calls when the user asked for that tab; with News there is no Calls tab. */
    private static final int POSITION_CALLS_OR_SETTINGS = 2;
    private static final int POSITION_PROFILE = 3;""",
"""    private static final int POSITION_CALLS = 2;
    private static final int POSITION_SETTINGS = 3;
    private static final int POSITION_PROFILE = 4;""")
patch(main, """    private static final int INDEX_SETTINGS = 3;
    private static final int INDEX_CALLS = 4;""",
"""    private static final int INDEX_CALLS = 3;
    private static final int INDEX_SETTINGS = 4;""")
patch(main, """            case INDEX_SETTINGS:
            case INDEX_CALLS: return POSITION_CALLS_OR_SETTINGS;""",
"""            case INDEX_CALLS: return POSITION_CALLS;
            case INDEX_SETTINGS: return POSITION_SETTINGS;""")
if (ui / "../utils/roundvideo/RoundVideoShapes.java").exists():
    patch(main, """        } else if (position == POSITION_CALLS_OR_SETTINGS) {
            if (callsTabShown) {
                Bundle args = new Bundle();
                args.putBoolean("needFinishFragment", false);
                args.putBoolean("hasMainTabs", true);
                return new CallLogActivity(args);
            }""", """        } else if (position == POSITION_CALLS) {
            Bundle args = new Bundle();
            args.putBoolean("needFinishFragment", false);
            args.putBoolean("hasMainTabs", true);
            return new CallLogActivity(args);
        } else if (position == POSITION_SETTINGS) {""")
    patch(main, "final boolean newsChanged = news != newsTabShown, callsChanged = calls != callsTabShown;",
          "final boolean newsChanged = news != newsTabShown, callsChanged = false;")
    patch(main, "        if (callsChanged) replaceFragmentAtPosition[POSITION_CALLS_OR_SETTINGS] = true;",
          "        // Calls and settings have independent pages.")
else:
    patch(main, """    /** What the pages at {@link #POSITION_NEWS_OR_CONTACTS} and {@link #POSITION_CALLS_OR_SETTINGS} are now. */
        private boolean newsTabShown, callsTabShown;""", "    private boolean newsTabShown;")
    patch(main, """        } else if (position == POSITION_CALLS_OR_SETTINGS) {
                if (callsTabShown) {
                    Bundle args = new Bundle();
                    args.putBoolean("needFinishFragment", false);
                    args.putBoolean("hasMainTabs", true);
                    return new CallLogActivity(args);
                }""",
    """        } else if (position == POSITION_CALLS) {
                Bundle args = new Bundle();
                args.putBoolean("needFinishFragment", false);
                args.putBoolean("hasMainTabs", true);
                return new CallLogActivity(args);
            } else if (position == POSITION_SETTINGS) {""")
    patch(main, """        final boolean calls = getMessagesController().callsTabShown();
            final boolean newsChanged = news != newsTabShown, callsChanged = calls != callsTabShown;
            if (!newsChanged && !callsChanged) {
                return;
            }
            newsTabShown = news;
            callsTabShown = calls;
            if (newsChanged) replaceFragmentAtPosition[POSITION_NEWS_OR_CONTACTS] = true;
            if (callsChanged) replaceFragmentAtPosition[POSITION_CALLS_OR_SETTINGS] = true;""",
    """        if (news == newsTabShown) return;
            newsTabShown = news;
            replaceFragmentAtPosition[POSITION_NEWS_OR_CONTACTS] = true;""")
patch(main, """            tabsView.setViewVisible(tabs[INDEX_SETTINGS], !callsTabShown, animated);
            tabsView.setViewVisible(tabs[INDEX_CALLS], callsTabShown, animated);""",
"""            tabsView.setViewVisible(tabs[INDEX_SETTINGS], true, animated);
            tabsView.setViewVisible(tabs[INDEX_CALLS], true, animated);""")
patch(main, "        callsTabShown = getMessagesController().callsTabShown();",
      "        // Calls and Settings occupy independent pages.")
patch(main, "        tabsView.setClickable(factor > 1);\n        tabsView.setEnabled(factor > 1);",
      "        tabsView.setClickable(factor >= 1f);\n        tabsView.setEnabled(factor >= 1f);")
PY
