#!/bin/bash
# Telegyou 4.0.0 — shared M3 Expressive release notes in update prompts and mod settings.
set -e
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import install, to_ascii

B = "TMessagesProj/src/main/java/org/telegram/"
install("TelegyouWhatsNew.java", B + "ui/Components/")
install("TelegyouSettingsFragment.java", B + "ui/")

def patch(path, anchor, replacement, marker, label):
    source = open(path, encoding="utf-8").read()
    if marker in source:
        print("whats-new: already installed — " + label)
        return
    count = source.count(anchor)
    if count != 1:
        raise SystemExit("whats-new: expected one anchor for " + label + ", got " + str(count))
    source = source.replace(anchor, replacement, 1)
    open(path, "w", encoding="utf-8").write(source)
    print("whats-new: " + label)

# Standalone Telegram update sheet: keep the server-provided Telegram changelog intact.
standalone = "TMessagesProj_AppStandalone/src/main/java/org/telegram/ui/Components/UpdateAppAlertDialog.java"
anchor = '        TextView changelogTextView = new TextView(getContext());'
patch(standalone, anchor,
      '        linearLayout.addView(TelegyouWhatsNew.createSection(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 16, 18, 16, 4)); // telegyou:whats-new\n' + anchor,
      "telegyou:whats-new", "Standalone update sheet")

# HockeyApp update sheet: preserve its own server-provided beta changelog too.
hockey = "TMessagesProj_AppHockeyApp/src/main/java/org/telegram/ui/Components/UpdateAppAlertDialog.java"
anchor = '        if (!TextUtils.isEmpty(appUpdate.changelog)) {'
patch(hockey, anchor,
      '        linearLayout.addView(TelegyouWhatsNew.createSection(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 16, 18, 16, 4)); // telegyou:whats-new\n' + anchor,
      "telegyou:whats-new", "HockeyApp update sheet")

# Add the same release notes to the native mod settings menu.
settings = B + "ui/TelegyouSettingsFragment.java"
anchor = '        list.addView(developer, TelegyouUi.matchWrap());\n'
addition = anchor + '''
        View whatsNew = tile(c, TelegyouUi.STAR, "Что нового", "Возможности Telegyou 4.0.0", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                org.telegram.ui.Components.TelegyouWhatsNew.show(getParentActivity());
            }
        });
        LinearLayout.LayoutParams notesLayout = TelegyouUi.matchWrap();
        notesLayout.setMargins(TelegyouUi.dp(16), TelegyouUi.dp(12), TelegyouUi.dp(16), TelegyouUi.dp(16));
        list.addView(whatsNew, notesLayout);
'''
patch(settings, anchor, to_ascii(addition), 'View whatsNew = tile(', "mod settings entry")
# Show release notes once on the visible main tabs, not on the login/passcode screen.
main_tabs = B + "ui/MainTabsActivity.java"
anchor = "        showAccountChangeHint();\n"
patch(main_tabs, anchor, anchor + """        AndroidUtilities.runOnUIThread(() -> {
            if (fragmentView != null && fragmentView.isShown() && getParentActivity() != null
                    && !getParentActivity().isFinishing() && !getParentActivity().isDestroyed()
                    && !org.telegram.messenger.SharedConfig.isWaitingForPasscodeEnter) {
                org.telegram.ui.Components.TelegyouWhatsNew.maybeShow(getParentActivity()); // telegyou:release-once
            }
        }, 850);
""", "telegyou:release-once", "release once on main tabs")
anchor = """        if (tabsView != null) {
            tabsView.invalidate();
        }"""
patch(main_tabs, anchor, """        if (tabsView != null) {
            org.telegram.messenger.TelegyouExpressive.styleTabs(tabsView, tabsViewBackground, DialogsActivity.MAIN_TABS_MARGIN);
            tabsView.invalidate();
        } // telegyou:refresh-material-tabs""", "telegyou:refresh-material-tabs", "restore selected tabs style on theme refresh")
PY
echo "Telegyou 4.0.0 whats-new UI installed"

