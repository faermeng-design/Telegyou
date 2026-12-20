#!/bin/bash
set -e
mkdir -p TMessagesProj/src/main/res/values
NOTIFY=telegyou_notify
if [ ! -f badges/telegyou_notify.png ]; then NOTIFY=notification; fi
cat > TMessagesProj/src/main/res/values/telegyou_settings_icon.xml <<XML
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <item type="drawable" name="settings_telegyou">@drawable/$NOTIFY</item>
</resources>
XML
python3 - <<'PY'
import re
p = "TMessagesProj/src/main/java/org/telegram/ui/SettingsActivity.java"
s = open(p, encoding="utf-8").read()
pat = re.compile(r'(SettingCell\.Factory\.of\(7777,[^;]*?)R\.drawable\.settings_language')
if "R.drawable.settings_telegyou" in s:
    print("Иконка вкладки: уже заменена")
elif pat.search(s):
    s = pat.sub(r'\1R.drawable.settings_telegyou', s, count=1)
    open(p, "w", encoding="utf-8").write(s)
    print("Иконка вкладки Telegyou: заменена на самолётик")
else:
    print("WARNING: иконка вкладки: строка не найдена")
PY

