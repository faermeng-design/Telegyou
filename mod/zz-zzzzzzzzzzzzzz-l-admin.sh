#!/bin/bash
# Выдача бейджей владельцем из приложения + «ID и статистика» в профиле.
# Плитка «Выдача бейджей» владельца (ID 8512557198) подключается в веб-настройках (zz-zzzzzzzzzzzzzzzzzzzzzzzzzz-webfeatures.sh).
python3 - <<'PY'
import os, sys
sys.path.insert(0, "mod")
from _ascii import to_ascii, install
B = "TMessagesProj/src/main/java/org/telegram/"
install("TelegyouBadgeAdmin.java", B + "ui/")
install("TelegyouUserInfoFragment.java", B + "ui/")

# BadgeManager: читать badges.json из ветки badges (туда пишет приложение владельца)
p = B + "messenger/BadgeManager.java"
s = open(p, encoding="utf-8").read()
old = 'HttpURLConnection c = (HttpURLConnection) new URL(URL_STR + "?t=" + System.currentTimeMillis()).openConnection();'
if "TelegyouBadgeAdmin.open" in s:
    print("admin: BadgeManager уже готов")
elif s.count(old) != 1:
    print("WARNING admin: место загрузки badges.json не найдено")
else:
    s = s.replace(old, "HttpURLConnection c = org.telegram.ui.TelegyouBadgeAdmin.open(URL_STR);", 1)
    open(p, "w", encoding="utf-8").write(s)
    print("admin: BadgeManager читает ветку badges")

# Профиль: пункт меню «ID и статистика»
p = B + "ui/ProfileActivity.java"
s = open(p, encoding="utf-8").read()
a1 = "                if (isBot || getContactsController().contactsDict.get(userId) == null) {\n"
a2 = "                } else if (id == block_contact) {\n"
if "TelegyouUserInfoFragment" in s:
    print("admin: профиль уже готов")
elif s.count(a1) != 1 or s.count(a2) != 1:
    print("WARNING admin: места в ProfileActivity не найдены", s.count(a1), s.count(a2))
else:
    s = s.replace(a1, "                otherItem.addSubItem(0x7e1e, R.drawable.msg_stats, org.telegram.messenger.TelegyouLang.t(\"" + to_ascii("ID и статистика") + "\"));\n" + a1, 1)
    s = s.replace(a2, "                } else if (id == 0x7e1e) {\n                    presentFragment(new TelegyouUserInfoFragment(userId));\n" + a2, 1)
    open(p, "w", encoding="utf-8").write(s)
    print("admin: пункт «ID и статистика» добавлен")
PY
