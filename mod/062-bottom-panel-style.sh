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

    private void drawTelegyouPill(Canvas canvas) {
        if (telegyouSegments) {
            int remaining = visibleChildCount;
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                if (!(v instanceof GlassTabView) || !isViewVisible(v)) continue;
                GlassTabView tab = (GlassTabView) v;
                tab.setSkipDrawSelector(true);
                org.telegram.messenger.TelegyouExpressive.segment(canvas,
                        v.getX(), v.getY(), v.getX() + v.getWidth(), v.getY() + v.getHeight(),
                        remaining == visibleChildCount, remaining == 1, tab.getTelegyouSelectedFactor());
                remaining--;
            }
            return;
        }""")
patch(tabs, "        int l = 0;\n        for (int a = 0, N = getChildCount(); a < N; a++) {",
"""        if (telegyouSegments && visibleChildCount > 0) {
            float available = Math.min(dp(356), maxTotalWidthForTabs);
            float weight = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                if (!isViewVisible(v)) continue;
                float f = v instanceof GlassTabView ? ((GlassTabView) v).getTelegyouSelectedFactor() : 0;
                tabsTextWidthWithMargin[i] = 1f + 0.38f * f;
                weight += tabsTextWidthWithMargin[i];
            }
            for (int i = 0; i < getChildCount(); i++) {
                tabsTextWidthWithMargin[i] *= available / weight;
            }
        }
        int l = 0;
        for (int a = 0, N = getChildCount(); a < N; a++) {""")
patch(glass, "        if (id == ANIMATOR_ID_IS_SELECTED) {\n            applyColors();",
"""        if (id == ANIMATOR_ID_IS_SELECTED) {
            if (inSegments()) requestLayout();
            applyColors();""")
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
            requestLayout();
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
