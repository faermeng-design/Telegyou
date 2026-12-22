#!/bin/bash
# Telegyou: баннер профиля, языки, «кто печатает», исправления страниц мода.
set -e
python3 - <<'PY'
import os, sys
sys.path.insert(0, "mod")
from _ascii import to_ascii, install
B = "TMessagesProj/src/main/java/org/telegram/"

for n in ("TelegyouProfileBanner.java", "TelegyouBannerNet.java", "TelegyouBannerVideo.java", "TelegyouTranslate.java"):
    install(n, B + "messenger/")
for n in ("TelegyouKit.java", "TelegyouBannerFragment.java", "TelegyouProfileBannerFragment.java", "TelegyouInventoryFragment.java", "TelegyouTyping.java",
          "TelegyouTypingFragment.java", "TelegyouLanguageFragment.java"):
    install(n, B + "ui/")

os.makedirs("TMessagesProj/src/main/res/drawable", exist_ok=True)
open("TMessagesProj/src/main/res/drawable/telegyou_backpack.xml", "w", encoding="utf-8").write(open("mod/res/telegyou_backpack.xml", encoding="utf-8").read())

def edit(path, old, new, what, count=1):
    s = open(B + path, encoding="utf-8").read()
    old, new = to_ascii(old), to_ascii(new)
    if new and new in s:
        print("v2: уже есть:", what)
        return
    if s.count(old) < 1:
        print("WARNING v2: место не найдено (%s)" % what)
        return
    s = s.replace(old, new, count)
    open(B + path, "w", encoding="utf-8").write(s)
    print("v2:", what)

def cut(path, start, end, new, what):
    """Заменить кусок от start до end (end остаётся)."""
    s = open(B + path, encoding="utf-8").read()
    start, end, new = to_ascii(start), to_ascii(end), to_ascii(new)
    a = s.find(start)
    b = s.find(end, a + len(start)) if a >= 0 else -1
    if a < 0 or b < 0:
        print("WARNING v2: место не найдено (%s)" % what)
        return
    s = s[:a] + new + s[b:]
    open(B + path, "w", encoding="utf-8").write(s)
    print("v2:", what)

# ---------- 1. Стрики (запрос 12: снова включены) ----------
# Старый значок-самолётик рисовался поверх времени (белые кружки) — убираем только его.
# Огонёк стрика теперь дописывается к имени в списке чатов (zz-...-req12.sh).
cut("ui/Cells/DialogCell.java", "            if (TelegyouStreak.pillActive(currentDialogId)) { // telegyou:streakpill",
    "            if (timeLayout != null && currentDialogFolderId == 0) {", "", "старый значок стрика в списке чатов")
edit("ui/Cells/DialogCell.java", "import org.telegram.messenger.TelegyouStreakPill;\n", "// telegyou: старый значок стрика убран\n", "импорт старого значка")

def drop_line(path, needle, what):
    s = open(B + path, encoding="utf-8").read()
    lines = s.split("\n")
    kept = [l for l in lines if needle not in l]
    if len(kept) == len(lines):
        print("WARNING v2: место не найдено (%s)" % what)
        return
    open(B + path, "w", encoding="utf-8").write("\n".join(kept))
    print("v2:", what)

drop_line("ui/TelegyouAdminFragment.java", "TelegyouTheme.bestStreak()", "старая строка «Стрик / лучший» в панели мода")

# ---------- 2. Страницы мода ----------
# тексты переводятся на выбранный язык
edit("ui/TelegyouUi.java", "        TextView t = new TextView(c);\n        t.setText(s);\n        t.setTextSize(sp);",
     "        TextView t = new TextView(c);\n        t.setText(org.telegram.messenger.TelegyouLang.t(s));\n        t.setTextSize(sp);", "перевод текстов")
# длинное значение справа сжимало заголовок в столбик — переносим его под заголовок
cut("ui/TelegyouUi.java", "    public static View arrowRow(", "        Icon ch = new Icon(c, CHEV, 0x80FFFFFF);",
    '''    public static View arrowRow(Context c, String title, String value, final OnClick click) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(20), dp(17), dp(16), dp(17));
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(text(c, title, 17, 0xFFFFFFFF, true));
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (value != null && value.length() > 0) {
            if (value.length() > 12) {
                TextView v = text(c, value, 13.5f, 0x99FFFFFF, false);
                v.setPadding(0, dp(5), 0, 0);
                col.addView(v);
            } else {
                TextView v = text(c, value, 15, withAlpha(TelegyouTheme.accent(), 255), true);
                LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                vp.leftMargin = dp(10);
                row.addView(v, vp);
            }
        }
''', "строки с длинным значением")
# прокрутка начинается под кнопкой «назад»: текст больше не заезжает на часы и гирлянду
edit("ui/TelegyouPage.java", "        root.addView(scroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));",
     "        FrameLayout.LayoutParams sl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);\n        sl.topMargin = AndroidUtilities.statusBarHeight + TelegyouUi.dp(64);\n        root.addView(scroll, sl);", "шапка страниц")
edit("ui/TelegyouPage.java", "        int top = AndroidUtilities.statusBarHeight + TelegyouUi.dp(66);",
     "        int top = TelegyouUi.dp(6);", "отступ страниц")

# предпросмотр цвета: аватарка вместо самолётика, ровные отступы
cut("ui/TelegyouLookFragment.java", "        TelegyouPlaneView plane = new TelegyouPlaneView(c);",
    "        LinearLayout.LayoutParams pp = TelegyouUi.matchWrap();",
    '''        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(TelegyouUi.dp(112), TelegyouUi.dp(112));
        ap.topMargin = TelegyouUi.dp(14);
        ap.bottomMargin = TelegyouUi.dp(16);
        prev.addView(TelegyouKit.avatar(c), ap);
        int on = TelegyouTheme.onAccent();
        prev.addView(TelegyouUi.text(c, "Telegyou", 30, on, true), TelegyouKit.wrap());
        TextView nm = TelegyouUi.text(c, TelegyouTheme.ACCENT_NAMES[TelegyouTheme.accentIndex()], 16, TelegyouUi.withAlpha(on, 200), true);
        nm.setPadding(0, TelegyouUi.dp(8), 0, TelegyouUi.dp(16));
        prev.addView(nm, TelegyouKit.wrap());
        TextView pill = TelegyouUi.text(c, "Так выглядит твой цвет", 15, on, true);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(TelegyouUi.dp(22), TelegyouUi.dp(12), TelegyouUi.dp(22), TelegyouUi.dp(12));
        pill.setBackground(TelegyouUi.round(TelegyouUi.withAlpha(on, 34), 22));
        LinearLayout.LayoutParams lpp = TelegyouKit.wrap();
        lpp.leftMargin = TelegyouUi.dp(20);
        lpp.rightMargin = TelegyouUi.dp(20);
        prev.addView(pill, lpp);
''', "предпросмотр цвета")

# вид удалённых: настоящий мини-чат вместо узкого пузыря
cut("ui/TelegyouMarksFragment.java", "        // ---- предпросмотр\n" if False else "        FrameLayout stage = new FrameLayout(c);",
    "        list.addView(stage);",
    '''        LinearLayout stage = new LinearLayout(c);
        stage.setOrientation(LinearLayout.VERTICAL);
        stage.setBackground(TelegyouUi.glass(26));
        stage.setPadding(TelegyouUi.dp(14), TelegyouUi.dp(18), TelegyouUi.dp(14), TelegyouUi.dp(18));
        LinearLayout.LayoutParams sp = TelegyouUi.matchWrap();
        sp.leftMargin = TelegyouUi.dp(16);
        sp.rightMargin = TelegyouUi.dp(16);
        stage.setLayoutParams(sp);

        stage.addView(demo(c, "Привет! Встретимся вечером?", "12:28", false), side(false, 0));

        bubble = new LinearLayout(c);
        bubble.setOrientation(LinearLayout.VERTICAL);
        bubble.setPadding(TelegyouUi.dp(16), TelegyouUi.dp(12), TelegyouUi.dp(16), TelegyouUi.dp(10));
        bubble.setBackground(TelegyouUi.round(0xFF2B2B31, 20));
        TextView msg = TelegyouUi.text(c, "Это сообщение собеседник удалил", 16, Color.WHITE, false);
        msg.setLineSpacing(0, 1.12f);
        bubble.addView(msg, TelegyouKit.wrap());
        bubbleTime = TelegyouUi.text(c, "12:30", 12, 0x99FFFFFF, false);
        LinearLayout.LayoutParams tp = TelegyouKit.wrap();
        tp.topMargin = TelegyouUi.dp(7);
        tp.gravity = Gravity.RIGHT;
        bubble.addView(bubbleTime, tp);
        stage.addView(bubble, side(false, 8));

        stage.addView(demo(c, "Я всё видел 😄", "12:31", true), side(true, 8));
''', "предпросмотр удалённых")
edit("ui/TelegyouMarksFragment.java", "    private void paintPreview() {",
     '''    private View demo(Context c, String body, String time, boolean out) {
        LinearLayout b = new LinearLayout(c);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setPadding(TelegyouUi.dp(16), TelegyouUi.dp(12), TelegyouUi.dp(16), TelegyouUi.dp(10));
        b.setBackground(out ? TelegyouUi.accentGrad(20) : TelegyouUi.round(0xFF2B2B31, 20));
        int color = out ? TelegyouTheme.onAccent() : Color.WHITE;
        TextView m = TelegyouUi.text(c, body, 16, color, false);
        m.setLineSpacing(0, 1.12f);
        b.addView(m, TelegyouKit.wrap());
        TextView t = TelegyouUi.text(c, time, 12, TelegyouUi.withAlpha(color, 153), false);
        LinearLayout.LayoutParams p = TelegyouKit.wrap();
        p.topMargin = TelegyouUi.dp(7);
        p.gravity = Gravity.RIGHT;
        b.addView(t, p);
        return b;
    }

    private LinearLayout.LayoutParams side(boolean out, int topDp) {
        LinearLayout.LayoutParams p = TelegyouKit.wrap();
        p.gravity = out ? Gravity.RIGHT : Gravity.LEFT;
        p.topMargin = TelegyouUi.dp(topDp);
        if (out) {
            p.leftMargin = TelegyouUi.dp(48);
        } else {
            p.rightMargin = TelegyouUi.dp(48);
        }
        return p;
    }

    private void paintPreview() {''', "пузыри предпросмотра")

# ---------- 3. История изменений: удаление ----------
s = open(B + "messenger/EditHistory.java", encoding="utf-8").read()
if "static synchronized void remove(" not in s:
    i = s.rstrip().rfind("}")
    s = s[:i] + '''
    public static synchronized void remove(long dialogId, int msgId) {
        prefs().edit().remove(key(dialogId, msgId)).apply();
    }

    public static synchronized void clear() {
        prefs().edit().clear().apply();
    }
}
'''
    open(B + "messenger/EditHistory.java", "w", encoding="utf-8").write(s)
    print("v2: удаление истории изменений")

# ---------- Personal inventory shortcut ----------
edit("ui/ProfileActivity.java", "    private ActionBarMenuItem otherItem;",
     "    private ActionBarMenuItem otherItem;\n    private ActionBarMenuItem inventoryItem;", "inventory action item")
edit("ui/ProfileActivity.java", "        otherItem = menu.addItem(10, R.drawable.ic_ab_other, resourcesProvider);",
     "        inventoryItem = myProfile ? menu.addItem(0x7e20, R.drawable.telegyou_backpack) : null;\n        otherItem = menu.addItem(10, R.drawable.ic_ab_other, resourcesProvider);",
     "backpack button in own profile")
edit("ui/ProfileActivity.java", "        setHeaderItemShown(editItem, profile && editItemVisible, animated);",
     "        setHeaderItemShown(editItem, profile && editItemVisible, animated);\n        setHeaderItemShown(inventoryItem, profile && myProfile, animated);",
     "show inventory button in own profile")
edit("ui/ProfileActivity.java", "                } else if (id == block_contact) {",
     "                } else if (id == 0x7e20 && myProfile) {\n                    presentFragment(new TelegyouInventoryFragment());\n                } else if (id == block_contact) {",
     "open personal inventory")

# ---------- 4. Баннер профиля ----------
edit("ui/ProfileActivity.java", "                    canvas.drawRect(0, 0, getMeasuredWidth(), y1, backgroundPaint);\n                }\n                if (hasEmoji && !capturing) {",
     "                    canvas.drawRect(0, 0, getMeasuredWidth(), y1, backgroundPaint);\n                }\n                if (userId != 0) { // telegyou:banner\n                    org.telegram.messenger.TelegyouBannerNet.draw(this, canvas, userId, userId == getUserConfig().getClientUserId(), getMeasuredWidth(), y1, mediaHeaderAnimationProgress);\n                }\n                if (hasEmoji && !capturing) {", "баннер в шапке профиля")
edit("ui/ProfileActivity.java", "                editColorItem = otherItem.addSubItem(edit_color, R.drawable.menu_profile_colors, LocaleController.getString(R.string.ProfileColorEdit));",
     "                editColorItem = otherItem.addSubItem(edit_color, R.drawable.menu_profile_colors, LocaleController.getString(R.string.ProfileColorEdit));\n                otherItem.addSubItem(0x7e1f, R.drawable.msg_addphoto, org.telegram.messenger.TelegyouLang.t(\"Баннер профиля\"));", "пункт меню «Баннер профиля»")
edit("ui/ProfileActivity.java", "                } else if (id == 0x7e1e) {",
     "                } else if (id == 0x7e1f) {\n                    presentFragment(new TelegyouProfileBannerFragment());\n                } else if (id == 0x7e1e) {", "открытие баннера")

# Landscape: keep the last profile rows above system navigation and guard collapsed-header math.
edit("ui/ProfileActivity.java", "                    if (isInLandscapeMode) {\n                        paddingTop = getHeaderExtraHeight() + actionBarHeight;\n                        paddingBottom = 0;\n",
     "                    if (isInLandscapeMode) {\n                        paddingTop = getHeaderExtraHeight() + actionBarHeight;\n                        paddingBottom = AndroidUtilities.navigationBarHeight + dp(24);\n",
     "нижний inset профиля в альбомном режиме")
edit("ui/ProfileActivity.java", "                    if (!hasMainTabs && (isInLandscapeMode || AndroidUtilities.isTablet())) {\n                        paddingTop = getHeaderExtraHeight();\n                        paddingBottom = 0;\n",
     "                    if (!hasMainTabs && (isInLandscapeMode || AndroidUtilities.isTablet())) {\n                        paddingTop = getHeaderExtraHeight();\n                        paddingBottom = AndroidUtilities.navigationBarHeight + dp(24);\n",
     "inset профиля после пересчёта макета")
edit("ui/ProfileActivity.java", "                expandProgress = Math.max(0f, Math.min(1f, (h - headerExtraHeight) / (listView.getMeasuredWidth() - newTop - getHeaderOnlyExtraHeight())));",
     "                int expandRange = Math.max(dp(1), listView.getMeasuredWidth() - newTop - getHeaderOnlyExtraHeight());\n                expandProgress = Math.max(0f, Math.min(1f, (h - headerExtraHeight) / (float) expandRange));",
     "защита сворачивания шапки профиля от нулевого диапазона")
edit("ui/ProfileActivity.java", "        fixLayout();\n    }\n\n    private void invalidateIsInLandscapeMode() {",
     "        fixLayout();\n        if (listView != null) {\n            listView.post(() -> {\n                if (listView != null) {\n                    listView.setClipToPadding(false);\n                    listView.setClipChildren(false);\n                    listView.requestLayout();\n                    listView.invalidate();\n                }\n                if (fragmentView != null) fragmentView.invalidate();\n            });\n        }\n    }\n\n    private void invalidateIsInLandscapeMode() {",
     "перерасчёт и перерисовка профиля после поворота")

# ---------- 5. Кто печатает ----------
edit("messenger/MessagesController.java", "                long uid = -chatId;\n                if (uid == 0) {\n                    uid = userId;\n                }\n                if (action instanceof TLRPC.TL_sendMessageTextDraftAction) {",
     "                long uid = -chatId;\n                if (uid == 0) {\n                    uid = userId;\n                }\n                if (baseUpdate instanceof TL_update.TL_updateUserTyping && userId != getUserConfig().getClientUserId()) { // telegyou:typing\n                    org.telegram.ui.TelegyouTyping.on(currentAccount, userId, action);\n                }\n                if (action instanceof TLRPC.TL_sendMessageTextDraftAction) {", "кто печатает")
PY
echo "v2: готово"
