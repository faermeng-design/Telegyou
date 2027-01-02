#!/bin/bash
set -eu
python3 - <<'PY'
from pathlib import Path
import sys
sys.path.insert(0, "mod")
from _ascii import install
ui = Path("TMessagesProj/src/main/java/org/telegram/ui")
install("TelegyouRelease.java", str(ui)+"/")
install("TelegyouCrash.java", str(ui)+"/")
install("TelegyouCrashAuto.java", str(ui)+"/")
install("TelegyouTombstone.java", str(ui)+"/")
install("TelegyouConnectionTrace.java", str(ui)+"/")
def patch(file, old, new):
    path = ui / (file+".java")
    src = path.read_text()
    if new in src: return
    if src.count(old) != 1: raise ValueError(file+" release hook missing")
    path.write_text(src.replace(old,new))

build = int(next(line.split("=",1)[1] for line in Path("gradle.properties").read_text().splitlines()
                 if line.startswith("APP_VERSION_CODE=")))
patch("TelegyouRelease", "BUILD = 0; // filled by 098-release", f"BUILD = {build};")
patch("../messenger/ApplicationLoader", "        IconGuard.ensureAsync(this);", "        // Main process hooks follow the isolated widget guard.")
patch("../messenger/ApplicationLoader", "        // AndroidUtilities must be initialized before FileLog",
      """        org.telegram.ui.TelegyouCrashAuto.activate(this);
        org.telegram.ui.TelegyouCrash.install(this);
        IconGuard.ensureAsync(this);
        // AndroidUtilities must be initialized before FileLog""")
patch("LaunchActivity", "        isResumed = true;", """        isResumed = true;
        TelegyouCrashAuto.afterResume(this);""")
patch("SettingsActivity", "R.drawable.settings_telegyou,", "R.drawable.settings_sounds, /* Telegyou */")
patch("MainTabsActivity", "        showAccountChangeHint();", """        showAccountChangeHint();
        if (TelegyouRelease.pending(getParentActivity())) {
            AndroidUtilities.runOnUIThread(() -> {
                if (fragmentView != null && fragmentView.isShown()
                        && !org.telegram.messenger.SharedConfig.isWaitingForPasscodeEnter
                        && TelegyouRelease.pending(getParentActivity())) {
                    TelegyouRelease.show(getParentActivity());
                }
            }, 850);
        }""")
patch("TelegyouWebFragment", 'if ("colors".equals(page)) {', '''if ("release".equals(page)) {
                    TelegyouRelease.show(getParentActivity());
                } else if ("streaks".equals(page)) {
                    presentFragment(new TelegyouStreakListFragment());
                } else if ("colors".equals(page)) {''')
glass = "Components/glass/GlassTabView"
patch(glass, "ANIMATOR_ID_IS_SELECTED, this, AnimatorUtils.DECELERATE_INTERPOLATOR, 320",
      "ANIMATOR_ID_IS_SELECTED, this, new android.view.animation.PathInterpolator(0.2f, 0.85f, 0.25f, 1f), 300")
patch(glass, "        this.gestureSelectedOverride = gestureSelectedOverride;", """        if (hasGestureSelectedOverride == allow && (!allow || this.gestureSelectedOverride == gestureSelectedOverride)) return;
        this.gestureSelectedOverride = gestureSelectedOverride;""")
patch("TelegyouUi", "    public static TextView text(Context c,", """    public static TextView textRaw(Context c, String s, float sp, int color, boolean bold) {
        TextView view = text(c, s, sp, color, bold);
        view.setTextColor(color);
        return view;
    }

    public static TextView text(Context c,""")
# Segments use fixed text sizes and weighted widths. Skip the legacy fitting passes.
layout = ui / "MainTabsLayout.java"
src = layout.read_text()
if "// Segment fast path" not in src:
    start = src.index("        int chosenPass =")
    end = src.index("        if (telegyouSegments && visibleChildCount", start)
    before = src[start:src.index("        if (telegyouSegments) {", start)]
    after = src[src.index("        final int tabPadding =",start):end]
    legacy = "".join("    "+line if line.strip() else line for line in (before+after).splitlines(True))
    src = src[:start] + """        if (telegyouSegments) { // Segment fast path
            float size = maxTotalWidthForTabs < dp(330) ? 9f : 11f;
            measureTabTexts(size);
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (child instanceof Tab) ((Tab) child).setTextSizeDp(size);
            }
        } else {
""" + legacy + "        }\n" + src[end:]
    layout.write_text(src)
patch("MainTabsLayout", "if (child instanceof MainTabsLayout.Tab) {\n                tabWidth =", "if (!telegyouSegments && child instanceof MainTabsLayout.Tab) {\n                tabWidth =")
patch("MainTabsLayout", "        int l = 0;\n        for (int a = 0, N = getChildCount(); a < N; a++) {",
      "        int l = 0;\n        float edge = 0;\n        for (int a = 0, N = getChildCount(); a < N; a++) {")
patch("MainTabsLayout", "            tabsWidth[a] = Math.round(tabsTextWidthWithMargin[a]);",
      """            edge += tabsTextWidthWithMargin[a];
            tabsWidth[a] = telegyouSegments ? Math.round(edge) - l : Math.round(tabsTextWidthWithMargin[a]);""")
patch(glass, "            imageView.setScaleX(1 + 0.12f * f);\n            imageView.setScaleY(1 + 0.12f * f);",
      """            float lift = 4f * f * (1f - f);
            float scale = 1f + 0.12f * f + 0.09f * lift;
            imageView.setScaleX(scale);
            imageView.setScaleY(scale);
            textView.setTranslationY(dp(9) - dp(2) * lift);""")
patch(glass, "            textView.setTranslationY(dp(9));", "            // Label follows the selection curve above.")
# A solid segmented bar has no glass to capture. Keep the original sources
# available for a later switch to a glass theme.
for method in ("blur3_updateFragmentsGlass", "blur3_invalidateBlur", "blur3_onFragmentGlassCaptured"):
    sig = "    private void " + method + "() {"
    patch("MainTabsActivity", sig, sig + "\n        if (tabsView != null && tabsView.hasSegments()) return;")
patch("MainTabsActivity", "            tab.setSelected(indexToPosition(a) == position, animated);",
"""            boolean selected = indexToPosition(a) == position;
            if (!animated || !tabsView.hasSegments() || tab.isTabSelected() != selected) {
                tab.setSelected(selected, animated);
            }""")
patch("MainTabsActivity", "                selectTab(Math.round(position), true);",
      "                if (!tabsView.hasSegments()) selectTab(Math.round(position), true);")
patch("MainTabsActivity", "            selectTab(viewPager.getCurrentPosition(), true);",
      "            selectTab(viewPager.getCurrentPosition(), !tabsView.hasSegments() || !segmentDragging);")
patch("MainTabsActivity", "    public void setGestureSelectedOverride(float animatedPosition, boolean allow) {",
"""    private boolean segmentDragging;
    public void setGestureSelectedOverride(float animatedPosition, boolean allow) {
        TelegyouSnow.deferEffects();
        if (tabsView.hasSegments() && !allow && !segmentDragging) return;
        segmentDragging = allow;""")
PY
