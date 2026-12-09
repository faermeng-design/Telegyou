#!/bin/bash
# Telegyou: M3 Expressive для папок (FilterTabsView) и шапки списка чатов.
set -e
python3 - <<'PY'
p = "TMessagesProj/src/main/java/org/telegram/ui/DialogsActivity.java"
s = open(p, encoding="utf-8").read()

# 1) папки: после setBlurredBackground
a = "            filterTabsView.setBlurredBackground(filterTabsViewBackground);\n"
if "telegyou:chatlist-folders" in s:
    print("chatlist: папки уже стилизованы")
elif s.count(a) != 1:
    print("WARNING chatlist: место папок не найдено")
else:
    s = s.replace(a, a + "            org.telegram.messenger.TelegyouExpressive.styleFolders(filterTabsView); // telegyou:chatlist-folders\n", 1)
    print("chatlist: папки стилизованы")

# 2) шапка: после setBackButtonImage(R.drawable.ic_ab_back) в DialogsActivity
b = "            actionBar.setBackButtonImage(R.drawable.ic_ab_back);\n"
if "telegyou:chatlist-header" in s:
    print("chatlist: шапка уже стилизовано")
elif s.count(b) != 1:
    print("WARNING chatlist: место шапки не найдено")
else:
    s = s.replace(b, b + "            org.telegram.messenger.TelegyouExpressive.styleHeader(actionBar); // telegyou:chatlist-header\n", 1)
    print("chatlist: шапка стилизовано")

open(p, "w", encoding="utf-8").write(s)
PY
echo "chatlist: готово"
