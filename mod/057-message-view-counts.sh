#!/bin/bash
# Меню сообщения: строка «Просмотров: N» (по нажатию — статистика или пояснение).
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import to_ascii, install
B = "TMessagesProj/src/main/java/org/telegram/"
install("TelegyouViews.java", B + "messenger/")
p = B + "ui/ChatActivity.java"
s = open(p, encoding="utf-8").read()
a = "                if (showMessageSeen) {\n                    messageSeenView = new MessageSeenView("
if "telegyou:views" in s:
    print("views: уже есть")
elif s.count(a) != 1:
    print("WARNING views: место в ChatActivity не найдено")
else:
    add = '''                if (!showMessageSeen && org.telegram.messenger.TelegyouViews.show(message)) { // telegyou:views
                    final MessageObject tgyViewsMsg = message;
                    ActionBarMenuSubItem tgyViews = new ActionBarMenuSubItem(getParentActivity(), true, false, themeDelegate);
                    tgyViews.setItemHeight(44);
                    tgyViews.setTextAndIcon(org.telegram.messenger.TelegyouViews.label(tgyViewsMsg), R.drawable.msg_views);
                    tgyViews.setOnClickListener(tgyV -> {
                        closeMenu(true);
                        org.telegram.messenger.TelegyouViews.open(ChatActivity.this, tgyViewsMsg, currentChat, chatInfo);
                    });
                    popupLayout.addView(tgyViews);
                    popupLayout.addView(new ActionBarPopupWindow.GapView(contentView.getContext(), themeDelegate), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 8));
                }
'''
    s = s.replace(a, add + a, 1)
    open(p, "w", encoding="utf-8").write(s)
    print("views: строка просмотров добавлена")
PY
