#!/bin/bash
set -euo pipefail
python3 - <<'PY'
from pathlib import Path
path = Path("TMessagesProj/src/main/java/org/telegram/ui/SettingsActivity.java")
source = path.read_text()
needle = "            versionViewPressCount++;"
replacement = needle + "\n            TelegyouTestQuest.tapBuildVersion();"
if replacement not in source:
    if source.count(needle) != 1:
        raise SystemExit("build-tap hook: expected one SettingsActivity versionViewPressCount++")
    path.write_text(source.replace(needle, replacement, 1))
PY
