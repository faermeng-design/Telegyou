#!/bin/bash
# Значок канала в списке чатов (DialogCell) и в шапке чата (ChatActivity)
python3 - <<'PY'
J = "TMessagesProj/src/main/java/org/telegram/ui/"
BM = "org.telegram.messenger.BadgeManager.decorateChat"

def patch(path, old, new, label):
    try:
        s = open(path, encoding="utf-8").read()
    except OSError:
        print("WARNING zz-zchannel2: %s not found" % path)
        return
    if new in s:
        print("zz-zchannel2: %s already patched" % label)
        return
    n = s.count(old)
    if n == 0:
        print("WARNING zz-zchannel2: anchor not found (%s)" % label)
        return
    open(path, "w", encoding="utf-8").write(s.replace(old, new))
    print("zz-zchannel2: %s patched (%d)" % (label, n))

patch(J + "Cells/DialogCell.java",
      "nameString = AndroidUtilities.escape(chat.title);",
      "nameString = " + BM + "(chat, AndroidUtilities.escape(chat.title));",
      "DialogCell")

t = "AndroidUtilities.removeRTL(AndroidUtilities.removeDiacritics(currentChat.title))"
patch(J + "ChatActivity.java",
      "avatarContainer.setTitle(" + t + ", currentChat.scam",
      "avatarContainer.setTitle(" + BM + "(currentChat, " + t + "), currentChat.scam",
      "ChatActivity")
PY
