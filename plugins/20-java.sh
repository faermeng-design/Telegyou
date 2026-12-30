#!/bin/bash
set -e
# Кладёт Java-классы плагинов и подключает страницу «Плагины».
# Система плагинов - функция exteraGram (exteraSquad), github.com/exteraSquad/exteraGram, GPL-3.0.
python3 - <<'PY'
import os
def to_ascii(s):
    out = []
    for ch in s:
        o = ord(ch)
        if o < 128:
            out.append(ch)
        elif o < 0x10000:
            out.append("\\u%04x" % o)
        else:
            o -= 0x10000
            out.append("\\u%04x\\u%04x" % (0xD800 + (o >> 10), 0xDC00 + (o & 0x3FF)))
    return "".join(out)

M = "TMessagesProj/src/main/java/org/telegram/"
A = "TMessagesProj_App/src/main/java/org/telegram/messenger/"
C = "TMessagesProj/src/main/java/com/exteragram/messenger/plugins/"
UI = C + "ui/components/"
os.makedirs(A, exist_ok=True)
os.makedirs(C + "utils", exist_ok=True)
os.makedirs(UI + "templates", exist_ok=True)
for src, dst in [("PluginsWatchdog.java", C + "utils/"), ("UniversalFragment.java", UI + "templates/"), ("PluginCell.java", UI),
                 ("PluginCellDelegate.java", UI), ("PluginSettingsActivity.java", C + "ui/"),
                 ("Plugin.java", C), ("PluginsController.java", C), ("TelegyouPython.java", A), ("TelegyouPlugins.java", M + "messenger/"),
                 ("TelegyouPluginsFragment.java", M + "ui/")]:
    s = open("plugins/java/" + src, encoding="utf-8").read()
    if src == "TelegyouPluginsFragment.java":
        import re
        # перевод (en/uk) через словарь мода: русские строки -> TelegyouLang.t("...")
        s = re.sub(r'(?<![\w.])"((?:[^"\\\n]|\\.)*[\u0400-\u04ff](?:[^"\\\n]|\\.)*)"', r'org.telegram.messenger.TelegyouLang.t("\1")', s)
    open(dst + src, "w", encoding="ascii").write(to_ascii(s))
    print("plugins-java:", dst + src)

# автозапуск плагинов при старте
f = M + "messenger/ApplicationLoader.java"
s = open(f, encoding="utf-8").read()
if "TelegyouPlugins.startAsync" in s:
    print("plugins-java: автозапуск уже есть")
else:
    a = "        IconGuard.ensureAsync(this);\n"
    if s.count(a) != 1:
        a = "        super.onCreate();\n"
    if s.count(a) != 1:
        raise RuntimeError("plugins-java: место автозапуска не найдено")
    else:
        s = s.replace(a, a + "        try { org.telegram.messenger.TelegyouPlugins.startAsync(); } catch (Throwable ignore) { }\n", 1)
        open(f, "w", encoding="utf-8").write(s)
        print("plugins-java: автозапуск добавлен")

# Forward host lifecycle changes only in the plugin variant.
f = M + "ui/LaunchActivity.java"
s = open(f, encoding="utf-8").read()
for event in ("Pause", "Resume"):
    marker = "    protected void on%s() {" % event
    callback = 'org.telegram.messenger.TelegyouPlugins.onAppEvent("%s");' % event.upper()
    if callback not in s:
        if s.count(marker) != 1:
            raise RuntimeError("LaunchActivity lifecycle anchor missing: " + event)
        s = s.replace(marker, marker + "\n        " + callback)
open(f, "w", encoding="utf-8").write(s)

# пункт «Плагины» в начале списка настроек Telegram.
import os
d = "TMessagesProj/src/main/res/drawable/settings_plugins.xml"
PUZZLE = "M20.5,11H19V7c0,-1.1 -0.9,-2 -2,-2h-4V3.5C13,2.12 11.88,1 10.5,1S8,2.12 8,3.5V5H4c-1.1,0 -1.99,0.9 -1.99,2v3.8H3.5c1.49,0 2.7,1.21 2.7,2.7s-1.21,2.7 -2.7,2.7H2V20c0,1.1 0.9,2 2,2h3.8v-1.5c0,-1.49 1.21,-2.7 2.7,-2.7 1.49,0 2.7,1.21 2.7,2.7V22H17c1.1,0 2,-0.9 2,-2v-4h1.5c1.38,0 2.5,-1.12 2.5,-2.5S21.88,11 20.5,11z"
open(d, "w").write('<?xml version="1.0" encoding="utf-8"?>\n<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">\n    <path android:fillColor="#FFFFFF" android:pathData="' + PUZZLE + '" />\n</vector>\n')
f = M + "ui/SettingsActivity.java"
s = open(f, encoding="utf-8").read()
if "TelegyouPluginsFragment" in s:
    print("plugins-java: пункт в настройках уже есть")
else:
    import re
    row = '        items.add(SettingCell.Factory.of(7778, IconBackgroundColors.ORANGE_DEEP.top, IconBackgroundColors.ORANGE_DEEP.bottom, R.drawable.settings_plugins, org.telegram.messenger.TelegyouLang.t("%s"), org.telegram.messenger.TelegyouLang.t("%s")));' % (to_ascii("Плагины"), to_ascii("функция exteraGram"))
    # Account (1) is conditional in M3. Insert before Data (6) outside both layout branches.
    anchor_id = 6 if "telegyouQuickGrid" in s else 1
    pattern = r'(?m)^([ \t]*items\.add\(SettingCell\.Factory\.of\(%d,.*\);\s*)$' % anchor_id
    s, rows = re.subn(pattern, lambda m: row + "\n" + m.group(1), s, count=1)
    click = r'(?m)(^[ \t]*case 10:\s*\n[ \t]*presentSettingFragment\(new LanguageSelectActivity\(\)\);\s*\n[ \t]*break;)'
    s, clicks = re.subn(click, lambda m: m.group(1) + "\n            case 7778:\n                presentSettingFragment(new TelegyouPluginsFragment());\n                break;", s, count=1)
    if rows != 1 or clicks != 1:
        raise RuntimeError("plugins-java: SettingsActivity structure changed (rows=%d clicks=%d); plugin settings entry not injected" % (rows, clicks))
    else:
        open(f, "w", encoding="utf-8").write(s)
        print("plugins-java: пункт «Плагины» добавлен в настройки Telegram")

# хук отправки сообщений в SendMessagesHelper
f = M + "messenger/SendMessagesHelper.java"
s = open(f, encoding="utf-8").read()
if "TelegyouPlugins.event" in s:
    print("plugins-java: SendMessagesHelper уже пропатчен")
else:
    anchor = "    public void sendMessage(SendMessageParams sendMessageParams) {"
    if anchor in s:
        s = s.replace(anchor, anchor.replace("sendMessageParams", "incomingParams") + """
        SendMessageParams sendMessageParams = TelegyouPlugins.event("send_message", "send_message_hook", currentAccount, incomingParams, SendMessageParams.class);
        if (sendMessageParams == null) return;""", 1)
        open(f, "w", encoding="utf-8").write(s)
        print("plugins-java: SendMessagesHelper.sendMessage подключён")
    else:
        raise RuntimeError("plugins-java: SendMessagesHelper.sendMessage anchor not found")

# пункты меню плагинов в контекстном меню сообщения ChatActivity
f = M + "ui/ChatActivity.java"
s = open(f, encoding="utf-8").read()
if "TelegyouPlugins.addChatMenuItems" in s:
    print("plugins-java: ChatActivity уже пропатчен")
else:
    anchor = "            ReactionsContainerLayout finalReactionsLayout1 = reactionsLayout;"
    if anchor in s:
        s = s.replace(anchor, "            org.telegram.messenger.TelegyouPlugins.addChatMenuItems(ChatActivity.this, getParentActivity(), popupLayout, themeDelegate, selectedObject, () -> closeMenu(false));\n" + anchor, 1)
        open(f, "w", encoding="utf-8").write(s)
        print("plugins-java: ChatActivity меню плагинов подключено")
    else:
        raise RuntimeError("plugins-java: ChatActivity popup anchor not found")
PY

# This runs after the shared mod install, only in the exteraGram build.
python3 - <<'PY'
from pathlib import Path
import json
p=Path('TMessagesProj/src/main/assets/telegyou/release.json')
if p.exists():
    meta=json.loads(p.read_text())
    meta['variant']='plugins'
    p.write_text(json.dumps(meta))
PY
