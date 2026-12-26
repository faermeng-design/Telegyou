#!/bin/bash
# НОВЫЙ ГОД: гирлянда вокруг названия «Telegyou», над нижней панелью, вверху страниц мода и под шапкой чата.
# Чтобы убрать — удалите этот файл и mod/java/TelegyouGarland.java. Больше ничего менять не нужно.
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import install
B = "TMessagesProj/src/main/java/org/telegram/"
install("TelegyouGarland.java", B + "ui/")

# Android VectorDrawables use the same 24x24 SVG path data as the editor artwork.
from pathlib import Path
vectors = {
    "add": "M12 5V19M5 12H19",
    "pin": "M8 3H16L15 9L19 14H5L9 9ZM12 14V21",
    "palette": "M12 3A9 9 0 1 0 12 21C16 21 11 15 16 15H18C24 15 21 3 12 3ZM7 12H7.2M10 8H10.2M15 8H15.2M18 11H18.2",
    "delete": "M4 6H20M9 6V3H15V6M6 6L7 21H17L18 6M10 10V17M14 10V17",
    "done": "M4 12L10 18L21 6"
}
drawable = Path("TMessagesProj/src/main/res/drawable")
drawable.mkdir(parents=True,exist_ok=True)
for name, path in vectors.items():
    (drawable / f"tgy_light_{name}.xml").write_text(f"""<vector xmlns:android="http://schemas.android.com/apk/res/android"
 android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">
 <path android:pathData="{path}" android:strokeColor="#E6D7FB" android:strokeWidth="2"
 android:strokeLineCap="round" android:strokeLineJoin="round" android:fillColor="#00000000"/>
</vector>""")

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
      "        contentView.addView(tabsViewWrapper, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM));\n",
      "        TelegyouGarland.strip(contentView, TelegyouGarland.EDGE_BOTTOM, AndroidUtilities.navigationBarHeight + AndroidUtilities.dp(58), 5, 0.85f); // telegyou:newyear\n",
      "гирлянда над нижней панелью от края до края")
patch("ui/LaunchActivity.java",
      "        frameLayout.addView(drawerLayoutContainer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));\n",
      "        frameLayout.addView(org.telegram.ui.TelegyouGarland.customOverlay(this), LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT)); // telegyou:newyear\n",
      "пользовательские гирлянды")
patch("ui/TelegyouPage.java",
      "        root.addView(back, bl);\n",
      "        TelegyouGarland.strip(root, TelegyouGarland.EDGE_TOP, AndroidUtilities.statusBarHeight, 9, 1f); // telegyou:newyear\n",
      "гирлянда на страницах мода")
patch("ui/ProfileActivity.java",
      "        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {\n",
      "        TelegyouGarland.strip(actionBar, TelegyouGarland.EDGE_TOP, AndroidUtilities.statusBarHeight, 4, .72f); // telegyou:newyear\n",
      "гирлянда над профилем", before=True)
patch("ui/ChatActivity.java",
      "        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {\n",
      "        TelegyouGarland.strip(actionBar, TelegyouGarland.EDGE_BOTTOM, 0, 4, 0.75f); // telegyou:newyear\n",
      "гирлянда в шапке чата", before=True)
PY
