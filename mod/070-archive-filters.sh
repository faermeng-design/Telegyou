#!/bin/bash
# Telegyou: архив переименован + фильтры (фото/текст/изменённые) + подпись аккаунта.
set -e
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import to_ascii, install
B = "TMessagesProj/src/main/java/org/telegram/"

# 1) TelegyouDeletedArchive: сохраняем имя аккаунта и флаг правки
p = B + "messenger/TelegyouDeletedArchive.java"
s = open(p, encoding="utf-8").read()
if 'o.put("acc_name"' not in s:
    # имя аккаунта
    a1 = '''                        o.put("from_name", nameOf(account, from));'''
    n1 = '''                        o.put("from_name", nameOf(account, from));
                        try {
                            TLRPC.User me = MessagesController.getInstance(account).getUser(UserConfig.getInstance(account).clientUserId);
                            o.put("acc_name", me == null ? String.valueOf(account) : UserObject.getUserName(me));
                        } catch (Throwable e2) {
                            o.put("acc_name", String.valueOf(account));
                        }
                        o.put("edited", m.edit_date != 0 ? 1 : 0);'''
    if s.count(a1) != 1:
        print("WARNING archive: место from_name не найдено")
    else:
        s = s.replace(a1, n1, 1)
        open(p, "w", encoding="utf-8").write(s)
        print("archive: acc_name и edited добавлены")
else:
    print("archive: acc_name уже есть")

# 2) TelegyouArchiveFragment: название, фильтры, подпись аккаунта
install("TelegyouArchiveFragment.java", B + "ui/")
print("archive: фрагмент установлен")
PY
echo "archive: готово"
