#!/bin/bash
set -e
ROOT="TMessagesProj/src/main/java/org/telegram"

# 1) Режим призрака
cat > "$ROOT/messenger/GhostMode.java" <<'JAVA'
package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.tgnet.TLObject;

import java.util.HashSet;
import java.util.Set;

/** Telegyou: режим призрака и сохранение удалённых сообщений. */
public class GhostMode {

    private static final String PREFS = "telegyou";
    private static Context appContext;
    private static Set<String> deleted;
    private static int blockedCount = -1;

    public static void init(Context context) {
        appContext = context;
    }

    private static SharedPreferences prefs() {
        Context c = appContext != null ? appContext : ApplicationLoader.applicationContext;
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean get(String key) {
        // Флаги режима призрака (no_read/no_typing/no_online/no_stories) по умолчанию
        // ВЫКЛ: иначе readHistory блокируется с самого начала, прочтение не уходит на
        // сервер, счётчики устаревают и в чате снова «всплывают» старые упоминания.
        boolean def = !key.startsWith("no_");
        try {
            return prefs().getBoolean(key, def);
        } catch (Throwable t) {
            return def;
        }
    }

    public static void set(String key, boolean value) {
        try {
            prefs().edit().putBoolean(key, value).apply();
        } catch (Throwable ignored) {
        }
        if ("no_online".equals(key) && value) {
            sendOfflineNow();
        }
    }

    /** Сразу сообщаем серверу «не в сети» — не ждём следующего heartbeat (до 55 с). */
    private static void sendOfflineNow() {
        try {
            Class<?> cls;
            try {
                cls = Class.forName("org.telegram.tgnet.tl.TL_account$updateStatus");
            } catch (Throwable e1) {
                cls = Class.forName("org.telegram.tgnet.TLRPC$TL_account_updateStatus");
            }
            TLObject r = (TLObject) cls.newInstance();
            cls.getField("offline").setBoolean(r, true);
            org.telegram.tgnet.ConnectionsManager.getInstance(UserConfig.selectedAccount)
                    .sendRequest(r, (org.telegram.tgnet.RequestDelegate) null);
        } catch (Throwable ignored) {
        }
    }

    public static boolean keepDeleted() {
        return get("keep_deleted");
    }

    private static synchronized void bump() {
        try {
            if (blockedCount < 0) {
                blockedCount = prefs().getInt("blocked", 0);
            }
            blockedCount++;
            prefs().edit().putInt("blocked", blockedCount).apply();
        } catch (Throwable ignored) {
        }
    }

    public static int blocked() {
        try {
            return prefs().getInt("blocked", 0);
        } catch (Throwable t) {
            return 0;
        }
    }

    /** true = этот запрос нельзя отправлять на сервер. */
    public static boolean shouldBlock(TLObject request) {
        if (request == null) {
            return false;
        }
        String n = request.getClass().getName().toLowerCase().replace('$', '_').replace('.', '_');
        boolean block = false;
        if (n.contains("messages_readhistory") || n.contains("channels_readhistory")
                || n.contains("readmessagecontents")) {
            block = get("no_read");
        } else if (n.contains("readstories") || n.contains("incrementstoryviews")) {
            block = get("no_stories");
        } else if (n.contains("messages_settyping")) {
            block = get("no_typing");
        } else if (n.contains("account_updatestatus")) {
            if (get("no_online")) {
                boolean rewritten = false;
                try {
                    request.getClass().getField("offline").setBoolean(request, true);
                    rewritten = true;
                } catch (Throwable ignored) {
                }
                bump();
                if (!rewritten) {
                    // Переписать не удалось — не даём запросу уйти с пометкой «в сети».
                    block = true;
                }
            }
        }
                if (block) {
            bump();
        }
        return block;
    }

    private static synchronized Set<String> deletedSet() {
        if (deleted == null) {
            deleted = new HashSet<>();
            try {
                Set<String> saved = prefs().getStringSet("deleted_ids", null);
                if (saved != null) {
                    deleted.addAll(saved);
                }
            } catch (Throwable ignored) {
            }
        }
        return deleted;
    }

    private static String key(long channelId, int messageId) {
        return channelId + "_" + messageId;
    }

    public static synchronized void markDeleted(long channelId, int messageId) {
        Set<String> set = deletedSet();
        if (set.add(key(channelId, messageId))) {
            try {
                prefs().edit().putStringSet("deleted_ids", new HashSet<>(set)).apply();
            } catch (Throwable ignored) {
            }
        }
    }

    public static synchronized boolean isDeleted(long channelId, int messageId) {
        return deletedSet().contains(key(channelId, messageId));
    }
}
JAVA

# 2-4) BadgeManager.java пишет mod/014-owner-badges.sh, TelegyouSettingsActivity.java пишет telegyou-ui.sh

# 5) Новые Java-файлы делаем независимыми от кодировки (символы -> \uXXXX)
python3 - <<'PY'
base = "TMessagesProj/src/main/java/org/telegram/messenger/"
for name in ["GhostMode.java"]:
    p = base + name
    s = open(p, encoding="utf-8").read()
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
    open(p, "w", encoding="ascii").write("".join(out))
print("GhostMode: кодировка готова")
PY

# 6) Режим призрака: проверка запросов в ConnectionsManager
python3 - <<'PY'
p = "TMessagesProj/src/main/java/org/telegram/tgnet/ConnectionsManager.java"
s = open(p, encoding="utf-8").read()
if "GhostMode.shouldBlock" in s:
    print("ConnectionsManager: уже исправлен")
else:
    i = s.index("private void sendRequestInternal(")
    j = s.index(") {", i) + 3
    add = "\n        if (org.telegram.messenger.GhostMode.shouldBlock(object)) {\n            return;\n        }"
    s = s[:j] + add + s[j:]
    open(p, "w", encoding="utf-8").write(s)
    print("ConnectionsManager: правка внесена")
PY

# 7) Значки в именах: оборачиваем UserObject.getUserName
python3 - <<'PY'
import re
p = "TMessagesProj/src/main/java/org/telegram/messenger/UserObject.java"
try:
    s = open(p, encoding="utf-8").read()
except FileNotFoundError:
    print("WARNING: UserObject.java не найден, значки в именах не появятся")
    s = None
if s is not None:
    if "BadgeManager.decorate" in s:
        print("UserObject: значки уже подключены")
    else:
        m = re.search(r'public static String getUserName\(TLRPC\.User (\w+)\)\s*\{', s)
        if not m:
            print("WARNING: функция getUserName не найдена, значки в именах не появятся")
        else:
            v = m.group(1)
            wrapper = (
                "public static String getUserName(TLRPC.User %s) {\n"
                "        return BadgeManager.decorate(%s == null ? 0 : %s.id, getUserNameOriginal(%s));\n"
                "    }\n\n"
                "    public static String getUserNameOriginal(TLRPC.User %s) {"
            ) % (v, v, v, v, v)
            s = s[:m.start()] + wrapper + s[m.end():]
            open(p, "w", encoding="utf-8").write(s)
            print("UserObject: значки подключены")
PY

# 8) Сохранение удалённых сообщений: не добавляем их в список удаления
python3 - <<'PY'
import re
p = "TMessagesProj/src/main/java/org/telegram/messenger/MessagesController.java"
s = open(p, encoding="utf-8").read()
if "GhostMode.markDeleted" in s:
    print("Удалённые: уже подключено")
else:
    total = 0
    for cls, chan in (("TL_updateDeleteMessages", False), ("TL_updateDeleteChannelMessages", True)):
        decl = re.compile(r'TL_update\.' + cls + r'\s+(\w+)\s*=\s*\(TL_update\.' + cls + r'\)\s*\w+;')
        for m in reversed(list(decl.finditer(s))):
            v = m.group(1)
            am = re.compile(r'(\w+)\.addAll\(' + v + r'\.messages\);').search(s, m.end(), m.end() + 1200)
            if not am:
                continue
            lst = am.group(1)
            ch = (v + ".channel_id") if chan else "0"
            new = ("if (GhostMode.keepDeleted()) {\n"
                   "    for (int gi = 0; gi < %s.messages.size(); gi++) {\n"
                   "        GhostMode.markDeleted(%s, %s.messages.get(gi));\n"
                   "    }\n"
                   "} else {\n"
                   "    %s.addAll(%s.messages);\n"
                   "}") % (v, ch, v, lst, v)
            s = s[:am.start()] + new + s[am.end():]
            total += 1
    sig = "protected void deleteMessagesByPush(long dialogId, ArrayList<Integer> ids, long channelId) {"
    pushed = 0
    if sig in s:
        s = s.replace(sig, sig + "\n        if (GhostMode.keepDeleted()) {\n            return;\n        }", 1)
        pushed = 1
    open(p, "w", encoding="utf-8").write(s)
    print("Удалённые: подключено мест =", total, ", push =", pushed)
PY

# 9) Экран настроек в манифесте (иконка + ссылка в информации о приложении)
python3 - <<'PY'
import os
snippet = '''        <activity
            android:name="org.telegram.messenger.TelegyouSettingsActivity"
            android:label="Telegyou: настройки"
            android:exported="true"
            android:theme="@android:style/Theme.DeviceDefault">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
            <intent-filter>
                <action android:name="android.intent.action.APPLICATION_PREFERENCES" />
                <category android:name="android.intent.category.DEFAULT" />
            </intent-filter>
        </activity>
'''
done = False
for p in ["TMessagesProj_App/src/main/AndroidManifest.xml",
          "TMessagesProj/src/main/AndroidManifest.xml"]:
    if not os.path.exists(p):
        continue
    s = open(p, encoding="utf-8").read()
    if "TelegyouSettingsActivity" in s:
        print("Manifest: уже есть в", p)
        done = True
        break
    if "</application>" in s:
        s = s.replace("</application>", snippet + "    </application>", 1)
        open(p, "w", encoding="utf-8").write(s)
        print("Manifest: добавлено в", p)
        done = True
        break
if not done:
    print("WARNING: манифест с </application> не найден, экран настроек не появится")
PY


# 13) Как в AyuGram: после отправки сообщения сразу "не в сети"
python3 - <<'PY'
p = "TMessagesProj/src/main/java/org/telegram/messenger/GhostMode.java"
s = open(p, encoding="ascii").read()
if "afterSend" in s:
    print("afterSend: уже есть")
else:
    method = """
    public static void afterSend(TLObject request, final int account) {
        try {
            if (request == null || !get("no_online")) {
                return;
            }
            String n = request.getClass().getName().toLowerCase();
            if (n.contains("sendmessage") || n.contains("sendmedia")
                    || n.contains("sendmultimedia") || n.contains("forwardmessages")) {
                AndroidUtilities.runOnUIThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            org.telegram.tgnet.TLRPC.TL_account_updateStatus r = new org.telegram.tgnet.TLRPC.TL_account_updateStatus();
                            r.offline = true;
                            org.telegram.tgnet.ConnectionsManager.getInstance(account).sendRequest(r, null);
                        } catch (Throwable ignored) {
                        }
                    }
                }, 1500);
            }
        } catch (Throwable ignored) {
        }
    }
"""
    i = s.rindex("}")
    s = s[:i] + method + "}\n"
    open(p, "w", encoding="ascii").write(s)
    print("afterSend: добавлен")

p2 = "TMessagesProj/src/main/java/org/telegram/tgnet/ConnectionsManager.java"
t = open(p2, encoding="utf-8").read()
mark = "if (org.telegram.messenger.GhostMode.shouldBlock(object)) {\n            return;\n        }"
if "GhostMode.afterSend" in t:
    print("ConnectionsManager: afterSend уже подключён")
elif mark not in t:
    print("WARNING: место в ConnectionsManager не найдено")
else:
    t = t.replace(mark, mark + "\n        org.telegram.messenger.GhostMode.afterSend(object, currentAccount);", 1)
    open(p2, "w", encoding="utf-8").write(t)
    print("ConnectionsManager: afterSend подключён")
PY
# 15) Вкладка Telegyou в настройках Telegram (первая в списке)
python3 - <<'PY'
p = "TMessagesProj/src/main/java/org/telegram/ui/SettingsActivity.java"
s = open(p, encoding="utf-8").read()
if "TelegyouSettingsActivity" in s:
    print("Вкладка: уже есть")
else:
    fill = "private void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {"
    sig = "private void onClick(UItem item, View view, int position, float x, float y) {"
    i = s.find(fill)
    j = s.find("items.add(SettingCell.Factory.of(", i) if i >= 0 else -1
    k = s.find(sig)
    if i < 0 or j < 0 or k < 0 or j > k:
        print("WARNING: вкладка не добавлена", i, j, k)
    else:
        click = ("\n        if (item.id == 7777) {\n"
                 "            presentSettingFragment(new TelegyouWebFragment());\n"
                 "            return;\n"
                 "        }")
        s = s[:k + len(sig)] + click + s[k + len(sig):]
        new_item = ("items.add(SettingCell.Factory.of(7777, IconBackgroundColors.PURPLE.top, "
                    "IconBackgroundColors.PURPLE.bottom, R.drawable.settings_telegyou, "
                    "\"Telegyou\", \"\\u0420\\u0435\\u0436\\u0438\\u043c \\u043f\\u0440\\u0438\\u0437\\u0440\\u0430\\u043a\\u0430, \\u0437\\u043d\\u0430\\u0447\\u043a\\u0438\"));\n        ")
        s = s[:j] + new_item + s[j:]
        open(p, "w", encoding="utf-8").write(s)
        print("Вкладка Telegyou: добавлена")
PY
# 16) Исправление ошибки сборки в GhostMode (afterSend)
python3 - <<'PY'
p = "TMessagesProj/src/main/java/org/telegram/messenger/GhostMode.java"
s = open(p, encoding="ascii").read()
out = []
fixed = 0
for ln in s.split("\n"):
    t = ln.strip()
    if t.startswith("org.telegram.tgnet.TLRPC.TL_account_updateStatus r ="):
        out.append('Class<?> cls; try { cls = Class.forName("org.telegram.tgnet.tl.TL_account$updateStatus"); } catch (Throwable e1) { cls = Class.forName("org.telegram.tgnet.TLRPC$TL_account_updateStatus"); }')
        out.append('TLObject r = (TLObject) cls.newInstance();')
        fixed += 1
    elif t == "r.offline = true;":
        out.append('cls.getField("offline").setBoolean(r, true);')
        fixed += 1
    elif t.startswith("org.telegram.tgnet.ConnectionsManager.getInstance(account).sendRequest(r, null);"):
        out.append('org.telegram.tgnet.ConnectionsManager.getInstance(account).sendRequest(r, (org.telegram.tgnet.RequestDelegate) null);')
        fixed += 1
    else:
        out.append(ln)
open(p, "w", encoding="ascii").write("\n".join(out))
print("GhostMode исправлен, строк заменено =", fixed)
PY
# 17) Быстрее скрывать статус после отправки
python3 - <<'PY'
p = "TMessagesProj/src/main/java/org/telegram/messenger/GhostMode.java"
s = open(p, encoding="ascii").read()
if "}, 1500);" in s:
    s = s.replace("}, 1500);", "}, 300);")
    open(p, "w", encoding="ascii").write(s)
    print("Пауза статуса: 0.3 сек")
else:
    print("Пауза статуса: не найдена")
PY

# Запуск всех модулей из папки mod/
for f in mod/*.sh; do
  if [ -e "$f" ]; then
    echo ">>> модуль $f"
    bash "$f" || echo "WARNING: модуль $f завершился с ошибкой"
  fi
done
