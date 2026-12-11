#!/bin/bash
# Telegyou: полный Material 3 Expressive по всему приложению
# (настройки Telegram, списки, меню, диалоги, bottom sheets, приветственный экран, регистрация, FAB).
set -e
python3 - <<'PY'
B = "TMessagesProj/src/main/java/org/telegram/ui/"


def patch_once(rel, marker, old, new, label):
    p = B + rel
    s = open(p, encoding="utf-8").read()
    if marker in s:
        print("m3e: уже готов — " + label)
        return
    if s.count(old) != 1:
        raise SystemExit(f"ERROR m3e: якорь не найден ({label}, count={s.count(old)}) в {rel}")
    s = s.replace(old, new, 1)
    open(p, "w", encoding="utf-8").write(s)
    print("m3e: " + label)


# 1) ActionBarPopupWindowLayout: скругление 22dp и тональная поверхность M3 с учётом анимации масштаба и bgPaddings
patch_once(
    "ActionBar/ActionBarPopupWindow.java",
    "TelegyouExpressive.drawPopupBackground",
    "                    backgroundDrawable.setBounds(AndroidUtilities.rectTmp2);\n"
    "                    backgroundDrawable.draw(canvas);\n",
    "                    backgroundDrawable.setBounds(AndroidUtilities.rectTmp2);\n"
    "                    if (!org.telegram.messenger.TelegyouExpressive.drawPopupBackground(canvas, AndroidUtilities.rectTmp2, bgPaddings)) backgroundDrawable.draw(canvas); // telegyou:m3e\n",
    "ActionBarPopupWindow стилизован",
)

# 2) AlertDialog: скругление 28dp и тональный контейнер M3 Expressive (не трогает круглые спиннеры)
patch_once(
    "ActionBar/AlertDialog.java",
    "TelegyouExpressive.styleDialog",
    "                containerView.setBackground(shadowDrawable);\n\n"
    "                containerView.setOutlineProvider(ViewOutlineProviderImpl.boundsWithPaddingRoundRect(dp(8), dp(20)));\n",
    "                containerView.setBackground(shadowDrawable);\n"
    "                org.telegram.messenger.TelegyouExpressive.styleDialog(containerView, dp(8)); // telegyou:m3e\n\n"
    "                containerView.setOutlineProvider(ViewOutlineProviderImpl.boundsWithPaddingRoundRect(dp(8), dp(org.telegram.messenger.TelegyouExpressive.design() ? 28 : 20)));\n",
    "AlertDialog стилизован",
)

# 3) FragmentFloatingButton: настоящий squircle FAB (16dp) во всех экранах приложения (список чатов, контакты, вход)
patch_once(
    "Components/FragmentFloatingButton.java",
    "TelegyouExpressive.createFabBackground",
    "            if (recolorBackground) {\n"
    "                if (color != themedBackgroundColor || pressedColor != themedBackgroundPressedColor) {\n"
    "                    themedBackgroundColor = color;\n"
    "                    themedBackgroundPressedColor = pressedColor;\n"
    "                    Theme.setSelectorDrawableColor(themedBackground, color, false);\n"
    "                    Theme.setSelectorDrawableColor(themedBackground, pressedColor, true);\n"
    "                    themedBackground.invalidateSelf();\n"
    "                }\n"
    "            } else {\n"
    "                themedBackgroundColor = color;\n"
    "                themedBackgroundPressedColor = pressedColor;\n"
    "                setBackground(themedBackground = Theme.createSimpleSelectorCircleDrawable(dp(48), color, pressedColor));\n"
    "            }\n",
    "            themedBackgroundColor = color;\n"
    "            themedBackgroundPressedColor = pressedColor;\n"
    "            setBackground(themedBackground = org.telegram.messenger.TelegyouExpressive.createFabBackground(this, dp(48), color, pressedColor)); // telegyou:m3e\n",
    "FragmentFloatingButton squircle подключён",
)

# 4) DialogsActivity: squircle FAB
patch_once(
    "DialogsActivity.java",
    "TelegyouExpressive.styleFab",
    "        contentView.addView(floatingButton3, FragmentFloatingButton.createDefaultLayoutParams());\n",
    "        contentView.addView(floatingButton3, FragmentFloatingButton.createDefaultLayoutParams());\n"
    "        org.telegram.messenger.TelegyouExpressive.styleFab(floatingButton3); // telegyou:m3e\n",
    "DialogsActivity FAB стилизован",
)

# 5) RecyclerListView: секции 22dp с контуром M3 + сегментированные карточки для обычных списков
patch_once(
    "Components/RecyclerListView.java",
    "TelegyouExpressive.attachUniversalList",
    "        ThemeBind.listGlowColor(this, Theme.key_actionBarDefault, resourcesProvider);\n",
    "        ThemeBind.listGlowColor(this, Theme.key_actionBarDefault, resourcesProvider);\n"
    "        org.telegram.messenger.TelegyouExpressive.attachUniversalList(this); // telegyou:m3e\n",
    "RecyclerListView карточки подключены",
)
patch_once(
    "Components/RecyclerListView.java",
    "roundRadius = Math.max(roundRadius, dp(22))",
    "        this.sectionRadius = roundRadius;\n",
    "        if (org.telegram.messenger.TelegyouExpressive.design()) { roundRadius = Math.max(roundRadius, dp(22)); } // telegyou:m3e\n"
    "        this.sectionRadius = roundRadius;\n",
    "RecyclerListView радиус секций 22dp",
)
patch_once(
    "Components/RecyclerListView.java",
    "TelegyouExpressive.drawSectionStroke",
    "            sectionBackgroundPath.addRoundRect(rect, radii, Path.Direction.CW);\n"
    "            canvas.drawPath(sectionBackgroundPath, sectionBackgroundPaint);\n"
    "        }\n"
    "    }\n",
    "            sectionBackgroundPath.addRoundRect(rect, radii, Path.Direction.CW);\n"
    "            canvas.drawPath(sectionBackgroundPath, sectionBackgroundPaint);\n"
    "        }\n"
    "        org.telegram.messenger.TelegyouExpressive.drawSectionStroke(canvas, rect, topRadius, bottomRadius, alpha); // telegyou:m3e\n"
    "    }\n",
    "RecyclerListView контур секций M3",
)

# 6) BottomSheet: тональный контейнер с верхним скруглением 28dp и точным отступом тени
patch_once(
    "ActionBar/BottomSheet.java",
    "TelegyouExpressive.styleSheet",
    "            containerView.setBackgroundDrawable(shadowDrawable);\n",
    "            containerView.setBackgroundDrawable(shadowDrawable);\n"
    "            org.telegram.messenger.TelegyouExpressive.styleSheet(containerView, backgroundPaddingLeft, backgroundPaddingTop); // telegyou:m3e\n",
    "BottomSheet стилизован",
)

# 7) IntroActivity: приветственный экран в стиле Material You / M3 Expressive
patch_once(
    "IntroActivity.java",
    "TelegyouExpressive.styleIntroButton",
    "        startMessagingButton.setPadding(dp(34), 0, dp(34), 0);\n",
    "        startMessagingButton.setPadding(dp(34), 0, dp(34), 0);\n"
    "        org.telegram.messenger.TelegyouExpressive.styleIntroButton(startMessagingButtonBackground, startMessagingButton); // telegyou:m3e\n",
    "IntroActivity стилизован",
)

# 8) LoginActivity: экран регистрации и входа (squircle FAB)
patch_once(
    "LoginActivity.java",
    "TelegyouExpressive.styleFab",
    "        floatingButton = new FragmentFloatingButton(context, resourceProvider);\n",
    "        floatingButton = new FragmentFloatingButton(context, resourceProvider);\n"
    "        org.telegram.messenger.TelegyouExpressive.styleFab(floatingButton); // telegyou:m3e\n",
    "LoginActivity стилизован",
)
PY
