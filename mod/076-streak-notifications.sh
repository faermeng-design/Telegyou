#!/bin/bash
# Периодическая проверка стриков: попуп за 2 часа до конца + проверка обрыва.
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import install
B = "TMessagesProj/src/main/java/org/telegram/"
p = B + "messenger/NotificationsService.java"
s = open(p, encoding="utf-8").read()

a = ("        public void run() {\n"
     "            goForeground();\n"
     "            tickHandler.postDelayed(this, 15 * 60 * 1000L);\n"
     "        }\n")
if "telegyou:streaktick" in s:
    s = s.replace("if (TelegyouStreak.popupsEnabled()) { Utilities.globalQueue.postRunnable(TelegyouStreak::tickAll); }", "Utilities.globalQueue.postRunnable(TelegyouStreak::tickAll);")
    open(p, "w", encoding="utf-8").write(s)
    print("streaktick: уже подключено")
elif s.count(a) != 1:
    print("WARNING streaktick: tick-runnable не найден однозначно")
else:
    hook = ("        public void run() {\n"
            "            goForeground();\n"
            "            Utilities.globalQueue.postRunnable(TelegyouStreak::tickAll); // telegyou:streaktick\n"
            "            tickHandler.postDelayed(this, 15 * 60 * 1000L);\n"
            "        }\n")
    s = s.replace(a, hook, 1)
    open(p, "w", encoding="utf-8").write(s)
    print("streaktick: периодическая проверка стриков подключена")
PY
