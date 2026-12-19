#!/bin/bash
python3 - <<'PY'
import os, glob
if not os.path.exists("TMessagesProj/src/main/res/mipmap-xxxhdpi/telegyou_main_fg.png"):
    print("WARNING: telegyou_main_fg не найден (Pillow?), заставку не меняем")
    raise SystemExit(0)
n = 0
for f in glob.glob("TMessagesProj*/src/*/res/values*/styles.xml"):
    s = open(f, encoding="utf-8").read()
    t = s.replace("@drawable/tg_splash_320", "@mipmap/telegyou_main_fg")
    if t != s:
        open(f, "w", encoding="utf-8").write(t)
        n += 1
print("Заставка запуска: заменено в файлах =", n)
PY
