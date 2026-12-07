#!/bin/bash
# Нажатие на файл плагина в чате -> окно установки (в сборке без плагинов — подсказка).
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import install
B = "TMessagesProj/src/main/java/org/telegram/"
install("TelegyouPluginOpen.java", B + "messenger/")
p = B + "messenger/AndroidUtilities.java"
s = open(p, encoding="utf-8").read()
a = "    public static boolean openForView(File f, String fileName, String mimeType, final Activity activity, Theme.ResourcesProvider resourcesProvider, boolean restrict) {\n"
if "telegyou:pluginopen" in s:
    print("pluginopen: уже есть")
elif s.count(a) != 1:
    print("WARNING pluginopen: openForView не найден")
else:
    s = s.replace(a, a + "        if (f != null && f.exists() && TelegyouPluginOpen.isPlugin(f, fileName) && TelegyouPluginOpen.open(activity, f, fileName)) return true; // telegyou:pluginopen\n", 1)
    open(p, "w", encoding="utf-8").write(s)
    print("pluginopen: установка плагинов из чата подключена")
PY
