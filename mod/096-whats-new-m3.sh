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
        list.addView(whatsNew, TelegyouUi.matchWrap());
'''
patch(settings, anchor, addition, 'TelegyouWhatsNew.show(getParentActivity())', "mod settings entry")
PY
echo "Telegyou 4.0.0 whats-new UI installed"
