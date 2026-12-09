#!/bin/bash
# Telegyou: переключатель дизайна (мой M3 Expressive / дизайн разработчика Black-look).
set -e
A="TMessagesProj/src/main/assets/telegyou"
mkdir -p "$A"
cp mod/telegyou-expressive.attheme "$A/expressive.attheme"
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import to_ascii, install
B = "TMessagesProj/src/main/java/org/telegram/"
install("TelegyouDesignSwitch.java", B + "messenger/")

# TelegyouExpressive: наш дизайн активен только в режиме expressive
p = B + "messenger/TelegyouExpressive.java"
s = open(p, encoding="utf-8").read()
if "TelegyouDesignSwitch.expressive()" in s:
    print("switch: expressive уже подключён")
else:
    a = '''    public static boolean design() {
        return prefs().getBoolean("design_on", true);
    }'''
    n = '''    public static boolean design() {
        return TelegyouDesignSwitch.expressive() && prefs().getBoolean("design_on", true);
    }'''
    if s.count(a) != 1:
        print("WARNING switch: место design() не найдено")
    else:
        s = s.replace(a, n, 1)
        open(p, "w", encoding="utf-8").write(s)
        print("switch: expressive подключён к TelegyouExpressive")

# При смене дизайна применяем тему
p = B + "messenger/TelegyouDesignSwitch.java"
s = open(p, encoding="utf-8").read()
if "import org.telegram.ui.ActionBar.Theme;" in s:
    print("switch: импорт Theme есть")
PY
echo "switch: готово"
