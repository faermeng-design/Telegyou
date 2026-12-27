#!/bin/bash
set -eu
python3 - <<'PY'
from pathlib import Path
import sys
sys.path.insert(0, "mod")
from _ascii import install

ui = Path("TMessagesProj/src/main/java/org/telegram/ui")
install("TelegyouBannerConfig.java", str(ui) + "/")
install("TelegyouBannerFragment.java", str(ui) + "/")
install("TelegyouProfileBannerFragment.java", str(ui) + "/")
install("TelegyouTestQuest.java", str(ui) + "/")
install("TelegyouQuestsFragment.java", str(ui) + "/")
install("TelegyouOwnerFragment.java", str(ui) + "/")
p = ui / "TelegyouWebFragment.java"
s = p.read_text()
old = '                if ("more".equals(page)) {'
new = '''                if ("banner".equals(page)) {
                    presentFragment(new TelegyouBannerFragment());
                } else if ("more".equals(page)) {'''
if 'if ("banner".equals(page)) {' not in s:
    if s.count(old) != 1:
        raise SystemExit("community banners: TelegyouWebFragment route not found exactly once")
    p.write_text(s.replace(old, new, 1))
PY

