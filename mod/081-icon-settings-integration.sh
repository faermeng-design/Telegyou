#!/bin/bash
# Telegyou: в нативных «Настройках чатов» убираем выбор иконки Telegram
# (Классика/Океан/Premium/...) и вставляем переход на наши иконки (TelegyouIconFragment).
set -e
python3 - <<'PY'
import os, sys
sys.path.insert(0, "mod")
from _ascii import to_ascii

if not os.path.exists("TMessagesProj/src/main/java/org/telegram/ui/TelegyouIconFragment.java") \
        or not os.path.exists("TMessagesProj/src/main/java/org/telegram/messenger/TelegyouIcons.java"):
    print("WARNING icons2: TelegyouIconFragment/TelegyouIcons не установлены (Pillow?), пропускаем")
    raise SystemExit(0)

p = "TMessagesProj/src/main/java/org/telegram/ui/ThemeActivity.java"
s = open(p, encoding="utf-8").read()

marker = "telegyou:appicon2"
if marker in s:
    print("icons2: уже применено")
    raise SystemExit(0)

# 1) вместо нативного ряда с иконками Telegram — обычный переход на экран Telegyou
old_type = "            } else if (position == appIconSelectorRow) {\n                return TYPE_APP_ICON;\n"
new_type = "            } else if (position == appIconSelectorRow) { // " + marker + "\n                return TYPE_TEXT_PREFERENCE;\n"
if s.count(old_type) != 1:
    raise SystemExit("WARNING icons2: getItemViewType anchor не найден")
s = s.replace(old_type, new_type, 1)

# 2) биндинг: подпись и иконка вместо AppIconsSelectorCell
old_bind = '''                    } else if (position == createNewThemeRow) {
                        cell.setSubtitle(null);
                        cell.setColors(Theme.key_windowBackgroundWhiteBlueText4, Theme.key_windowBackgroundWhiteBlueText4);
                        cell.setTextAndIcon(getString(R.string.CreateNewTheme), R.drawable.msg_colors, false);'''
new_bind = old_bind + '''
                    } else if (position == appIconSelectorRow) {
                        cell.setSubtitle(null);
                        cell.setColors(Theme.key_windowBackgroundWhiteBlueText4, Theme.key_windowBackgroundWhiteBlueText4);
                        cell.setTextAndIcon("Иконка Telegyou", R.drawable.msg_theme, true);'''
if s.count(old_bind) != 1:
    raise SystemExit("WARNING icons2: onBindViewHolder анкор не найден")
s = s.replace(old_bind, new_bind, 1)

# 3) клик по ряду — переход на наш экран выбора иконки
old_click = "            } else if (position == backgroundRow) {\n                presentFragment(new WallpapersListActivity(WallpapersListActivity.TYPE_ALL));\n"
new_click = old_click + "            } else if (position == appIconSelectorRow) {\n                presentFragment(new TelegyouIconFragment());\n"
if s.count(old_click) != 1:
    raise SystemExit("WARNING icons2: onItemClick анкор не найден")
s = s.replace(old_click, new_click, 1)

open(p, "w", encoding="utf-8").write(s)
print("icons2: нативный выбор иконки заменён на Telegyou")
PY
echo "icons2: готово"
