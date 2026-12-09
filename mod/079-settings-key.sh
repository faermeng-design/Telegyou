#!/bin/bash
# Telegyou: новый ключ панели мода (в коде только SHA-256).
python3 - <<'PY'
import re
p = "TMessagesProj/src/main/java/org/telegram/ui/TelegyouAdminFragment.java"
s = open(p, encoding="utf-8").read()
new = "afe2b915a8c153041f5841494feaecd4a24ac6dfd5dde3a2837432abed89cc55"
s, n = re.subn(r'(KEY_HASH = ")[0-9a-f]+(")', lambda m: m.group(1) + new + m.group(2), s)
if n != 1:
    raise SystemExit("newkey: KEY_HASH не найден")
open(p, "w", encoding="utf-8").write(s)
print("newkey: ключ панели мода заменён")
PY
