#!/bin/bash
# Название Telegyou вместо Telegram в текстах (на всех языках) и шрифт Telegram в окнах мода.
python3 - <<'PY'
import re
import sys, glob
sys.path.insert(0, "mod")
from _ascii import install
B = "TMessagesProj/src/main/java/org/telegram/"
install("TelegyouBrand.java", B + "messenger/")
p = B + "messenger/LocaleController.java"
s = open(p, encoding="utf-8").read()
old = "    private String getStringV2(String key, @StringRes int stringRes, String fallback) {\n"
new = ("    private String getStringV2(String key, @StringRes int stringRes, String fallback) {\n"
       "        return TelegyouBrand.fix(getStringV2Telegyou(key, stringRes, fallback));\n"
       "    }\n\n"
       "    private String getStringV2Telegyou(String key, @StringRes int stringRes, String fallback) {\n")
if "getStringV2Telegyou" in s:
    print("brand: уже подключено")
elif s.count(old) == 1:
    open(p, "w", encoding="utf-8").write(s.replace(old, new, 1))
    print("brand: Telegram -> Telegyou в текстах интерфейса")
else:
    print("WARNING brand: getStringV2 не найден")

n = 0
for f in glob.glob(B + "*/Telegyou*.java"):
    s = open(f, encoding="utf-8").read()
    # Не трогаем уже полностью-qualified android.graphics.Typeface.DEFAULT_BOLD:
    # иначе получается несуществующий пакет android.graphics.org.telegram...
    t = re.sub(r"(?<!android\.graphics\.)Typeface\.DEFAULT_BOLD",
               "org.telegram.messenger.AndroidUtilities.bold()", s)
    if t != s:
        open(f, "w", encoding="utf-8").write(t)
        n += 1
print("font: шрифт Telegram в окнах мода, файлов =", n)
PY
