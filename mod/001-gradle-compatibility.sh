#!/bin/bash
# Telegram 13.4+ (Android Gradle Plugin 9): убираем из gradle.properties опции, которые AGP 9 удалил
# (иначе сборка падает: "The option 'android.defaults.buildfeatures.buildconfig' is deprecated").
python3 - <<'PY'
import re
p = "gradle.properties"
try:
    s = open(p, encoding="utf-8").read()
except OSError:
    print("WARNING gradle-fix: gradle.properties not found")
    raise SystemExit(0)
removed = ["android.defaults.buildfeatures.buildconfig"]
n = 0
for key in removed:
    s, k = re.subn(r'^' + re.escape(key) + r'\s*=.*\n?', '', s, flags=re.M)
    n += k
open(p, "w", encoding="utf-8").write(s)
print("gradle-fix: removed", n, "option(s)")
PY
