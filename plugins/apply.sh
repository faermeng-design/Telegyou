#!/bin/bash
# Запускается ПОСЛЕ telegyou-mod.sh и telegyou-ui.sh только в сборке «Telegyou + плагины».
set -euo pipefail
for f in plugins/[0-9]*.sh; do
  echo ">>> plugins: $f"
  bash "$f"
done

# A delayed call before the main handler exists is silently dropped by Telegram.
python3 - <<'PY'
from pathlib import Path
root = Path("TMessagesProj/src/main/java/org/telegram")
app = (root / "messenger/ApplicationLoader.java").read_text()
assert app.count("TelegyouPlugins.startAsync()") == 1
assert app.index("applicationHandler = new Handler(") < app.index("TelegyouPlugins.startAsync()")
settings = (root / "ui/SettingsActivity.java").read_text()
rows = [line for line in settings.splitlines() if "SettingCell.Factory.of(777" in line]
assert len(rows) == (4 if "telegyouQuickGrid" in settings else 2)
for i in range(0, len(rows), 2):
    assert "of(7777," in rows[i] and "of(7778," in rows[i+1]
    assert rows[i]+"\n"+rows[i+1] in settings
assert "new com.exteragram.messenger.plugins.ui.PluginsActivity()" in settings
PY
