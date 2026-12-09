#!/bin/bash
# Значки в SVG: свой рисовальщик TelegyouSvg (цветной), поле "svg" в badges.json (старые версии берут "image").
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import install
B = "TMessagesProj/src/main/java/org/telegram/messenger/"
install("TelegyouSvg.java", B)
p = B + "BadgeManager.java"
s = open(p, encoding="utf-8").read()
n = 0
a = "b = BitmapFactory.decodeFile(f.getPath());"
if a in s:
    s = s.replace(a, "b = svgFile(name).exists() ? TelegyouSvg.render(svgFile(name), 192) : null;\n            if (b == null && f.exists()) { b = BitmapFactory.decodeFile(f.getPath()); }")
    n += 1
if "TelegyouSvg.render" not in s or 'String svg = o.optString("svg", "");' not in s:
    print("WARNING svg: места в BadgeManager не найдены")
else:
    open(p, "w", encoding="utf-8").write(s)
    print("svg: значки в SVG подключены, правок =", n)
PY
