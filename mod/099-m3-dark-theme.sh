#!/bin/bash
# Telegyou: M3 Expressive должен стартовать тёмным — тема дизайна применяется один раз при первой вкладке, иначе поверх светлой темы Telegram выглядит белым.
set -e
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import to_ascii, install

B = "TMessagesProj/src/main/java/org/telegram/"

# 1) TelegyouDesignSwitch: разовое применение темы дизайна при старте
install("TelegyouDesignSwitch.java", B + "messenger/")
print("dark-theme: TelegyouDesignSwitch установлен")

# 2) MainTabsActivity: вызов до сборки вкладок (они рендерятся сразу в новой палитре)
p = B + "ui/MainTabsActivity.java"
s = open(p, encoding="utf-8").read()
if "TelegyouDesignSwitch.ensureTheme()" in s:
    print("dark-theme: MainTabsActivity уже обновлён")
else:
    a = """    public View createView(Context context) {
        super.createView(context);
        tabletLayout = false;
"""
    if s.count(a) != 1:
        raise SystemExit("097-dark-theme: якорь createView не найден")
    s = s.replace(a, a + "        org.telegram.messenger.TelegyouDesignSwitch.ensureTheme();\n", 1)
    open(p, "w", encoding="utf-8").write(s)
    print("dark-theme: MainTabsActivity обновлён")
PY
echo "dark-theme: готово"
