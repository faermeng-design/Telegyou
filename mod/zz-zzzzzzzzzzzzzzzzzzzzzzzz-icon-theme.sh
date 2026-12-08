#!/bin/bash
set -e
python3 - <<'PY'
p = "TMessagesProj/src/main/AndroidManifest.xml"
s = open(p, encoding="utf-8").read()
marker = "telegyou:adaptive-icon"
if marker in s:
    print("icon-theme: already configured")
    raise SystemExit(0)
anchor = '''        <activity-alias
            android:enabled="true"
            android:name="org.telegram.messenger.DefaultIcon"
            android:targetActivity="org.telegram.ui.LaunchActivity"
            android:exported="true">'''
replacement = '''        <activity-alias
            android:enabled="true"
            android:name="org.telegram.messenger.DefaultIcon"
            android:targetActivity="org.telegram.ui.LaunchActivity"
            android:icon="@mipmap/ic_launcher"
            android:roundIcon="@mipmap/ic_launcher_round"
            android:exported="true"> <!-- telegyou:adaptive-icon -->'''
if s.count(anchor) != 1:
    raise SystemExit("icon-theme: DefaultIcon alias not found uniquely")
s = s.replace(anchor, replacement, 1)
open(p, "w", encoding="utf-8").write(s)
print("icon-theme: DefaultIcon now uses adaptive monochrome launcher resources")
PY
