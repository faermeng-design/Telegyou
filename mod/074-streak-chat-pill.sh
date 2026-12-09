#!/bin/bash
# Пилл с самолётом рядом с именем в списке чатов, если стрик активен (кэшированный, без создания объектов на каждой отрисовке).
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import install
B = "TMessagesProj/src/main/java/org/telegram/"
install("TelegyouStreakPill.java", B + "messenger/")
p = B + "ui/Cells/DialogCell.java"
s = open(p, encoding="utf-8").read()

# 1. импорт TelegyouStreakPill
imp = "import org.telegram.messenger.TelegyouStreakPill;\n"
if imp not in s:
    lines = s.split("\n")
    last = -1
    for i, l in enumerate(lines):
        if l.startswith("import org.telegram.messenger."):
            last = i
    if last != -1:
        lines.insert(last + 1, imp.rstrip("\n"))
        s = "\n".join(lines)
        open(p, "w", encoding="utf-8").write(s)
        print("streakpill: импорт TelegyouStreakPill добавлен")
else:
    print("streakpill: импорт TelegyouStreakPill уже есть")

# 2. удалим любой старый блок streakpill (старый и новый), чтобы применить единый новый
lines = s.split("\n")
out = []
skip = False
for i, l in enumerate(lines):
    if "telegyou:streakpill" in l:
        skip = True
        continue
    if skip:
        # пропускаем до закрывающего "}" на том же уровне (12 пробелов + })
        if l == "            }":
            skip = False
            continue
        continue
    out.append(l)
s = "\n".join(out)

# 3. вставляем новый кэшированный блок перед timeLayout
a = "            if (timeLayout != null && currentDialogFolderId == 0) {\n"
if "telegyou:streakpill" in s:
    print("streakpill: уже применён")
elif s.count(a) != 1:
    print("WARNING streakpill: переход nameLayout->timeLayout не найден однозначно")
else:
    new_block = (
        "            if (TelegyouStreak.pillActive(currentDialogId)) { // telegyou:streakpill\n"
        "                try {\n"
        "                    float _nx = nameLeft + (nameLayout != null ? nameLayout.getWidth() : 0) + dp(10);\n"
        "                    float _ny = nameTop + dp(1);\n"
        "                    float _r = dp(10);\n"
        "                    canvas.save();\n"
        "                    canvas.drawCircle(_nx + _r, _ny + _r, _r, Theme.dialogs_namePaint[paintIndex]);\n"
        "                    canvas.restore();\n"
        "                    android.graphics.Path _tp = TelegyouStreakPill.path();\n"
        "                    _tp.reset();\n"
        "                    _tp.moveTo(_nx + _r - dp(3), _ny + _r - dp(1));\n"
        "                    _tp.lineTo(_nx + _r - dp(6), _ny + _r + dp(2));\n"
        "                    _tp.lineTo(_nx + _r + dp(1), _ny + _r + dp(1));\n"
        "                    _tp.close();\n"
        "                    canvas.drawPath(_tp, TelegyouStreakPill.paint());\n"
        "                } catch (Throwable ignored) {}\n"
        "            }\n"
        "\n"
    )
    s = s.replace(a, new_block + a, 1)
    open(p, "w", encoding="utf-8").write(s)
    print("streakpill: кэшированный блок применён")
PY
