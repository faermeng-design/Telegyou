#!/bin/bash
# Стрики: перехват отправки и получения сообщений для системы стриков (самолётики).
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import install
B = "TMessagesProj/src/main/java/org/telegram/"
install("TelegyouStreak.java", B + "messenger/")

# ---------- 1. Отправка моего сообщения (SendMessagesHelper.sendMessage) ----------
p = B + "messenger/SendMessagesHelper.java"
s = open(p, encoding="utf-8").read()
a = "        if (peer == 0) {\n            return;\n        }\n"
if "telegyou:streak-send" in s:
    print("streak: отправка уже подключена")
elif s.count(a) != 1:
    print("WARNING streak: блок 'peer == 0' в sendMessage не найден однозначно")
else:
    # после проверки peer != 0, но до отправки: фиксируем стрик от меня.
    hook = ("        if (peer == 0) {\n            return;\n        }\n"
            "        if (peer > 0 && !DialogObject.isEncryptedDialog(peer)) { // telegyou:streak-send\n"
            "            try {\n"
            "                TLRPC.User _su = sendMessageParams.user;\n"
            "                String _sn = _su != null ? UserObject.getUserName(_su) : \"\";\n"
            "                TelegyouStreak.record(peer, _sn, true);\n"
            "            } catch (Throwable ignored) {}\n"
            "        }\n")
    s = s.replace(a, hook, 1)
    open(p, "w", encoding="utf-8").write(s)
    print("streak: отправка подключена")

# ---------- 2. Получение сообщения (MessagesController.processUpdates) ----------
p = B + "messenger/MessagesController.java"
s = open(p, encoding="utf-8").read()
# уникальный контекст: getDialogId(message); + if channel message
a = ("                MessageObject.getDialogId(message);\n"
     "                if (baseUpdate instanceof TL_update.TL_updateNewChannelMessage && message.reply_to != null && !(message.action instanceof TLRPC.TL_messageActionPinMessage)) {\n")
if "telegyou:streak-recv" in s:
    print("streak: получение уже подключено")
elif s.count(a) != 1:
    print("WARNING streak: блок getDialogId(message) в processUpdates не найден однозначно")
else:
    # зафиксируем стрик, если это входящее сообщение от собеседника (не я и не канал)
    hook = ("                MessageObject.getDialogId(message);\n"
            "                if (!message.out && message.peer_id != null && message.peer_id.user_id != 0 && !DialogObject.isEncryptedDialog(message.dialog_id)) { // telegyou:streak-recv\n"
            "                    try {\n"
            "                        TLRPC.User _ru = usersDict.get(message.peer_id.user_id);\n"
            "                        if (_ru == null) _ru = getUser(message.peer_id.user_id);\n"
            "                        String _rn = _ru != null ? UserObject.getUserName(_ru) : \"\";\n"
            "                        TelegyouStreak.record(message.dialog_id, _rn, false);\n"
            "                    } catch (Throwable ignored) {}\n"
            "                }\n"
            "                if (baseUpdate instanceof TL_update.TL_updateNewChannelMessage && message.reply_to != null && !(message.action instanceof TLRPC.TL_messageActionPinMessage)) {\n")
    s = s.replace(a, hook, 1)
    open(p, "w", encoding="utf-8").write(s)
    print("streak: получение подключено")
PY
