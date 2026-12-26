#!/bin/bash
set -e
python3 - <<'PY'
from pathlib import Path
import re

BASE = Path("TMessagesProj/src/main")

# Remove the matching typer from the floating toast as soon as that private chat opens.
typing_path = BASE / "java/org/telegram/ui/TelegyouTyping.java"
if typing_path.is_file():
    typing = typing_path.read_text(encoding="utf-8")
    marker = "telegyou:v35-dismiss-typing-on-chat-open"
    if marker not in typing:
        anchor = "    private static void remember(int account, long userId, String name, String kind, long time) throws Exception {"
        method = '''    /** Remove the active typing card for a private chat as soon as that chat is opened. */
    public static void onChatOpened(final int account, final long dialogId) { // telegyou:v35-dismiss-typing-on-chat-open
        if (dialogId <= 0) {
            return;
        }
        AndroidUtilities.runOnUIThread(() -> {
            boolean removed = false;
            for (int i = ACTIVE.size() - 1; i >= 0; i--) {
                Typer typer = ACTIVE.get(i);
                if (typer.account == account && typer.userId == dialogId) {
                    ACTIVE.remove(i);
                    removed = true;
                }
            }
            if (!removed) {
                return;
            }
            prune();
            AndroidUtilities.cancelRunOnUIThread(HIDE_RUN);
            AndroidUtilities.cancelRunOnUIThread(CYCLE_RUN);
            if (ACTIVE.isEmpty()) {
                hideToast();
            } else {
                updateCardContent(false);
                AndroidUtilities.runOnUIThread(HIDE_RUN, HIDE_MS);
                if (ACTIVE.size() > 1) {
                    AndroidUtilities.runOnUIThread(CYCLE_RUN, CYCLE_MS);
                }
            }
        });
    }

'''
        if typing.count(anchor) != 1:
            raise SystemExit("v35: typing method insertion anchor not unique")
        typing = typing.replace(anchor, method + anchor, 1)
        typing_path.write_text(typing, encoding="utf-8")
        print("v35: typing toast dismisses when its chat opens")
    else:
        print("v35: typing chat-open dismissal already installed")

chat_path = BASE / "java/org/telegram/ui/ChatActivity.java"
if chat_path.is_file():
    chat = chat_path.read_text(encoding="utf-8")
    if "telegyouNoticeInput()" not in chat:
        anchor = "\n    public void onPause() {"
        if chat.count(anchor) != 1:
            raise SystemExit("ChatActivity.onPause anchor not unique")
        chat = chat.replace(anchor, anchor + "\n        org.telegram.ui.TelegyouTyping.onChatLeft();", 1)
        end = chat.rfind("}")
        chat = chat[:end] + """
    public android.view.View telegyouNoticeInput() {
        return chatActivityEnterView;
    }
""" + chat[end:]
        chat_path.write_text(chat, encoding="utf-8")
    marker = "TelegyouTyping.onChatOpened(currentAccount, getDialogId()); // telegyou:v35-dismiss-typing-on-chat-open"
    if marker not in chat:
        anchor = "    public void onResume() {\n        super.onResume();\n"
        if chat.count(anchor) != 1:
            raise SystemExit("v35: ChatActivity.onResume anchor not unique")
        chat = chat.replace(anchor, anchor + "        org.telegram.ui.TelegyouTyping.onChatOpened(currentAccount, getDialogId()); // telegyou:v35-dismiss-typing-on-chat-open\n", 1)
        chat_path.write_text(chat, encoding="utf-8")
        print("v35: ChatActivity notifies the typing toast on chat entry")
    else:
        print("v35: ChatActivity typing callback already installed")
PY
