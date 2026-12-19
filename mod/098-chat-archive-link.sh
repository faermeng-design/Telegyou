#!/bin/bash
# Telegyou: кнопка «архив этого чата» в меню ⋮ — открывает удалённые и изменённые сообщения только выбранного диалога.
set -e
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import to_ascii, install

B = "TMessagesProj/src/main/java/org/telegram/"

# 1) TelegyouDeletedArchive: выборка записей конкретного диалога и удаление их пачкой
p = B + "messenger/TelegyouDeletedArchive.java"
s = open(p, encoding="utf-8").read()
if "telegyou:096-archive-start" not in s:
    src = open("mod/java/TelegyouDeletedArchive.java", encoding="utf-8").read()
    if "telegyou:096-archive-start" not in src or "telegyou:096-archive-end" not in src:
        raise SystemExit("096-archive: маркеры методов не найдены в mod/java/TelegyouDeletedArchive.java")
    parts = src.split("// telegyou:096-archive-start")[1].split("// telegyou:096-archive-end")[0]
    block = to_ascii("    // telegyou:096-archive-start\n" + parts + "    // telegyou:096-archive-end\n\n")
    a = "    public static int count() {"
    if s.count(a) != 1:
        raise SystemExit("096-archive: якорь count() не найден в TelegyouDeletedArchive")
    s = s.replace(a, block + a, 1)
    open(p, "w", encoding="utf-8").write(s)
    print("archive-link: выборка по диалогу и удаление диалога добавлены")
else:
    print("archive-link: TelegyouDeletedArchive уже обновлён")

# 2) TelegyouArchiveFragment: фильтр по диалогу
install("TelegyouArchiveFragment.java", B + "ui/")
print("archive-link: TelegyouArchiveFragment установлен")

# 3) Пункт «архив чата» в меню ⋮ (ChatActivity), рядом с уведомлениями из 095
ca = B + "ui/ChatActivity.java"
ca_s = open(ca, encoding="utf-8").read()
if "0x7e21" not in ca_s:
    a = "    private ActionBarMenuItem.Item telegyouArchNotifyItem;"
    if ca_s.count(a) != 1:
        raise SystemExit("096-archive: поле telegyouArchNotifyItem не найдено (модуль 095?)")
    ca_s = ca_s.replace(
        a,
        a + "\n    private ActionBarMenuItem.Item telegyouArchItem;",
        1,
    )
    # пункт в подменю рядом с «Уведомлять об удалении/изменении»
    a2 = to_ascii(
        """                    org.telegram.messenger.TelegyouLang.t("Уведомлять об удалении/изменении")
            );
            if (currentChat != null && !currentChat.creator && !ChatObject.hasAdminRights(currentChat)) {"""
    )
    if ca_s.count(a2) != 1:
        raise SystemExit("096-archive: якорь подменю не найден")
    ca_s = ca_s.replace(
        a2,
        to_ascii(
            """                    org.telegram.messenger.TelegyouLang.t("Уведомлять об удалении/изменении")
            );
            telegyouArchItem = headerItem.lazilyAddSubItem(
                    0x7e21,
                    R.drawable.msg_archive,
                    org.telegram.messenger.TelegyouLang.t("Архив удалённых и изменений")
            );
            if (currentChat != null && !currentChat.creator && !ChatObject.hasAdminRights(currentChat)) {"""
        ),
        1,
    )
    # обработчик пункта
    a3 = "                } else if (id == translate) {"
    if ca_s.count(a3) != 1:
        raise SystemExit("096-archive: якорь обработчика не найден")
    ca_s = ca_s.replace(
        a3,
        to_ascii(
            """                } else if (id == 0x7e21) {
                    TelegyouArchiveFragment archive = new TelegyouArchiveFragment();
                    archive.setDialog(getDialogId());
                    presentFragment(archive);
                } else if (id == translate) {"""
        ),
        1,
    )
    open(ca, "w", encoding="utf-8").write(ca_s)
    print("archive-link: пункт в меню ⋮ чата подключён")
else:
    print("archive-link: ChatActivity уже обновлён")
PY
echo "archive-link: готово"

# ---------- вход в архив поиском: «архив» / «archive» в поиске списка чатов ----------
python3 - <<'PY'
p = "TMessagesProj/src/main/java/org/telegram/ui/DialogsActivity.java"
s = open(p, encoding="utf-8").read()
old = '''    public void setSearchString(String string) {
        searchString = string;
    }'''
new = '''    public void setSearchString(String string) {
        searchString = string;
        try {
            // Вход в скрытый архив поиском: ввёл «архив» — архив раскрывается в списке.
            if (string != null && !onlySelect && folderId == 0 && org.telegram.messenger.SharedConfig.archiveHidden) {
                String q = string.trim().toLowerCase(java.util.Locale.ROOT);
                if ("архив".equals(q) || "archive".equals(q)) {
                    org.telegram.messenger.SharedConfig.archiveHidden = false;
                    org.telegram.messenger.MessagesController.getGlobalMainSettings().edit().putBoolean("archiveHidden", false).apply();
                    org.telegram.messenger.NotificationCenter.getGlobalInstance().postNotificationName(org.telegram.messenger.NotificationCenter.dialogsNeedReload, true);
                    if (searchItem != null && searchItem.getSearchField() != null) {
                        searchItem.getSearchField().setText("");
                    }
                    android.widget.Toast.makeText(getContext(), org.telegram.messenger.TelegyouLang.t("Архив открыт"), android.widget.Toast.LENGTH_SHORT).show();
                }
            }
        } catch (Throwable ignored) {
        }
    }'''
if 'telegyou:archive-search-entry' in s:
    print("archive-search: уже есть")
else:
    assert s.count(old) == 1, "archive-search: якорь setSearchString не найден"
    s = s.replace(old, new.replace('// Вход', '// telegyou:archive-search-entry // Вход'), 1)
    open(p, "w", encoding="utf-8").write(s)
    print("archive-search: вход в архив по слову «архив» подключён")
PY
