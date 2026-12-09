#!/bin/bash
# Telegyou: группировка настроек по блокам + переключатель дизайна.
set -e
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import install
B = "TMessagesProj/src/main/java/org/telegram/"
install("TelegyouSecurityFragment.java", B + "ui/")
install("TelegyouEditsFragment.java", B + "ui/")
install("TelegyouSettingsFragment.java", B + "ui/")
install("TelegyouPluginsFragment.java", B + "ui/")
install("TelegyouStreakFragment.java", B + "ui/")
install("TelegyouStreakListFragment.java", B + "ui/")
install("TelegyouDesignSwitch.java", B + "messenger/")
print("groups: фрагменты и переключатель установлены")
PY
echo "groups: готово"
