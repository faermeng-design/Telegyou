#!/bin/bash
set -eu
python3 - <<'PY'
from pathlib import Path
import sys
sys.path.insert(0,"mod")
from _ascii import install
root = Path("TMessagesProj/src/main/java/org/telegram")
install("TelegyouMotion.java", str(root/"ui")+"/")
def patch(name, a,b, count=1):
    path=root/(name+".java")
    s=path.read_text()
    if s.count(a)!=count: raise ValueError((name,a,s.count(a)))
    path.write_text(s.replace(a,b))

# The selection factor already interpolates segment widths. Never tween the
# holder coordinates a second time after the layout pass.
patch("ui/Components/AnimatedLinearLayout", "        listAnimator.reset(visibleHolders, !skipNextAnimation);",
"""        boolean animatePositions = animateChildPositions();
        boolean sameTabs = !animatePositions && listAnimator.size() == visibleHolders.size();
        for (int i = 0; sameTabs && i < visibleHolders.size(); i++) {
            sameTabs = listAnimator.getEntry(i).item == visibleHolders.get(i);
        }
        if (sameTabs) {
            // Reuse entry rectangles during a selection change. reset(false) would
            // discard and recreate every entry for every interpolated width.
            listAnimator.measureImpl(false);
        } else {
            listAnimator.reset(visibleHolders, !skipNextAnimation && animatePositions);
        }""")
patch("ui/Components/AnimatedLinearLayout", "    private boolean skipNextAnimation;",
"""    protected boolean animateChildPositions() { return true; }
    private boolean skipNextAnimation;""")
patch("ui/MainTabsLayout", "    public boolean hasSegments() {",
"""    @Override protected boolean animateChildPositions() { return !telegyouSegments; }

    public boolean hasSegments() {""")
patch("ui/MainTabsActivity", "TelegyouGarland.strip(contentView, TelegyouGarland.EDGE_BOTTOM, AndroidUtilities.navigationBarHeight + AndroidUtilities.dp(58), 5, 0.85f);",
      "TelegyouGarland.abovePanel(contentView, tabsView);")
patch("ui/SettingsActivity","R.drawable.settings_sounds, /* Telegyou */","R.drawable.telegyou_notify, /* Telegyou */")
patch("ui/Cells/DialogCell", "    public boolean isFolderCell() {",
"""    public boolean supportsTelegyouCard() {
        return !isTopic && !isForumCell() && !isFolderCell() && !isDialogFolder() && currentDialogId != 0;
    }

    public boolean isFolderCell() {""")
patch("ui/Cells/DialogCell","        org.telegram.ui.TelegyouSnow.drawChatSnow(canvas, this, currentDialogId);",
      "        if (supportsTelegyouCard()) org.telegram.ui.TelegyouSnow.drawChatSnow(canvas, this, currentDialogId);")
patch("ui/Cells/DialogCell","            CharSequence nameStringFinal = nameString;",
      "            CharSequence nameStringFinal = TelegyouStreak.fitName(nameString, Theme.dialogs_namePaint[paintIndex], ellipsizeWidth);")
patch("ui/Cells/UserCell","            nameTextView.setText(name);",
      "            nameTextView.setText(currentUser == null ? name : org.telegram.messenger.TelegyouStreak.decorateName(currentUser.id, name));",2)
patch("ui/Cells/ProfileSearchCell","        CharSequence nameStringFinal = TextUtils.ellipsize(nameString, currentNamePaint,",
"""        if (user != null && chat == null) nameString = org.telegram.messenger.TelegyouStreak.fitName(
                org.telegram.messenger.TelegyouStreak.decorateName(user.id, nameString), currentNamePaint, nameWidth - dp(12));
        CharSequence nameStringFinal = TextUtils.ellipsize(nameString, currentNamePaint,""")
patch("ui/TelegyouPage","        build(ctx, list);","""        build(ctx, list);
        TelegyouMotion.style(list);""")
patch("ui/TelegyouPage","                t.setPadding(0, TelegyouUi.dp(6), 0, TelegyouUi.dp(6));",
"""                t.setBackground(TelegyouMotion.panel(28));
                t.setTextColor(org.telegram.messenger.TelegyouExpressive.onSurface(Theme.isCurrentThemeDark()));
                t.setPadding(TelegyouUi.dp(20), TelegyouUi.dp(18), TelegyouUi.dp(20), TelegyouUi.dp(18));""")
patch("ui/TelegyouUi","        l.setBackground(glass(expressive ? 28 : 24));",
      "        l.setBackground(expressive ? TelegyouMotion.panel(26) : glass(24));")

# Reconnect on a change of default network, without polling faster or
# overriding user preferences. Run on the service handler and debounce handovers.
svc="messenger/NotificationsService"
patch(svc,"    private final Runnable tick =", """    private android.net.ConnectivityManager.NetworkCallback networkCallback;
    private long lastStreakCheck;
    private final Runnable reconnect = () -> {
        if (networkCallback != null && isEnabled()) resumeAllAccounts();
    };

    private void watchNetwork() {
        if (Build.VERSION.SDK_INT < 24 || networkCallback != null) return;
        try {
            android.net.ConnectivityManager manager = (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            networkCallback = new android.net.ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(android.net.Network network) {
                    tickHandler.removeCallbacks(reconnect);
                    tickHandler.postDelayed(reconnect, 1200);
                }
            };
            manager.registerDefaultNetworkCallback(networkCallback);
        } catch (RuntimeException failure) {
            networkCallback = null;
            FileLog.e(failure);
        }
    }

    private final Runnable tick =""")
patch(svc,"            try { Utilities.globalQueue.postRunnable(TelegyouStreak::tickAll); } catch (Throwable ignore) { }",
"""            long now = android.os.SystemClock.elapsedRealtime();
            if (lastStreakCheck == 0 || now - lastStreakCheck >= 15 * 60_000L) {
                lastStreakCheck = now;
                Utilities.globalQueue.postRunnable(TelegyouStreak::tickAll);
            }""")
patch(svc, "        tickHandler.postDelayed(tick, 45 * 1000L);","""        watchNetwork();
        tickHandler.postDelayed(tick, 45 * 1000L);""")
patch(svc, "        tickHandler.removeCallbacks(tick);", """        if (networkCallback != null) {
            try {
                ((android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE)).unregisterNetworkCallback(networkCallback);
            } catch (RuntimeException failure) { FileLog.e(failure); }
            networkCallback = null;
        }
        tickHandler.removeCallbacks(reconnect);
        tickHandler.removeCallbacks(tick);""")
PY
