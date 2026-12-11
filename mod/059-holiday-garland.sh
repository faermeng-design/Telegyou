#!/bin/bash
# НОВЫЙ ГОД: гирлянда вокруг названия «Telegyou», над нижней панелью, вверху страниц мода и под шапкой чата.
# Чтобы убрать — удалите этот файл и mod/java/TelegyouGarland.java. Больше ничего менять не нужно.
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import install
B = "TMessagesProj/src/main/java/org/telegram/"
install("TelegyouGarland.java", B + "ui/")

def patch(path, anchor, add, name, before=False):
    p = B + path
    try:
        s = open(p, encoding="utf-8").read()
    except FileNotFoundError:
        print("WARNING newyear: нет файла " + path)
        return
    if "telegyou:newyear" in s:
        print("newyear: " + name + " уже есть")
        return
    if s.count(anchor) != 1:
        print("WARNING newyear: место не найдено (" + name + ")")
        return
    s = s.replace(anchor, (add + anchor) if before else (anchor + add), 1)
    open(p, "w", encoding="utf-8").write(s)
    print("newyear: " + name)

patch("ui/Stories/DialogStoriesCell.java",
      "        addView(telegramLogoView, LayoutHelper.createFrame(90, 22));\n",
      "        org.telegram.ui.TelegyouGarland.title(this, telegramLogoView, 0); // telegyou:newyear\n",
      "гирлянда вокруг названия")
patch("ui/MainTabsActivity.java",
      "        org.telegram.messenger.TelegyouExpressive.styleTabs(tabsView, tabsViewBackground, DialogsActivity.MAIN_TABS_MARGIN);\n",
      "        TelegyouGarland.strip((android.view.ViewGroup) tabsView.getParent(), TelegyouGarland.EDGE_BOTTOM, AndroidUtilities.navigationBarHeight + AndroidUtilities.dp(58), 5, 0.85f); // telegyou:newyear\n",
      "гирлянда над нижней панелью от края до края")
patch("ui/LaunchActivity.java",
      "        frameLayout.addView(drawerLayoutContainer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));\n",
      "        frameLayout.addView(org.telegram.ui.TelegyouGarland.customOverlay(this), LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT)); // telegyou:newyear\n",
      "пользовательские гирлянды")
patch("ui/TelegyouPage.java",
      "        root.addView(back, bl);\n",
      "        TelegyouGarland.strip(root, TelegyouGarland.EDGE_TOP, AndroidUtilities.statusBarHeight, 9, 1f); // telegyou:newyear\n",
      "гирлянда на страницах мода")
patch("ui/ChatActivity.java",
      "        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {\n",
      "        TelegyouGarland.strip(actionBar, TelegyouGarland.EDGE_BOTTOM, 0, 4, 0.75f); // telegyou:newyear\n",
      "гирлянда в шапке чата", before=True)
PY
