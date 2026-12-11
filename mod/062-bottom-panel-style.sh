#!/bin/bash
# Telegyou: фон нижней панели в стиле M3 Expressive тоже чёрный (в светлой теме серо-белый),
# а выделение рисует только перетаскиваемый пузырь — без второго выделения под ним.
set -e
python3 - <<'PY'
p = "TMessagesProj/src/main/java/org/telegram/messenger/TelegyouExpressive.java"
try:
    s = open(p, encoding="utf-8").read()
except FileNotFoundError:
    s = ""
start = s.find("private static class TabsBg")
if start < 0:
    print("Telegyou panel: стиля M3 для панели нет, менять нечего")
    raise SystemExit(0)
if "telegyou:panel" in s:
    print("Telegyou panel: уже сделано")
    raise SystemExit(0)

def block_end(text, brace):
    depth = 0
    for i in range(brace, len(text)):
        if text[i] == "{":
            depth += 1
        elif text[i] == "}":
            depth -= 1
            if depth == 0:
                return i + 1
    raise SystemExit("Telegyou panel: не найден конец блока")

end = block_end(s, s.index("{", start))
cls = s[start:end]

a = cls.find("p.setColor(ColorUtils.blendARGB(Theme.getColor(Theme.key_windowBackgroundWhite)")
b = cls.find("p.setShadowLayer(", a)
if a < 0 or b < 0:
    raise SystemExit("Telegyou panel: не найден цвет фона панели")
cls = cls[:a] + "int baseBg = dark() ? TelegyouTheme.bgColor() : Theme.getColor(Theme.key_windowBackgroundWhite); p.setColor(ColorUtils.setAlphaComponent(ColorUtils.blendARGB(baseBg, TelegyouTheme.accent(), dark() ? 0.22f : 0.14f), 242)); // telegyou:panel\n            " + cls[b:]

a = cls.find("View sel = null;")
b = cls.find("if (sel != null) {", a)
if a < 0 or b < 0:
    raise SystemExit("Telegyou panel: не найдено выделение панели")
cls = cls[:a].rstrip(" ") + cls[block_end(cls, cls.index("{", b)):].lstrip("\n")

open(p, "w", encoding="utf-8").write(s[:start] + cls + s[end:])
print("Telegyou panel: панель M3 согласована с пузырём")
PY
