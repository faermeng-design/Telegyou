#!/bin/bash
# Архив удалённых: копия текста и файлов отдельно от базы Telegram, также для удалений из push (в фоне).
python3 - <<'PY'
import sys, re
sys.path.insert(0, "mod")
from _ascii import to_ascii, install
B = "TMessagesProj/src/main/java/org/telegram/"
install("TelegyouDeletedArchive.java", B + "messenger/")
install("TelegyouArchiveFragment.java", B + "ui/")

m = B + "messenger/MessagesController.java"
s = open(m, encoding="utf-8").read()
if "TelegyouDeletedArchive" in s:
    print("archive: MessagesController уже подключён")
else:
    n = 0
    for ch in ("0", "update.channel_id"):
        old = "for (int gi = 0; gi < update.messages.size(); gi++) {\n        GhostMode.markDeleted(%s, update.messages.get(gi));\n    }\n" % ch
        if s.count(old) == 1:
            s = s.replace(old, old + "    TelegyouDeletedArchive.save(currentAccount, %s, update.messages);\n" % ch, 1)
            n += 1
    old = "    protected void deleteMessagesByPush(long dialogId, ArrayList<Integer> ids, long channelId) {\n        if (GhostMode.keepDeleted()) {\n            return;"
    new = """    protected void deleteMessagesByPush(long dialogId, ArrayList<Integer> ids, long channelId) {
        if (GhostMode.keepDeleted()) {
            if (ids != null) {
                for (int gi = 0; gi < ids.size(); gi++) {
                    GhostMode.markDeleted(channelId, ids.get(gi));
                }
                TelegyouDeletedArchive.save(currentAccount, channelId, ids);
                AndroidUtilities.runOnUIThread(() -> getNotificationCenter().postNotificationName(NotificationCenter.updateInterfaces, UPDATE_MASK_ALL));
            }
            return;"""
    if s.count(old) == 1:
        s = s.replace(old, new, 1)
        n += 1
    open(m, "w", encoding="utf-8").write(s)
    print("archive: MessagesController подключён, мест =", n)
    if n != 3:
        print("WARNING archive: подключено не во всех местах (нужно 3)")

f = B + "ui/TelegyouDeletedFragment.java"
s = open(f, encoding="utf-8").read()
if "TelegyouArchiveFragment" in s:
    print("archive: пункт уже есть")
else:
    a = 'list.addView(TelegyouUi.section(c, "%s"));' % to_ascii("Как это выглядит")
    if s.count(a) != 1:
        print("WARNING archive: место для пункта не найдено")
    else:
        add = to_ascii('''list.addView(TelegyouUi.section(c, "Архив"));
        LinearLayout cardA = TelegyouUi.card(c);
        cardA.addView(TelegyouUi.arrowRow(c, "Архив удалённых", "", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouArchiveFragment());
            }
        }), TelegyouUi.matchWrap());
        list.addView(cardA);
        ''')
        s = s.replace(a, add + a, 1)
        open(f, "w", encoding="utf-8").write(s)
        print("archive: пункт «Архив удалённых» добавлен")
PY
