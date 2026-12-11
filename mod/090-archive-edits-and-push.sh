#!/bin/bash
# Telegyou: сохраняем изменённые сообщения в архив и отправляем пуш-уведомление.
set -e
python3 - <<'PY'
p = "TMessagesProj/src/main/java/org/telegram/messenger/MessagesController.java"
s = open(p, encoding="utf-8").read()
anchor = "org.telegram.messenger.EditHistory.record(telegyouDialog, telegyouMsg.id, telegyouOld.message, telegyouOldTime, telegyouMsg.message, telegyouNewTime);"
if "TelegyouDeletedArchive.saveEdited" in s:
    print("archive-edits: уже подключено")
elif s.count(anchor) != 1:
    print("WARNING archive-edits: место в MessagesController не найдено")
else:
    s = s.replace(anchor, anchor + "\n                            org.telegram.messenger.TelegyouDeletedArchive.saveEdited(currentAccount, telegyouMsg, telegyouOld.message);", 1)
    open(p, "w", encoding="utf-8").write(s)
    print("archive-edits: сохранение правок и пуш-уведомления подключены")
PY
