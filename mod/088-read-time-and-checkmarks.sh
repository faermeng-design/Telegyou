#!/bin/bash
# Telegyou: более тёмные галочки прочтения + время прочтения в чатах.
set -e
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import install

B = "TMessagesProj/src/main/java/org/telegram/"
install("TelegyouReadTime.java", B + "messenger/")

# 1) MessagesController: запоминаем время прочтения исходящих сообщений
mc_path = B + "messenger/MessagesController.java"
mc = open(mc_path, encoding="utf-8").read()
if "TelegyouReadTime.recordOutboxRead" not in mc:
    anchor = "dialogs_read_outbox_max.put(dialogId, Math.max(value, update.max_id));"
    if mc.count(anchor) >= 1:
        mc = mc.replace(anchor, anchor + "\n                TelegyouReadTime.recordOutboxRead(currentAccount, dialogId, update.max_id, date);")
        open(mc_path, "w", encoding="utf-8").write(mc)
        print("readtime: MessagesController подключён")
    else:
        print("WARNING readtime: место в MessagesController не найдено")

# 2) ChatMessageCell: время прочтения + тёмные галочки
cell_path = B + "ui/Cells/ChatMessageCell.java"
s = open(cell_path, encoding="utf-8").read()
if "TelegyouReadTime" not in s:
    # 2a) timeString: добавляем время прочтения
    t_old = "        return LocaleController.getInstance().getFormatterDay().format((long) (message.messageOwner.date) * 1000);"
    t_new = """        String baseTime = LocaleController.getInstance().getFormatterDay().format((long) (message.messageOwner.date) * 1000);
        int tgyReadAt = org.telegram.messenger.TelegyouReadTime.get(current.currentAccount, current);
        return tgyReadAt > 0 ? baseTime + org.telegram.messenger.TelegyouReadTime.formatSuffix(tgyReadAt) : baseTime;"""
    if s.count(t_old) == 1:
        s = s.replace(t_old, t_new, 1)
    else:
        print("WARNING readtime: timeString не найден")

    # 2b) measureTime: предзагрузка времени прочтения
    m_old = "        timeString = timeString(currentMessageObject, messageObject, edited, currentMessagesGroup != null ? currentMessagesGroup.getMaxEditDate() : messageObject.messageOwner.edit_date);"
    m_new = m_old + "\n        org.telegram.messenger.TelegyouReadTime.prefetch(currentAccount, currentMessageObject, () -> { if (currentMessageObject == messageObject) { measureTime(currentMessageObject); requestLayout(); invalidate(); } });"
    if s.count(m_old) == 1:
        s = s.replace(m_old, m_new, 1)
    else:
        print("WARNING readtime: measureTime не найден")

    # 2c) затемнение галочек при прочтении (когда drawCheck1 == true)
    c1_old = """                drawable.draw(canvas);
                if (useScale) {
                    canvas.restore();
                }
                if (moveCheck) {
                    canvas.restore();
                }
                drawable.setAlpha(255);"""
    c1_new = """                if (drawCheck1) {
                    org.telegram.messenger.TelegyouReadTime.applyDarkFilter(drawable);
                }
                drawable.draw(canvas);
                if (drawCheck1) {
                    org.telegram.messenger.TelegyouReadTime.clearFilter(drawable);
                }
                if (useScale) {
                    canvas.restore();
                }
                if (moveCheck) {
                    canvas.restore();
                }
                drawable.setAlpha(255);"""
    if s.count(c1_old) == 2:
        s = s.replace(c1_old, c1_new)
    else:
        print("WARNING readtime: drawCheck2 блок не найден:", s.count(c1_old))

    c2_old = """                drawable.draw(canvas);
                if (useScale || moveCheck) {
                    canvas.restore();
                }
                drawable.setAlpha(255);"""
    c2_new = """                org.telegram.messenger.TelegyouReadTime.applyDarkFilter(drawable);
                drawable.draw(canvas);
                org.telegram.messenger.TelegyouReadTime.clearFilter(drawable);
                if (useScale || moveCheck) {
                    canvas.restore();
                }
                drawable.setAlpha(255);"""
    if s.count(c2_old) == 2:
        s = s.replace(c2_old, c2_new)
    else:
        print("WARNING readtime: drawCheck1 блок не найден:", s.count(c2_old))

    open(cell_path, "w", encoding="utf-8").write(s)
    print("readtime: ChatMessageCell обновлён")
PY
