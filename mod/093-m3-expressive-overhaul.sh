#!/bin/bash
# Telegyou: полный Material 3 Expressive по всему приложению
# (тумблеры с галочкой, split-track слайдеры, чипы папок, капсула поиска, PIN-клавиатура,
# настройки Telegram, списки, меню, диалоги, bottom sheets, приветственный экран, вход, 56dp squircle FAB).
set -e
python3 - <<'PY'
B = "TMessagesProj/src/main/java/org/telegram/ui/"


# Cache each target source file for this whole patch batch. The 42 patches
# touch only 17 files, so this avoids dozens of redundant disk reads/writes.
_file_cache = {}


def patch_once(rel, marker, old, new, label):
    p = B + rel
    if p not in _file_cache:
        with open(p, encoding="utf-8") as source:
            _file_cache[p] = source.read()
    s = _file_cache[p]
    if marker in s:
        print("m3e: уже готов — " + label)
        return
    count = s.count(old)
    if count != 1:
        raise SystemExit(f"ERROR m3e: якорь не найден ({label}, count={count}) в {rel}")
    _file_cache[p] = s.replace(old, new, 1)
    print("m3e: " + label)


def flush_patches():
    for path, content in _file_cache.items():
        with open(path, "w", encoding="utf-8") as target:
            target.write(content)




# 1) ActionBarPopupWindowLayout: скругление 24dp и чистая тональная поверхность M3 без жёсткой рамки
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

# 3) FragmentFloatingButton: настоящий 56dp squircle FAB (17dp) во всех экранах приложения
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
    "            setBackground(themedBackground = org.telegram.messenger.TelegyouExpressive.createFabBackground(this, dp(org.telegram.messenger.TelegyouExpressive.fabSizeDp()), color, pressedColor)); // telegyou:m3e\n",
    "FragmentFloatingButton squircle подключён",
)
patch_once(
    "Components/FragmentFloatingButton.java",
    "int s = org.telegram.messenger.TelegyouExpressive.fabSizeDp();",
    "    public static FrameLayout.LayoutParams createDefaultLayoutParams() {\n"
    "        return LayoutHelper.createFrame(48, 48,\n",
    "    public static FrameLayout.LayoutParams createDefaultLayoutParams() {\n"
    "        int s = org.telegram.messenger.TelegyouExpressive.fabSizeDp();\n"
    "        return LayoutHelper.createFrame(s, s,\n",
    "FragmentFloatingButton размер 56dp",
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

# 5) RecyclerListView: секции 24dp + сегментированные карточки (24dp внешние / 5dp внутренние)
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
    "roundRadius = Math.max(roundRadius, dp(24))",
    "        this.sectionRadius = roundRadius;\n",
    "        if (org.telegram.messenger.TelegyouExpressive.design()) { roundRadius = Math.max(roundRadius, dp(24)); } // telegyou:m3e\n"
    "        this.sectionRadius = roundRadius;\n",
    "RecyclerListView радиус секций 24dp",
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

# 8b) LoginActivity: unified M3 surfaces and expressive typography for country/phone entry.
patch_once(
    "LoginActivity.java",
    "TelegyouExpressive.styleLoginHeader",
    "            addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 32, 8, 32, 0));\n",
    "            addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 32, 8, 32, 0));\n"
    "            org.telegram.messenger.TelegyouExpressive.styleLoginHeader(titleView, subtitleView); // telegyou:m3e-login\n",
    "LoginActivity typography",
)
patch_once(
    "LoginActivity.java",
    "TelegyouExpressive.styleLoginContainer(countryOutlineView)",
    "            addView(countryOutlineView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 58, 16, 24, 16, 14));\n",
    "            addView(countryOutlineView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 58, 16, 24, 16, 14));\n"
    "            org.telegram.messenger.TelegyouExpressive.styleLoginContainer(countryOutlineView); // telegyou:m3e-login\n",
    "LoginActivity country field",
)
patch_once(
    "LoginActivity.java",
    "TelegyouExpressive.styleLoginContainer(phoneOutlineView)",
    "            addView(phoneOutlineView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 58, 16, 8, 16, 8));\n",
    "            addView(phoneOutlineView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 58, 16, 8, 16, 8));\n"
    "            org.telegram.messenger.TelegyouExpressive.styleLoginContainer(phoneOutlineView); // telegyou:m3e-login\n",
    "LoginActivity phone field",
)

# 8c) Two-step verification: same surface language as phone login.
patch_once(
    "TwoStepVerificationActivity.java",
    "TelegyouExpressive.styleLoginContainer(passwordOutlineView)",
    "        passwordOutlineView = new OutlineTextContainerView(context);\n",
    "        passwordOutlineView = new OutlineTextContainerView(context);\n"
    "        org.telegram.messenger.TelegyouExpressive.styleLoginContainer(passwordOutlineView); // telegyou:m3e-login\n",
    "Two-step password field",
)

# 8d) Login password and recovery-email steps share the same M3 field surface.
patch_once(
    "LoginActivity.java",
    "TelegyouExpressive.styleLoginContainer(outlineCodeField)",
    "            outlineCodeField = new OutlineTextContainerView(context);\n",
    "            outlineCodeField = new OutlineTextContainerView(context);\n"
    "            org.telegram.messenger.TelegyouExpressive.styleLoginContainer(outlineCodeField); // telegyou:m3e-login\n",
    "LoginActivity password field",
)
patch_once(
    "LoginActivity.java",
    "TelegyouExpressive.styleLoginContainer(emailOutlineView)",
    "            emailOutlineView = new OutlineTextContainerView(context);\n",
    "            emailOutlineView = new OutlineTextContainerView(context);\n"
    "            org.telegram.messenger.TelegyouExpressive.styleLoginContainer(emailOutlineView); // telegyou:m3e-login\n",
    "LoginActivity recovery email field",
)

# 9) Switch: переключатели Material 3 с расширяющимся кружком и галочкой внутри
patch_once(
    "Components/Switch.java",
    "TelegyouExpressive.drawM3Switch",
    "    protected void onDraw(Canvas canvas) {\n"
    "        if (getVisibility() != VISIBLE) {\n"
    "            return;\n"
    "        }\n",
    "    protected void onDraw(Canvas canvas) {\n"
    "        if (getVisibility() != VISIBLE) {\n"
    "            return;\n"
    "        }\n"
    "        if (iconDrawable == null && overrideColorProgress == 0 && org.telegram.messenger.TelegyouExpressive.drawM3Switch(this, canvas, getMeasuredWidth(), getMeasuredHeight(), progress, resourcesProvider != null ? resourcesProvider.isDark() : Theme.isCurrentThemeDark())) { return; } // telegyou:m3e\n",
    "Switch M3 с галочкой подключён",
)

# 10) SeekBarView: split-track слайдер M3 Expressive с вертикальной ручкой в зазоре
patch_once(
    "Components/SeekBarView.java",
    "TelegyouExpressive.drawM3Slider",
    "        float centerY = getMeasuredHeight() / 2f;\n"
    "        float left = selectorWidth / 2f, right = getMeasuredWidth() - selectorWidth / 2;\n",
    "        float centerY = getMeasuredHeight() / 2f;\n"
    "        float left = selectorWidth / 2f, right = getMeasuredWidth() - selectorWidth / 2;\n"
    "        if (!twoSided && bufferedProgress <= 0 && minProgress < 0 && org.telegram.messenger.TelegyouExpressive.drawM3Slider(canvas, left, right, centerY, left + thumbX, pressed)) { return; } // telegyou:m3e\n",
    "SeekBarView M3 split-track подключён",
)

# 11) FilterTabsView: индивидуальные таблетки-чипы M3 Expressive для папок чатов
patch_once(
    "Components/FilterTabsView.java",
    "TelegyouExpressive.drawFolderChips",
    "            final int y = listView.getTop() + listView.getMeasuredHeight() / 2 - dp(14);\n"
    "            selectorDrawable.setBounds((int) (indicatorX - dp(TAB_INTERNAL_PADDING) - add), y, (int) (indicatorX + indicatorWidth + dp(TAB_INTERNAL_PADDING) + add), y + dp(28));\n"
    "            selectorDrawable.setAlpha(31);\n"
    "            selectorDrawable.draw(canvas);\n",
    "            if (!org.telegram.messenger.TelegyouExpressive.drawFolderChips(canvas, listView, indicatorX, indicatorWidth, add, dp(TAB_INTERNAL_PADDING))) {\n"
    "                final int y = listView.getTop() + listView.getMeasuredHeight() / 2 - dp(14);\n"
    "                selectorDrawable.setBounds((int) (indicatorX - dp(TAB_INTERNAL_PADDING) - add), y, (int) (indicatorX + indicatorWidth + dp(TAB_INTERNAL_PADDING) + add), y + dp(28));\n"
    "                selectorDrawable.setAlpha(31);\n"
    "                selectorDrawable.draw(canvas);\n"
    "            } // telegyou:m3e\n",
    "FilterTabsView M3 чипы папок подключены",
)

# Opaque chips belong behind the tab labels. Keep Telegram's translucent
# selector above them when the custom design is disabled.
patch_once(
    "Components/FilterTabsView.java",
    "boolean materialFolders =",
    """        boolean result = super.drawChild(canvas, child, drawingTime);
        if (child == listView) {
            drawSelector(canvas);
        }""",
    """        boolean materialFolders = child == listView && org.telegram.messenger.TelegyouExpressive.design();
        if (materialFolders) drawSelector(canvas);
        boolean result = super.drawChild(canvas, child, drawingTime);
        if (child == listView && !materialFolders) drawSelector(canvas);""",
    "FilterTabsView M3 folder underlay",
)

# 12) FragmentSearchField: капсула поиска M3 Expressive (Hinted search bar)
patch_once(
    "Components/FragmentSearchField.java",
    "TelegyouExpressive.createSearchBackground",
    "        searchIcon.setColorFilter(getThemedColor(Theme.key_windowBackgroundWhiteBlackText, 0.6f), PorterDuff.Mode.MULTIPLY);\n"
    "        closeIcon.setColorFilter(getThemedColor(Theme.key_windowBackgroundWhiteBlackText, 0.6f), PorterDuff.Mode.MULTIPLY);\n",
    "        searchIcon.setColorFilter(getThemedColor(Theme.key_windowBackgroundWhiteBlackText, 0.6f), PorterDuff.Mode.MULTIPLY);\n"
    "        closeIcon.setColorFilter(getThemedColor(Theme.key_windowBackgroundWhiteBlackText, 0.6f), PorterDuff.Mode.MULTIPLY);\n"
    "        android.graphics.drawable.Drawable m3SearchBg = org.telegram.messenger.TelegyouExpressive.createSearchBackground(isDark, searchIcon, closeIcon); // telegyou:m3e\n"
    "        if (m3SearchBg != null) { bg = m3SearchBg; if (blurredBackgroundDrawable != null) blurredBackgroundDrawable.setRadius(dp(26)); }\n",
    "FragmentSearchField M3 капсула поиска подключена",
)

# 13) PasscodeView: клавиатура PIN-кода в стиле M3 Expressive (крупные тональные кружки и акцентные кнопки действий)
patch_once(
    "Components/PasscodeView.java",
    "TelegyouExpressive.surfaceContainerLow()",
    "            private void drawBackground(Canvas canvas) {\n",
    "            private void drawBackground(Canvas canvas) {\n"
    "                if (org.telegram.messenger.TelegyouExpressive.design()) { canvas.drawColor(org.telegram.messenger.TelegyouExpressive.surfaceContainerLow()); return; } // telegyou:m3e\n",
    "PasscodeView фон M3 подключён",
)
patch_once(
    "Components/PasscodeView.java",
    "TelegyouExpressive.stylePasscodeView",
    "        numbersTitleContainer.addView(subtitleView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 23, 0, 0));\n",
    "        numbersTitleContainer.addView(subtitleView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 23, 0, 0));\n"
    "        org.telegram.messenger.TelegyouExpressive.stylePasscodeView(null, titleView, subtitleView); // telegyou:m3e\n",
    "PasscodeView заголовки M3 подключены",
)
patch_once(
    "Components/PasscodeView.java",
    "TelegyouExpressive.stylePasscodeButton",
    "            frameLayout.setId(ids[a]);\n",
    "            frameLayout.setId(ids[a]);\n"
    "            org.telegram.messenger.TelegyouExpressive.stylePasscodeButton(frameLayout, a); // telegyou:m3e\n",
    "PasscodeView кнопки M3 подключены",
)

# 14) DialogsActivity: rounded M3 cards for the actual chat list (folder navigation itself is untouched).
patch_once(
    "DialogsActivity.java",
    "TelegyouExpressive.attachDialogs(viewPage.listView)",
    "            viewPage.listView = new DialogsRecyclerView(context, viewPage);\n",
    "            viewPage.listView = new DialogsRecyclerView(context, viewPage);\n"
    "            org.telegram.messenger.TelegyouExpressive.attachDialogs(viewPage.listView); // telegyou:m3e-dialogs\n",
    "DialogsActivity chat cards",
)

# 15) ChatActivity: tonal conversation canvas and matching top app bar.
patch_once(
    "ChatActivity.java",
    "TelegyouExpressive.styleChatBackground(contentView)",
    "        fragmentView = contentView = new ChatActivityFragmentView(context, parentLayout);\n",
    "        fragmentView = contentView = new ChatActivityFragmentView(context, parentLayout);\n"
    "        org.telegram.messenger.TelegyouExpressive.styleChatBackground(contentView); // telegyou:m3e-chat\n"
    "        org.telegram.messenger.TelegyouExpressive.styleChatHeader(actionBar); // telegyou:m3e-chat\n",
    "ChatActivity surfaces",
)


# 16) Composer uses the shared theme colors; preserve its native background and padding.

# 17) LoginActivity: consistent M3 Expressive typography across every authentication step.
patch_once(
    "LoginActivity.java",
    "telegyou:m3e-login-password-header",
    "            confirmTextView.setText(getString(R.string.LoginPasswordTextShort));\n"
    "            addView(confirmTextView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 12, 8, 12, 0));\n",
    "            confirmTextView.setText(getString(R.string.LoginPasswordTextShort));\n"
    "            addView(confirmTextView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 12, 8, 12, 0));\n"
    "            org.telegram.messenger.TelegyouExpressive.styleLoginHeader(titleView, confirmTextView); // telegyou:m3e-login-password-header\n",
    "LoginActivity password typography",
)
patch_once(
    "LoginActivity.java",
    "telegyou:m3e-login-email-header",
    "            subtitleView.setText(getString(R.string.AddEmailSubtitle));\n"
    "            addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 32, 8, 32, 0));\n",
    "            subtitleView.setText(getString(R.string.AddEmailSubtitle));\n"
    "            addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 32, 8, 32, 0));\n"
    "            org.telegram.messenger.TelegyouExpressive.styleLoginHeader(titleView, subtitleView); // telegyou:m3e-login-email-header\n",
    "LoginActivity email typography",
)
patch_once(
    "LoginActivity.java",
    "telegyou:m3e-login-email-code-header",
    "            addView(confirmTextView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 24, 8, 24, 0));\n",
    "            addView(confirmTextView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 24, 8, 24, 0));\n"
    "            org.telegram.messenger.TelegyouExpressive.styleLoginHeader(titleView, confirmTextView); // telegyou:m3e-login-email-code-header\n",
    "LoginActivity email code typography",
)
patch_once(
    "LoginActivity.java",
    "telegyou:m3e-login-restore-code-header",
    "            confirmTextView.setText(getString(R.string.RestoreEmailSentInfo));\n"
    "            addView(confirmTextView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 12, 8, 12, 0));\n",
    "            confirmTextView.setText(getString(R.string.RestoreEmailSentInfo));\n"
    "            addView(confirmTextView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 12, 8, 12, 0));\n"
    "            org.telegram.messenger.TelegyouExpressive.styleLoginHeader(titleView, confirmTextView); // telegyou:m3e-login-restore-code-header\n",
    "LoginActivity restore code typography",
)
patch_once(
    "LoginActivity.java",
    "telegyou:m3e-login-new-password-header",
    "            addView(confirmTextView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 8, 6, 8, 16));\n",
    "            addView(confirmTextView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 8, 6, 8, 16));\n"
    "            org.telegram.messenger.TelegyouExpressive.styleLoginHeader(titleTextView, confirmTextView); // telegyou:m3e-login-new-password-header\n",
    "LoginActivity new password typography",
)
patch_once(
    "LoginActivity.java",
    "telegyou:m3e-login-register-header",
    "            addView(descriptionTextView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 8, 6, 8, 0));\n",
    "            addView(descriptionTextView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 8, 6, 8, 0));\n"
    "            org.telegram.messenger.TelegyouExpressive.styleLoginHeader(titleTextView, descriptionTextView); // telegyou:m3e-login-register-header\n",
    "LoginActivity registration typography",
)
patch_once(
    "TwoStepVerificationActivity.java",
    "telegyou:m3e-two-step-header",
    "        linearLayout.addView(subtitleTextView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 42, 8, 42, 0));\n",
    "        linearLayout.addView(subtitleTextView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 42, 8, 42, 0));\n"
    "        org.telegram.messenger.TelegyouExpressive.styleLoginHeader(titleTextView, subtitleTextView); // telegyou:m3e-two-step-header\n",
    "Two-step verification typography",
)

# 18) IntroActivity: keep the button shimmer on vsync only while the view is visible.
patch_once(
    "IntroActivity.java",
    "telegyou:m3e-intro-animation",
    "                cellFlickerDrawable.draw(canvas, AndroidUtilities.rectTmp, getMeasuredHeight() / 2f, null);\n"
    "                invalidate();\n",
    "                cellFlickerDrawable.draw(canvas, AndroidUtilities.rectTmp, getMeasuredHeight() / 2f, null);\n"
    "                if (isShown()) postInvalidateOnAnimation(); // telegyou:m3e-intro-animation\n",
    "IntroActivity lifecycle-aware shimmer",
)



# 19) LoginActivity: M3 surfaces for new-password and registration fields.
patch_once(
    "LoginActivity.java",
    "telegyou:m3e-login-new-password-field",
    "                OutlineTextContainerView outlineField = new OutlineTextContainerView(context);\n"
    "                outlineFields[a] = outlineField;\n",
    "                OutlineTextContainerView outlineField = new OutlineTextContainerView(context);\n"
    "                outlineFields[a] = outlineField;\n"
    "                org.telegram.messenger.TelegyouExpressive.styleLoginContainer(outlineField); // telegyou:m3e-login-new-password-field\n",
    "LoginActivity new password fields",
)
patch_once(
    "LoginActivity.java",
    "telegyou:m3e-login-first-name-field",
    "            firstNameOutlineView = new OutlineTextContainerView(context);\n",
    "            firstNameOutlineView = new OutlineTextContainerView(context);\n"
    "            org.telegram.messenger.TelegyouExpressive.styleLoginContainer(firstNameOutlineView); // telegyou:m3e-login-first-name-field\n",
    "LoginActivity first name field",
)
patch_once(
    "LoginActivity.java",
    "telegyou:m3e-login-last-name-field",
    "            lastNameOutlineView = new OutlineTextContainerView(context);\n",
    "            lastNameOutlineView = new OutlineTextContainerView(context);\n"
    "            org.telegram.messenger.TelegyouExpressive.styleLoginContainer(lastNameOutlineView); // telegyou:m3e-login-last-name-field\n",
    "LoginActivity last name field",
)
patch_once(
    "LoginActivity.java",
    "telegyou:m3e-login-reset-header",
    "            innerLinearLayout.addView(confirmTextView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 12, 8, 12, 0));\n",
    "            innerLinearLayout.addView(confirmTextView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 12, 8, 12, 0));\n"
    "            org.telegram.messenger.TelegyouExpressive.styleLoginHeader(titleView, confirmTextView); // telegyou:m3e-login-reset-header\n",
    "LoginActivity reset account typography",
)

# 20) PasscodeView: expressive digit and dot styling while preserving the native morph state machine.
patch_once(
    "Components/PasscodeView.java",
    "telegyou:m3e-passcode-digits",
    "                characterTextViews.add(textView);\n",
    "                characterTextViews.add(textView);\n"
    "                org.telegram.messenger.TelegyouExpressive.stylePasscodeCharacter(textView, false); // telegyou:m3e-passcode-digits\n",
    "PasscodeView digit typography",
)
patch_once(
    "Components/PasscodeView.java",
    "telegyou:m3e-passcode-dots",
    "                dotTextViews.add(textView);\n",
    "                dotTextViews.add(textView);\n"
    "                org.telegram.messenger.TelegyouExpressive.stylePasscodeCharacter(textView, true); // telegyou:m3e-passcode-dots\n",
    "PasscodeView dot typography",
)



# 21) ChatAttachAlert: unify the media picker with the same expressive sheet surface.
# The picker keeps its own layout, selection, camera and gesture behavior.
# 22) ProfileActivity: expressive name hierarchy and a tonal status chip.
# The avatar/story transition, profile actions and scrolling geometry stay untouched.
patch_once(
    "ProfileActivity.java",
    "telegyou:m3e-profile-name",
    "        nameTextView.setTypeface(AndroidUtilities.bold());\n",
    "        nameTextView.setTypeface(AndroidUtilities.bold());\n"
    "        if (org.telegram.messenger.TelegyouExpressive.design()) {\n"
    "            nameTextView.setTextSizePx(dp(20));\n"
    "            nameTextView.setTypeface(android.graphics.Typeface.create(\"sans-serif-medium\", android.graphics.Typeface.NORMAL));\n"
    "        } // telegyou:m3e-profile-name\n",
    "ProfileActivity expressive name hierarchy",
)
patch_once(
    "ProfileActivity.java",
    "telegyou:m3e-profile-status",
    "        onlineTextView.setPadding(AndroidUtilities.dp(4), AndroidUtilities.dp(2), AndroidUtilities.dp(4), AndroidUtilities.dp(2));\n",
    "        onlineTextView.setPadding(AndroidUtilities.dp(4), AndroidUtilities.dp(2), AndroidUtilities.dp(4), AndroidUtilities.dp(2));\n"
    "        if (org.telegram.messenger.TelegyouExpressive.design()) {\n"
    "            onlineTextView.setTextSizePx(dp(14));\n"
    "            android.graphics.drawable.GradientDrawable statusBg = new android.graphics.drawable.GradientDrawable();\n"
    "            statusBg.setColor(org.telegram.messenger.TelegyouExpressive.surfaceContainerHigh());\n"
    "            statusBg.setCornerRadius(dp(14));\n"
    "            onlineTextView.setBackground(statusBg);\n"
    "            onlineTextView.setPadding(dp(9), dp(4), dp(9), dp(4));\n"
    "        } // telegyou:m3e-profile-status\n",
    "ProfileActivity tonal status chip",
)

# Attachment sheet owns its background and clipping; retain native geometry.

# 23) HeaderCell: M3 Expressive section-label typography for profile and settings sections.
# Only the header label is retuned; row geometry, accessibility heading and animated variants stay intact.
patch_once(
    "Cells/HeaderCell.java",
    "telegyou:m3e-section-header",
    "            ThemeBind.textColor(textView, textColorKey, resourcesProvider);\n"
    "            textView.setTag(textColorKey);\n",
    "            ThemeBind.textColor(textView, textColorKey, resourcesProvider);\n"
    "            if (org.telegram.messenger.TelegyouExpressive.design()) {\n"
    "                textView.setTextColor(org.telegram.messenger.TelegyouExpressive.onSurfaceVariant(Theme.isCurrentThemeDark()));\n"
    "                textView.setTypeface(android.graphics.Typeface.create(\"sans-serif-medium\", android.graphics.Typeface.NORMAL));\n"
    "                textView.setLetterSpacing(0.035f);\n"
    "            } // telegyou:m3e-section-header\n"
    "            textView.setTag(textColorKey);\n",
    "HeaderCell M3 section typography",
)

flush_patches()
print(f"m3e: пакетно записано файлов — {len(_file_cache)}")

PY

