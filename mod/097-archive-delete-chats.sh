#!/bin/bash
# 097-archive-delete-chats.sh — «Удалить все чаты» в меню (⋮) нативного Архива Телеграма.
# По прямой просьбе пользователя: кнопка живёт ТОЛЬКО там (Архив → три точки).
# «Удалить всё» из веб-списка и «Полного архива» убраны (078/095).
set -e
cd "$(dirname "$0")/.."

python3 - <<'PY'
F = 'TMessagesProj/src/main/java/org/telegram/ui/DialogsActivity.java'
h = open(F, encoding='utf-8').read()

if 'askDeleteAllArchivedChats' in h:
    print('097: пункт «Удалить все чаты» уже есть')
else:
    anchor = '''        if (isArchive()) {
            io.add(R.drawable.msg_customize, getString(R.string.ArchiveSettings), () -> presentFragment(new ArchiveSettingsActivity()));
            io.add(R.drawable.msg_help, getString(R.string.HowDoesItWork), this::showArchiveHelp);
            io.show();'''
    assert h.count(anchor) == 1, '097: якорь меню архива не найден (count=%d)' % h.count(anchor)
    item = '''        if (isArchive()) {
            io.add(R.drawable.msg_customize, getString(R.string.ArchiveSettings), () -> presentFragment(new ArchiveSettingsActivity()));
            io.add(R.drawable.msg_help, getString(R.string.HowDoesItWork), this::showArchiveHelp);
            io.add(R.drawable.msg_delete, org.telegram.messenger.TelegyouLang.t("Удалить все чаты"), this::askDeleteAllArchivedChats);
            io.show();'''
    h = h.replace(anchor, item, 1)

    method_anchor = '    private void showItemOptions() {'
    assert h.count(method_anchor) == 1, '097: showItemOptions anchor'
    method = '''    private void askDeleteAllArchivedChats() {
        final ArrayList<TLRPC.Dialog> archived = new ArrayList<>();
        for (TLRPC.Dialog d : getMessagesController().getAllDialogs()) {
            if (d.folder_id == 1 && !DialogObject.isFolderDialogId(d.id) && d.id != getUserConfig().getClientUserId()) {
                archived.add(d);
            }
        }
        if (archived.isEmpty()) {
            Toast.makeText(getContext(), org.telegram.messenger.TelegyouLang.t("Архив пуст"), Toast.LENGTH_SHORT).show();
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(org.telegram.messenger.TelegyouLang.t("Удалить все чаты?"));
        builder.setMessage(org.telegram.messenger.TelegyouLang.t("Все чаты из архива будут удалены: ты выйдешь из групп и каналов, а истории пропадут у тебя."));
        builder.setPositiveButton(org.telegram.messenger.TelegyouLang.t("Удалить"), (dialog, which) -> {
            for (int i = 0; i < archived.size(); i++) {
                TLRPC.Dialog d = archived.get(i);
                TLRPC.Chat chat = null;
                boolean isBot = false;
                if (d.id > 0) {
                    TLRPC.User user = getMessagesController().getUser(d.id);
                    isBot = user != null && user.bot;
                } else {
                    chat = getMessagesController().getChat(-d.id);
                }
                performDeleteOrClearDialogAction(delete, d.id, chat, isBot, false);
            }
        });
        builder.setNegativeButton(org.telegram.messenger.TelegyouLang.t("Отмена"), null);
        showDialog(builder.create());
    }

'''
    h = h.replace(method_anchor, method + method_anchor, 1)
    open(F, 'w', encoding='utf-8').write(h)
    print('097: в меню (⋮) Архива добавлено «Удалить все чаты» (с подтверждением)')

# контроль: кнопок «Удалить всё» в других местах больше нет
web = open('TMessagesProj/src/main/assets/telegyou/index.html', encoding='utf-8').read()
assert 'arch-clear' not in web and 'askClearArchive' not in web, '097: веб-кнопка «Удалить всё» осталась'
nat = open('mod/java/TelegyouArchiveFragment.java', encoding='utf-8').read()
assert 'deleteAllButton' not in nat and 'askClear' not in nat, '097: «Удалить всё» в Полном архиве остался'
print('097: «Удалить всё» убрано из веб-списка и Полного архива — проверено')
PY
