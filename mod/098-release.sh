#!/bin/bash
set -eu
python3 - <<'PY'
from pathlib import Path
import sys
sys.path.insert(0, "mod")
from _ascii import install
ui = Path("TMessagesProj/src/main/java/org/telegram/ui")
install("TelegyouRelease.java", str(ui)+"/")
def patch(file, old, new):
    path = ui / (file+".java")
    src = path.read_text()
    if new in src: return
    if src.count(old) != 1: raise ValueError(file+" release hook missing")
    path.write_text(src.replace(old,new))

build = int(next(line.split("=",1)[1] for line in Path("gradle.properties").read_text().splitlines()
                 if line.startswith("APP_VERSION_CODE=")))
patch("TelegyouRelease", "BUILD = 0; // filled by 098-release", f"BUILD = {build};")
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
      "ANIMATOR_ID_IS_SELECTED, this, new android.view.animation.PathInterpolator(0.22f, 0.82f, 0.25f, 1f), 370")
patch(glass, "        this.gestureSelectedOverride = gestureSelectedOverride;", """        if (hasGestureSelectedOverride == allow && (!allow || this.gestureSelectedOverride == gestureSelectedOverride)) return;
        this.gestureSelectedOverride = gestureSelectedOverride;""")
patch(glass, "if (inSegments()) requestLayout();", "if (inSegments() && !hasGestureSelectedOverride) requestLayout();")
PY
