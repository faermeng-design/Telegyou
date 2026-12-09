#!/bin/bash
# Telegyou: 11-й значок «Объёмная». Дописывает его в список j-icons и перевод до их запуска.
set -e
python3 - <<'PY'
import json
p = "mod/052-launcher-icon-aliases.sh"
s = open(p, encoding="utf-8").read()
if "TelegyouSoftIcon" not in s:
    key = '"TelegyouMidnightIcon"'
    i = s.find(key)
    if i < 0:
        raise SystemExit("Telegyou soft: список значков не найден")
    end = s.index("\n", i) + 1
    s = s[:end] + '    ("soft", "mod/soft.jpg", "TelegyouSoftIcon", "Объёмная"),\n' + s[end:]
    open(p, "w", encoding="utf-8").write(s)
p = "mod/i18n.json"
d = json.load(open(p, encoding="utf-8"))
d["Объёмная"] = ["Soft 3D", "Об'ємна"]
d["Нажмите, чтобы выбрать из 11 иконок"] = ["Tap to choose from 11 icons", "Натисніть, щоб вибрати з 11 іконок"]
json.dump(d, open(p, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
print("Telegyou soft: добавлен 11-й значок")
PY
