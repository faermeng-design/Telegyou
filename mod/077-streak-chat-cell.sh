#!/bin/bash
# Импорт TelegyouStreak в DialogCell (список чатов) для пилл-самолёта.
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
B = "TMessagesProj/src/main/java/org/telegram/"

path = B + "ui/Cells/DialogCell.java"
s = open(path, encoding="utf-8").read()
imp = "import org.telegram.messenger.TelegyouStreak;\n"
if imp in s:
    print("streakimport: уже есть")
else:
    lines = s.split("\n")
    last = -1
    for i, l in enumerate(lines):
        if l.startswith("import org.telegram.messenger."):
            last = i
    if last == -1:
        print("WARNING streakimport: импортов messenger не найдено")
    else:
        lines.insert(last + 1, imp.rstrip("\n"))
        open(path, "w", encoding="utf-8").write("\n".join(lines))
        print("streakimport: добавлен")
PY
