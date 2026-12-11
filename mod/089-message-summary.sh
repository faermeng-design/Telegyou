#!/bin/bash
# Telegyou: кнопка «Короткий пересказ» при нажатии на сообщение.
set -e
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import install

B = "TMessagesProj/src/main/java/org/telegram/"
install("TelegyouSummary.java", B + "messenger/")

p = B + "ui/ChatActivity.java"
s = open(p, encoding="utf-8").read()
a = "                if (showMessageSeen) {\n                    messageSeenView = new MessageSeenView("
if "telegyou:summary" in s:
    print("summary: уже есть")
elif s.count(a) != 1:
    print("WARNING summary: место в ChatActivity не найдено")
else:
    add = '''                if (org.telegram.messenger.TelegyouSummary.show(message)) { // telegyou:summary
                    final MessageObject tgySumMsg = message;
                    ActionBarMenuSubItem tgySum = new ActionBarMenuSubItem(getParentActivity(), true, false, themeDelegate);
                    tgySum.setItemHeight(44);
                    tgySum.setTextAndIcon(org.telegram.messenger.TelegyouLang.t("Короткий пересказ"), R.drawable.msg_translate);
                    tgySum.setOnClickListener(tgyV -> {
                        closeMenu(true);
                        org.telegram.messenger.TelegyouSummary.open(ChatActivity.this, tgySumMsg);
                    });
                    popupLayout.addView(tgySum);
                }
'''
    s = s.replace(a, add + a, 1)
    open(p, "w", encoding="utf-8").write(s)
    print("summary: кнопка пересказа добавлена")
PY
