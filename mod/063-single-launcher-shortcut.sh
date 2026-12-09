#!/bin/bash
# Один ярлык приложения. Причина двойной иконки: LauncherIconController.tryFixLauncherIconIfNeeded
# знает только значки Telegram, не видит выбранный значок Telegyou и при каждом запуске
# снова включает стандартный — получается два ярлыка.
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import install
B = "TMessagesProj/src/main/java/org/telegram/"
p = B + "ui/LauncherIconController.java"
s = open(p, encoding="utf-8").read()
if "IconGuard" in s:
    print("oneicon: уже подключено")
    raise SystemExit(0)

def body(s, head):
    i = s.index(head)
    j = s.index("{", i)
    d = 0
    for k in range(j, len(s)):
        if s[k] == "{":
            d += 1
        elif s[k] == "}":
            d -= 1
            if d == 0:
                return j, k
    raise ValueError(head)

try:
    j, k = body(s, "public static void tryFixLauncherIconIfNeeded()")
    s = s[:j] + "{\n        org.telegram.messenger.IconGuard.ensureDefault(ApplicationLoader.applicationContext);\n    }" + s[k + 1:]
    j, k = body(s, "public static void setIcon(LauncherIcon icon)")
    s = s[:k] + '    org.telegram.messenger.IconGuard.only(ctx, "org.telegram.messenger." + icon.key);\n    }' + s[k + 1:]
except ValueError as e:
    print("WARNING oneicon: место в LauncherIconController не найдено", e)
    raise SystemExit(0)
install("IconGuard.java", B + "messenger/")
open(p, "w", encoding="utf-8").write(s)
print("oneicon: остаётся один ярлык")
PY
