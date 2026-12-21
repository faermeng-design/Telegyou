#!/bin/bash
# Telegyou (запрос 12):
#  - окошко «Выполнен квест» (Material 3) и квест «Добро пожаловать в Telegyou» при входе;
#  - кнопка «Квесты» (кубок) в шапке своего профиля, «Стрик» в меню профиля собеседника;
#  - самолётик стрика у имени в списке чатов;
#  - метка «🧩 Плагин» у файлов плагинов в чатах;
#  - сообщение «тестовая функция» при входе в «Плагины» (TelegyouNotice).
set -e
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import to_ascii, install

B = "TMessagesProj/src/main/java/org/telegram/"
install("TelegyouQuestToast.java", B + "ui/")
install("TelegyouNotice.java", B + "ui/")


def patch(path, anchor, new, what, marker, count=1):
    p = B + path
    try:
        s = open(p, encoding="utf-8").read()
    except FileNotFoundError:
        print("WARNING req12: нет файла " + path)
        return
    if marker in s:
        print("req12: уже есть: " + what)
        return
    if s.count(anchor) != count:
        print("WARNING req12: место не найдено (%s), найдено %d" % (what, s.count(anchor)))
        return
    s = s.replace(anchor, to_ascii(new), 1)
    open(p, "w", encoding="utf-8").write(s)
    print("req12: " + what)


# 1. Вход в Telegyou -> квест, проверка стриков
patch("ui/LaunchActivity.java",
      "        try { org.telegram.messenger.TelegyouTheme.touch(); } catch (Throwable ignored) {}\n",
      "        try { org.telegram.messenger.TelegyouTheme.touch(); } catch (Throwable ignored) {}\n"
      "        try { org.telegram.messenger.TelegyouQuests.onAppOpen(); } catch (Throwable ignored) {} // telegyou:questopen\n"
      "        try { org.telegram.messenger.Utilities.globalQueue.postRunnable(org.telegram.messenger.TelegyouStreak::tickAll); } catch (Throwable ignored) {}\n",
      "квест «вход» и проверка стриков", "telegyou:questopen")

# 2. Профиль: кубок «Квесты» в шапке своего профиля
patch("ui/ProfileActivity.java",
      "        if (myProfile) {\n            editItem = menu.addItem(edit_profile, R.drawable.group_edit_profile);\n",
      "        if (myProfile) { // telegyou:questbtn\n"
      "            ActionBarMenuItem questItem = menu.addItem(0x7e30, TelegyouQuestToast.profileIcon());\n"
      "            questItem.setContentDescription(org.telegram.messenger.TelegyouLang.t(\"Квесты\"));\n"
      "        }\n"
      "        if (myProfile) {\n            editItem = menu.addItem(edit_profile, R.drawable.group_edit_profile);\n",
      "кнопка «Квесты» в профиле", "telegyou:questbtn")
patch("ui/ProfileActivity.java",
      "                } else if (id == edit_profile) {\n",
      "                } else if (id == 0x7e30) { // telegyou:questopenbtn\n"
      "                    presentFragment(new TelegyouQuestsFragment());\n"
      "                } else if (id == 0x7e31) {\n"
      "                    presentFragment(new TelegyouStreakFragment(userId));\n"
      "                } else if (id == edit_profile) {\n",
      "открытие квестов и стрика из профиля", "telegyou:questopenbtn")
patch("ui/ProfileActivity.java",
      "        otherItem.removeAllSubItems();\n        animatingItem = null;\n",
      "        otherItem.removeAllSubItems();\n        animatingItem = null;\n"
      "        try { // telegyou:streakmenu\n"
      "            if (userId != 0 && !myProfile && userId != getUserConfig().getClientUserId() && org.telegram.messenger.TelegyouStreak.get(userId) != null) {\n"
      "                org.telegram.ui.ActionBar.ActionBarMenuSubItem streakItem = otherItem.addSubItem(0x7e31, R.drawable.msg_send, org.telegram.messenger.TelegyouLang.t(\"Стрик\") + \" · \" + org.telegram.messenger.TelegyouStreak.badgeDays(userId));\n"
      "                streakItem.setIconColor(org.telegram.messenger.TelegyouStreak.planeColor(org.telegram.messenger.TelegyouStreak.badgeDays(userId)));\n"
      "                streakItem.getImageView().setBackground(org.telegram.ui.TelegyouUi.round(0xCC272332, 16));\n"
      "            }\n"
      "        } catch (Throwable ignored) {}\n",
      "пункт «Стрик» в меню профиля", "telegyou:streakmenu")

# 3. Огонёк стрика у имени в списке чатов
patch("ui/Cells/DialogCell.java",
      "                        nameString = AndroidUtilities.escape(UserObject.getUserName(user));\n",
      "                        nameString = AndroidUtilities.escape(UserObject.getUserName(user));\n"
      "                        nameString = org.telegram.messenger.TelegyouStreak.decorateName(currentDialogId, nameString); // telegyou:streakname\n",
      "огонёк стрика у имени", "telegyou:streakname")

# 4. Метка «🧩 Плагин» у файлов плагинов в чате
patch("ui/Cells/ChatMessageCell.java",
      "            docTitleLayout = StaticLayoutEx.createStaticLayout(name, Theme.chat_docNamePaint, maxWidth, Layout.Alignment.ALIGN_NORMAL, 1.0f, 0.0f, false, TextUtils.TruncateAt.MIDDLE, maxWidth, 2, false);\n",
      "            final boolean tgPlugin = org.telegram.messenger.TelegyouPluginOpen.isPlugin(name); // telegyou:pluginlabel\n"
      "            docTitleLayout = StaticLayoutEx.createStaticLayout(name, Theme.chat_docNamePaint, maxWidth, Layout.Alignment.ALIGN_NORMAL, 1.0f, 0.0f, false, TextUtils.TruncateAt.MIDDLE, maxWidth, 2, false);\n",
      "метка плагина: определение", "telegyou:pluginlabel")
patch("ui/Cells/ChatMessageCell.java",
      "            infoWidth = Math.min(maxWidth - dp(30), (int) Math.ceil(Theme.chat_infoPaint.measureText(\"000.0 mm / \" + AndroidUtilities.formatFileSize(documentAttach.size))));\n"
      "            CharSequence str2 = TextUtils.ellipsize(str, Theme.chat_infoPaint, infoWidth, TextUtils.TruncateAt.END);\n",
      "            infoWidth = Math.min(maxWidth - dp(30), (int) Math.ceil(Theme.chat_infoPaint.measureText(\"000.0 mm / \" + AndroidUtilities.formatFileSize(documentAttach.size))));\n"
      "            CharSequence str2;\n"
      "            if (tgPlugin) { // telegyou:pluginlabel2\n"
      "                CharSequence lab = org.telegram.messenger.TelegyouPluginOpen.label(AndroidUtilities.formatFileSize(documentAttach.size), Theme.chat_infoPaint.getFontMetricsInt());\n"
      "                infoWidth = Math.max(infoWidth, Math.min(maxWidth - dp(30), (int) Math.ceil(Theme.chat_infoPaint.measureText(lab, 0, lab.length())) + dp(4)));\n"
      "                str2 = TextUtils.ellipsize(lab, Theme.chat_infoPaint, infoWidth, TextUtils.TruncateAt.END);\n"
      "            } else\n"
      "            str2 = TextUtils.ellipsize(str, Theme.chat_infoPaint, infoWidth, TextUtils.TruncateAt.END);\n",
      "метка «Плагин» у файла в чате", "telegyou:pluginlabel2")
PY
echo "req12: готово"
