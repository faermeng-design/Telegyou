#!/bin/bash
python3 - <<'PY'
import re, os

B = "TMessagesProj/src/main/java/org/telegram/"

if not os.path.exists(B + "messenger/EditHistory.java"):
    print("WARNING zz-edits2: EditHistory.java не найден (сначала нужен 036-edit-history.sh)")
    raise SystemExit(0)

p = B + "messenger/MessagesController.java"
s = open(p, encoding="utf-8").read()

if "telegyouFromServer" in s:
    print("zz-edits2: уже подключено")
else:
    pat = re.compile(r"else if \(baseUpdate instanceof TL_update\.TL_updateEditChannelMessage \|\| baseUpdate instanceof TL_update\.TL_updateEditMessage\)\s*\{")
    found = pat.findall(s)
    if len(found) != 1:
        print("WARNING zz-edits2: место для правок найдено раз:", len(found))
    else:
        code = r'''
                // telegyouFromServer
                try {
                    org.telegram.tgnet.TLRPC.Message telegyouMsg = baseUpdate instanceof TL_update.TL_updateEditChannelMessage ? ((TL_update.TL_updateEditChannelMessage) baseUpdate).message : ((TL_update.TL_updateEditMessage) baseUpdate).message;
                    if (telegyouMsg != null) {
                        long telegyouDialog = MessageObject.getDialogId(telegyouMsg);
                        org.telegram.tgnet.TLRPC.Message telegyouOld = getMessagesStorage().getMessage(telegyouDialog, telegyouMsg.id);
                        if (telegyouOld != null) {
                            int telegyouOldTime = telegyouOld.edit_date != 0 ? telegyouOld.edit_date : telegyouOld.date;
                            int telegyouNewTime = telegyouMsg.edit_date != 0 ? telegyouMsg.edit_date : getConnectionsManager().getCurrentTime();
                            org.telegram.messenger.EditHistory.record(telegyouDialog, telegyouMsg.id, telegyouOld.message, telegyouOldTime, telegyouMsg.message, telegyouNewTime);
                        }
                    }
                } catch (Throwable telegyouIgnored) {
                }
'''
        m = pat.search(s)
        s = s[:m.end()] + code + s[m.end():]
        open(p, "w", encoding="utf-8").write(s)
        print("zz-edits2: запоминание правок от сервера подключено")
PY
