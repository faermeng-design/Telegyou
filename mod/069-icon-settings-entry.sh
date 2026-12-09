#!/bin/bash
# Telegyou: во «Внешний вид» убираем меню иконок разработчика и добавляем
# пункт «Выбор иконки приложения» — перекидывает в TelegyouIconFragment (мой пункт).
set -e
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import to_ascii

P = "TMessagesProj/src/main/assets/telegyou/index.html"
try:
    h = open(P, encoding="utf-8").read()
except FileNotFoundError:
    print("WARNING iconpoint: нет страницы")
    raise SystemExit(0)

if "telegyou:iconpoint-done" in h:
    print("iconpoint: веб-страница уже чистая")
else:
    # иконка перенесена в нативный интерфейс TelegyouLookFragment — веб-страницу не трогаем
    h = h.replace("Цвет, фон и иконка приложения.", "Цвет и фон.")
    open(P, "w", encoding="utf-8").write(h)
    print("iconpoint: веб-страница чистая (иконка в нативном интерфейсе)")

# 2) мост: nativeOpen('icon') -> TelegyouIconFragment
p = "TMessagesProj/src/main/java/org/telegram/ui/TelegyouWebFragment.java"
s = open(p, encoding="utf-8").read()
if "telegyou:iconpoint" in s:
    print("iconpoint: мост уже есть")
else:
    a = '''                } else if ("admin".equals(page)) {
                    presentFragment(new TelegyouAdminFragment());'''
    n = '''                } else if ("admin".equals(page)) {
                    presentFragment(new TelegyouAdminFragment());
                } else if ("icon".equals(page)) { // telegyou:iconpoint
                    presentFragment(new TelegyouIconFragment());'''
    if s.count(a) != 1:
        print("WARNING iconpoint: место моста не найдено")
    else:
        s = s.replace(a, n, 1)
        open(p, "w", encoding="utf-8").write(s)
        print("iconpoint: мост добавлен")
PY
echo "iconpoint: готово"
