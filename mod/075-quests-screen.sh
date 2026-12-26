#!/bin/bash
# Telegyou: UI квестов и инвентаря (новый экран TelegyouQuestsFragment).
set -e
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import install

B = "TMessagesProj/src/main/java/org/telegram/"
install("TelegyouPins.java", B + "ui/")
install("TelegyouPalette.java", B + "ui/")
install("TelegyouQuestsFragment.java", B + "ui/")
install("TelegyouDataConsent.java", B + "ui/")
print("questsui: TelegyouQuestsFragment установлен")
PY
echo "questsui: готово"
