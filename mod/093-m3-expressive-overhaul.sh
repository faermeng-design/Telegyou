#!/bin/bash
# Telegyou: полный Material 3 Expressive по всему приложению
# (настройки Telegram, списки, меню, диалоги, bottom sheets, приветственный экран, регистрация, FAB).
set -e
python3 - <<'PY'
B = "TMessagesProj/src/main/java/org/telegram/ui/"

# 1) ActionBarPopupWindowLayout: скругление 24dp и тональная поверхность M3 Expressive
p = B + "ActionBar/ActionBarPopupWindow.java"
s = open(p, encoding="utf-8").read()
a = "            setWillNotDraw(false);\n"
if "TelegyouExpressive.stylePopup" not in s and a in s:
    s = s.replace(a, a + "            org.telegram.messenger.TelegyouExpressive.stylePopup(this); // telegyou:m3e\n", 1)
    open(p, "w", encoding="utf-8").write(s)
    print("m3e: ActionBarPopupWindow стилизован")

# 2) AlertDialog: скругление 28dp и тональный контейнер M3 Expressive
p = B + "ActionBar/AlertDialog.java"
s = open(p, encoding="utf-8").read()
a = "        final boolean hasButtons = positiveButtonText != null"
if "TelegyouExpressive.styleDialog" not in s and a in s:
    s = s.replace(a, "        if (containerView != null) org.telegram.messenger.TelegyouExpressive.styleDialog(containerView); // telegyou:m3e\n" + a, 1)
    open(p, "w", encoding="utf-8").write(s)
    print("m3e: AlertDialog стилизован")

# 3) DialogsActivity: squircle FAB (20dp, primaryContainer)
p = B + "DialogsActivity.java"
s = open(p, encoding="utf-8").read()
a = "        contentView.addView(floatingButton3, FragmentFloatingButton.createDefaultLayoutParams());\n"
if "TelegyouExpressive.styleFab" not in s and a in s:
    s = s.replace(a, a + "        org.telegram.messenger.TelegyouExpressive.styleFab(floatingButton3); // telegyou:m3e\n        org.telegram.messenger.TelegyouExpressive.styleFab(floatingButtonStories); // telegyou:m3e\n", 1)
    open(p, "w", encoding="utf-8").write(s)
    print("m3e: DialogsActivity FAB стилизован")

# 4) Theme.getColor: глобальные роли цветов Material You / M3 Expressive
p = B + "ActionBar/Theme.java"
s = open(p, encoding="utf-8").read()
a = "        return getColorFromTable(currentColors, key, isDefault);\n"
if "TelegyouExpressive.colorForKey" not in s and s.count(a) == 1:
    s = s.replace(a, "        return org.telegram.messenger.TelegyouExpressive.colorForKey(key, getColorFromTable(currentColors, key, isDefault)); // telegyou:m3e\n", 1)
    open(p, "w", encoding="utf-8").write(s)
    print("m3e: Theme.getColor подключён")

# 5) RecyclerListView: сегментированные карточки M3 Expressive во всех настройках и меню
p = B + "Components/RecyclerListView.java"
s = open(p, encoding="utf-8").read()
a = "        ThemeBind.listGlowColor(this, Theme.key_actionBarDefault, resourcesProvider);\n"
if "TelegyouExpressive.attachUniversalList" not in s and s.count(a) == 1:
    s = s.replace(a, a + "        org.telegram.messenger.TelegyouExpressive.attachUniversalList(this); // telegyou:m3e\n", 1)
    open(p, "w", encoding="utf-8").write(s)
    print("m3e: RecyclerListView подключён")

# 6) BottomSheet: тональный контейнер с верхним скруглением 28dp
p = B + "ActionBar/BottomSheet.java"
s = open(p, encoding="utf-8").read()
a = "            containerView.setBackgroundDrawable(shadowDrawable);\n"
if "TelegyouExpressive.styleSheet" not in s and s.count(a) == 1:
    s = s.replace(a, a + "            org.telegram.messenger.TelegyouExpressive.styleSheet(containerView); // telegyou:m3e\n", 1)
    open(p, "w", encoding="utf-8").write(s)
    print("m3e: BottomSheet стилизован")

# 7) IntroActivity: приветственный экран в стиле Material You / M3 Expressive
p = B + "IntroActivity.java"
s = open(p, encoding="utf-8").read()
a = "        startMessagingButton.setPadding(dp(34), 0, dp(34), 0);\n"
if "TelegyouExpressive.styleIntroButton" not in s and s.count(a) == 1:
    s = s.replace(a, a + "        org.telegram.messenger.TelegyouExpressive.styleIntroButton(startMessagingButtonBackground, startMessagingButton); // telegyou:m3e\n", 1)
    open(p, "w", encoding="utf-8").write(s)
    print("m3e: IntroActivity стилизован")

# 8) LoginActivity: экран регистрации и входа (squircle FAB + M3 цвета)
p = B + "LoginActivity.java"
s = open(p, encoding="utf-8").read()
a = "        floatingButton = new FragmentFloatingButton(context, resourceProvider);\n"
if "TelegyouExpressive.styleFab" not in s and s.count(a) == 1:
    s = s.replace(a, a + "        org.telegram.messenger.TelegyouExpressive.styleFab(floatingButton); // telegyou:m3e\n", 1)
    open(p, "w", encoding="utf-8").write(s)
    print("m3e: LoginActivity стилизован")
PY
