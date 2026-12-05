#!/bin/bash
# Telegyou: система квестов и инвентаря косметики.
# Устанавливает TelegyouQuests и подключает подсчёт действий для автоматических квестов.
# Anchors адаптированы под код сборки telegyou-v2 (без streak-хуков).
set -e
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import install

B = "TMessagesProj/src/main/java/org/telegram/"
install("TelegyouQuests.java", B + "messenger/")
print("quests: TelegyouQuests установлен")

# ---------- 1. Отправка моего сообщения (SendMessagesHelper.sendMessage) ----------
p = B + "messenger/SendMessagesHelper.java"
s = open(p, encoding="utf-8").read()
if "TelegyouQuests.count(0)" in s:
    print("quests: отправка уже подключена")
else:
    a = "        long peer = sendMessageParams.peer;\n"
    if s.count(a) == 1:
        hook = a
        hook += "        try { if (peer > 0 && !DialogObject.isEncryptedDialog(peer)) { org.telegram.messenger.TelegyouQuests.count(0); org.telegram.messenger.TelegyouQuests.countTotal(); } } catch (Throwable ignored) {}\n"
        s = s.replace(a, hook, 1)
        open(p, "w", encoding="utf-8").write(s)
        print("quests: отправка подключена")
    else:
        print("WARNING quests: место отправки не найдено однозначно")

# ---------- 2. Получение сообщения (MessagesController.processUpdates, newMessage) ----------
p = B + "messenger/MessagesController.java"
s = open(p, encoding="utf-8").read()
if "TelegyouQuests.count(1)" in s:
    print("quests: получение уже подключено")
else:
    a = ("                if (message instanceof TLRPC.TL_messageEmpty) {\n"
         "                    continue;\n"
         "                }\n"
         "                if (newMessageCallback != null && newMessageCallback.onMessageReceived(message)) {\n")
    if s.count(a) == 1:
        ins = ("                if (message instanceof TLRPC.TL_messageEmpty) {\n"
               "                    continue;\n"
               "                }\n"
               "                try { if (!message.out && message.peer_id != null && message.peer_id.user_id != 0 && !DialogObject.isEncryptedDialog(message.dialog_id)) { org.telegram.messenger.TelegyouQuests.count(1); org.telegram.messenger.TelegyouQuests.countTotal(); } } catch (Throwable ignored) {}\n"
               "                if (newMessageCallback != null && newMessageCallback.onMessageReceived(message)) {\n")
        s = s.replace(a, ins, 1)
        open(p, "w", encoding="utf-8").write(s)
        print("quests: получение подключено")
    else:
        print("WARNING quests: место получения не найдено однозначно")

print("Telegyou quests: подсчёт действий подключён")
PY
echo "quests: готово"
