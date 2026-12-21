#!/bin/bash
# Final small fixes for audited 2.1.x release-note gaps.
set -e
python3 - <<'PY'
from pathlib import Path

CHAT = Path("TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java")
s = CHAT.read_text(encoding="utf-8")
menu_anchor = '                headerItem.lazilyAddSubItem(search, R.drawable.msg_search, LocaleController.getString(R.string.Search));'
menu_add = menu_anchor + '\n                headerItem.lazilyAddSubItem(0x7e38, R.drawable.msg_archive, org.telegram.messenger.TelegyouLang.t("Архив этого чата"));\n                headerItem.lazilyAddSubItem(0x7e39, R.drawable.msg_search, org.telegram.messenger.TelegyouLang.t("Вернуться в начало"));'
if 'lazilyAddSubItem(0x7e38' not in s:
    if s.count(menu_anchor) != 1:
        raise SystemExit("097: ChatActivity menu anchor not unique")
    s = s.replace(menu_anchor, menu_add, 1)

click_anchor = '                } else if (id == charge_fee ) {'
click_add = '''                } else if (id == 0x7e38) {
                    presentFragment(new TelegyouArchiveFragment(dialog_id));
                } else if (id == 0x7e39) {
                    // Telegram's date-jump loader fetches history around the oldest possible timestamp.
                    jumpToDate(1);
                } else if (id == charge_fee ) {'''
if 'id == 0x7e38' not in s:
    if s.count(click_anchor) != 1:
        raise SystemExit("097: ChatActivity menu handler anchor not unique")
    s = s.replace(click_anchor, click_add, 1)
CHAT.write_text(s, encoding="utf-8")
print("097: chat overflow menu opens per-chat archive and jumps to oldest history")

PY
