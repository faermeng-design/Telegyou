#!/bin/bash
# Удалённое сообщение сразу получает пометку (без перезахода в чат).
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import to_ascii
B = "TMessagesProj/src/main/java/org/telegram/"
n = 0

# 1) GhostMode: после пометки — обновить открытый чат
g = B + "messenger/GhostMode.java"
s = open(g, encoding="utf-8").read()
if "telegyou:refreshui" in s:
    print("deletedui: GhostMode уже готов")
else:
    a = 'prefs().edit().putStringSet("deleted_ids", new HashSet<>(set)).apply();'
    if s.count(a) != 1:
        print("WARNING deletedui: место в GhostMode.markDeleted не найдено")
    else:
        s = s.replace(a, a + "\n                refreshUi(); // telegyou:refreshui", 1)
        add = '''
    private static boolean refreshPosted = false;

    /** Перерисовать открытый чат, чтобы пометка «удалено» появилась сразу. */
    public static void refreshUi() {
        synchronized (GhostMode.class) {
            if (refreshPosted) {
                return;
            }
            refreshPosted = true;
        }
        AndroidUtilities.runOnUIThread(new Runnable() {
            @Override
            public void run() {
                synchronized (GhostMode.class) {
                    refreshPosted = false;
                }
                try {
                    org.telegram.ui.ActionBar.BaseFragment f = org.telegram.ui.LaunchActivity.getSafeLastFragment();
                    if (f instanceof org.telegram.ui.ChatActivity) {
                        ((org.telegram.ui.ChatActivity) f).telegyouRefreshDeleted();
                    }
                } catch (Throwable ignored) {
                }
            }
        }, 120);
    }
'''
        i = s.rindex("}")
        s = s[:i] + add + "}\n"
        if "import org.telegram.messenger.AndroidUtilities;" not in s and "package org.telegram.messenger;" in s:
            pass  # тот же пакет
        open(g, "w", encoding="utf-8").write(s)
        n += 1

# 2) ChatMessageCell: запоминаем, нарисована ли пометка
f = B + "ui/Cells/ChatMessageCell.java"
s = open(f, encoding="utf-8").read()
if "telegyouShownDeleted" in s:
    print("deletedui: ChatMessageCell уже готов")
else:
    a = "            if (telegyouDeleted) {"
    matches = s.count(a)
    if matches == 0:
        print("WARNING deletedui: место в ChatMessageCell не найдено")
    else:
        s = s.replace(a, "            telegyouShownDeleted = telegyouDeleted;\n" + a)
        b = "    public void forceResetMessageObject() {"
        if "public boolean telegyouShownDeleted;" not in s:
            if s.count(b) != 1:
                print("WARNING deletedui: место для поля ChatMessageCell не найдено")
            else:
                s = s.replace(b, "    public boolean telegyouShownDeleted;\n\n" + b, 1)
        open(f, "w", encoding="utf-8").write(s)
        n += 1

# 3) ChatActivity: метод обновления клеток
f = B + "ui/ChatActivity.java"
s = open(f, encoding="utf-8").read()
if "telegyouRefreshDeleted" in s:
    print("deletedui: ChatActivity уже готов")
else:
    b = "    public void updateVisibleRows() {\n"
    if s.count(b) != 1:
        print("WARNING deletedui: updateVisibleRows не найден")
    else:
        m = '''    public void telegyouRefreshDeleted() {
        if (chatListView == null) {
            return;
        }
        for (int i = 0, n = chatListView.getChildCount(); i < n; i++) {
            View child = chatListView.getChildAt(i);
            if (child instanceof ChatMessageCell) {
                ChatMessageCell cell = (ChatMessageCell) child;
                MessageObject mo = cell.getMessageObject();
                if (mo != null && cell.telegyouShownDeleted != org.telegram.messenger.GhostMode.isDeleted(mo.getChannelId(), mo.getId())) {
                    cell.forceResetMessageObject();
                    cell.invalidate();
                }
            }
        }
    }

'''
        s = s.replace(b, m + b, 1)
        s = s.replace("updateVisibleRows(); // telegyou:keepmine2", "updateVisibleRows(); // telegyou:keepmine2\n            telegyouRefreshDeleted();", 1)
        open(f, "w", encoding="utf-8").write(s)
        n += 1
print("deletedui: изменено файлов =", n)
PY
