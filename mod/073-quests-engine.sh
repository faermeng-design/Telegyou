#!/bin/bash
# Server-authoritative quest event hooks. Progress, completion and rewards are stored by Supabase.
set -e
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import install

B = "TMessagesProj/src/main/java/org/telegram/"
install("TelegyouQuests.java", B + "messenger/")
install("TelegyouTestQuest.java", B + "ui/")
print("quests: server-backed engine installed")

# Send events use the retry message id when available, so retries are deduplicated on the server.
p = B + "messenger/SendMessagesHelper.java"
s = open(p, encoding="utf-8").read()
if "TelegyouQuests.count(0," in s:
    print("quests: outgoing events already connected")
else:
    anchor = "        MessageObject retryMessageObject = sendMessageParams.retryMessageObject;\n"
    hook = anchor + (
        "        try { if (peer > 0 && !DialogObject.isEncryptedDialog(peer)) {\n"
        "            String telegyouEventKey = \"msg-send:\" + peer + \":\" + (retryMessageObject == null ? java.util.UUID.randomUUID().toString() : retryMessageObject.getId());\n"
        "            org.telegram.messenger.TelegyouQuests.count(0, telegyouEventKey);\n"
        "            org.telegram.messenger.TelegyouQuests.countTotal(telegyouEventKey);\n"
        "        } } catch (Throwable ignored) {}\n"
    )
    if s.count(anchor) == 1:
        s = s.replace(anchor, hook, 1)
        open(p, "w", encoding="utf-8").write(s)
        print("quests: outgoing events connected")
    else:
        print("WARNING quests: outgoing message hook not found uniquely")

# Received message ids are stable across repeated Telegram updates.
p = B + "messenger/MessagesController.java"
s = open(p, encoding="utf-8").read()
if "TelegyouQuests.count(1," in s:
    print("quests: incoming events already connected")
else:
    anchor = ("                if (message instanceof TLRPC.TL_messageEmpty) {\n"
              "                    continue;\n"
              "                }\n"
              "                if (newMessageCallback != null && newMessageCallback.onMessageReceived(message)) {\n")
    hook = ("                if (message instanceof TLRPC.TL_messageEmpty) {\n"
            "                    continue;\n"
            "                }\n"
            "                try { if (!message.out && message.peer_id != null && message.peer_id.user_id != 0 && !DialogObject.isEncryptedDialog(message.dialog_id)) {\n"
            "                    String telegyouEventKey = \"msg-recv:\" + message.dialog_id + \":\" + message.id;\n"
            "                    org.telegram.messenger.TelegyouQuests.count(1, telegyouEventKey);\n"
            "                    org.telegram.messenger.TelegyouQuests.countTotal(telegyouEventKey);\n"
            "                } } catch (Throwable ignored) {}\n"
            "                if (newMessageCallback != null && newMessageCallback.onMessageReceived(message)) {\n")
    if s.count(anchor) == 1:
        s = s.replace(anchor, hook, 1)
        open(p, "w", encoding="utf-8").write(s)
        print("quests: incoming events connected")
    else:
        print("WARNING quests: incoming message hook not found uniquely")
PY
echo "quests: server event hooks ready"
