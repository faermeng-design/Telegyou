#!/bin/bash
# «Оставить у меня»: кружки выделения сразу исчезают, галочка запоминается и сама включает «удалить у собеседника».
python3 - <<'PY'
import re
B = "TMessagesProj/src/main/java/org/telegram/"

c = B + "ui/ChatActivity.java"
s = open(c, encoding="utf-8").read()
old = """() -> {
            hideActionMode();
            updatePinnedMessageView(true);
        }, hideDimAfter"""
new = """() -> {
            hideActionMode();
            updatePinnedMessageView(true);
            updateVisibleRows(); // telegyou:keepmine2
        }, hideDimAfter"""
if "telegyou:keepmine2" in s:
    print("keepmine2: ChatActivity уже исправлен")
elif s.count(old) == 1:
    open(c, "w", encoding="utf-8").write(s.replace(old, new, 1))
    print("keepmine2: кружки выделения исчезают сразу")
else:
    print("WARNING keepmine2: место в ChatActivity не найдено")

a = B + "ui/Components/AlertsCreator.java"
u = open(a, encoding="utf-8").read()
if "keep_mine_last" in u:
    print("keepmine2: окно удаления уже доработано")
else:
    pat = re.compile(r"(keepCell\.setOnClickListener\(v -> \{\s*CheckBoxCell keepBox = \(CheckBoxCell\) v;\s*keepMine\[0\] = !keepMine\[0\];\s*keepBox\.setChecked\(keepMine\[0\], true\);)(\s*\}\);)")
    rep = r"""\1
                    if (keepMine[0] && !deleteForAll[0]) {
                        deleteForAll[0] = true;
                        cell.setChecked(true, true);
                    }
                    org.telegram.messenger.ApplicationLoader.applicationContext.getSharedPreferences("telegyou", android.content.Context.MODE_PRIVATE).edit().putBoolean("keep_mine_last", keepMine[0]).apply();\2
                keepMine[0] = org.telegram.messenger.ApplicationLoader.applicationContext.getSharedPreferences("telegyou", android.content.Context.MODE_PRIVATE).getBoolean("keep_mine_last", false);
                if (keepMine[0]) {
                    keepCell.setChecked(true, false);
                    deleteForAll[0] = true;
                    cell.setChecked(true, false);
                }"""
    u, n = pat.subn(rep, u)
    # снятие «удалить у собеседника» снимает и «оставить у меня»
    u, n2 = re.subn(r"(CheckBoxCell (cell1?2?) = \(CheckBoxCell\) v;\s*deleteForAll\[0\] = !deleteForAll\[0\];\s*\2\.setChecked\(deleteForAll\[0\], true\);)(\s*\}\);\s*final CheckBoxCell keepCell)",
                    lambda m: m.group(1) + "\n                    if (!deleteForAll[0] && keepMine[0]) {\n                        keepMine[0] = false;\n                        keepCellRef[0].setChecked(false, true);\n                    }" + m.group(3), u)
    u = u.replace("final CheckBoxCell keepCell = new CheckBoxCell(activity, 1, resourcesProvider);",
                  "final CheckBoxCell keepCell = new CheckBoxCell(activity, 1, resourcesProvider);\n                keepCellRef[0] = keepCell;")
    u = u.replace("final boolean[] keepMine = new boolean[1];",
                  "final boolean[] keepMine = new boolean[1];\n        final CheckBoxCell[] keepCellRef = new CheckBoxCell[1];", 1)
    u = u.replace("org.telegram.messenger.GhostMode.setKeepMine(keepMine[0] && deleteForAll[0]);",
                  "org.telegram.messenger.GhostMode.setKeepMine(keepMine[0] && deleteForAll[0]);")
    open(a, "w", encoding="utf-8").write(u)
    print("keepmine2: окно удаления доработано, мест =", n, "связок =", n2)
    if n == 0:
        print("WARNING keepmine2: галочка «Оставить у меня» не найдена")
PY
