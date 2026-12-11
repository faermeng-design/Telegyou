#!/bin/bash
# Telegyou: диплинки на настройки мода (tg://telegyou/<раздел>) и копирование ссылки по долгому нажатию.
set -e
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import install

B = "TMessagesProj/src/main/java/org/telegram/"
install("TelegyouDeepLink.java", B + "ui/")

# 1) Browser.openUrl(Context, Uri, boolean): перехват tg://telegyou/...
br_path = B + "messenger/browser/Browser.java"
br = open(br_path, encoding="utf-8").read()
anchor = "    public static void openUrl(Context context, Uri uri, boolean allowCustom) {"
if "TelegyouDeepLink.handle" not in br:
    if br.count(anchor) == 1:
        br = br.replace(anchor, anchor + "\n        if (org.telegram.ui.TelegyouDeepLink.handle(uri)) { return; }", 1)
        open(br_path, "w", encoding="utf-8").write(br)
        print("deeplink: Browser.openUrl подключён")
    else:
        print("WARNING deeplink: Browser.openUrl не найден")

# 2) TelegyouPage: долгое нажатие на заголовок копирует ссылку на раздел
tp_path = B + "ui/TelegyouPage.java"
tp = open(tp_path, encoding="utf-8").read()
tp_anchor = "            list.addView(t, p);\n"
if "TelegyouDeepLink.copy" not in tp and tp.count(tp_anchor) == 1:
    tp_add = "            t.setOnLongClickListener(v -> { TelegyouDeepLink.copy(TelegyouPage.this, TelegyouDeepLink.sectionFor(TelegyouPage.this)); return true; });\n"
    tp = tp.replace(tp_anchor, tp_add + tp_anchor, 1)
    open(tp_path, "w", encoding="utf-8").write(tp)
    print("deeplink: долгое нажатие на заголовок в TelegyouPage подключено")
PY
