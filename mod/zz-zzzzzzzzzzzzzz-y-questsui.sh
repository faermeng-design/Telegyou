#!/bin/bash
# Telegyou: UI квестов и инвентаря.
# Устанавливает TelegyouQuestsActivity (патч SettingsActivity идёт в telegyou-ui.sh).
set -e
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import install

B = "TMessagesProj/src/main/java/org/telegram/"
install("TelegyouQuestsActivity.java", B + "messenger/")
print("questsui: TelegyouQuestsActivity установлен")
PY
echo "questsui: готово"
