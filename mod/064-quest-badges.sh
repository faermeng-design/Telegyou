#!/bin/bash
# Telegyou: квестовые бейджи в имени.
# Продлевает BadgeManager.decorate, чтобы активный бейдж из quests.json учитывался
# (локально для себя — из prefs, публично — из активного конфига).
set -e
python3 - <<'PY'
import os

MSG = "TMessagesProj/src/main/java/org/telegram/messenger/"
p = MSG + "BadgeManager.java"
s = open(p, encoding="ascii", errors="replace").read()

if "telegyou:questbadge" in s:
    print("questbadge: уже подключено")
    raise SystemExit(0)

# ---- decorate: учитывать активный квест-бейдж ----
strip = (
    "        if (name.indexOf(MARK) >= 0) {\n"
    "            StringBuilder clean = new StringBuilder(name.length());\n"
    "            for (int i = 0; i < name.length(); i++) {\n"
    "                char c = name.charAt(i);\n"
    "                if (c != MARK) {\n"
    "                    clean.append(c);\n"
    "                }\n"
    "            }\n"
    "            name = clean.toString();\n"
    "        }\n"
)
old = (
    "    public static String decorate(long userId, String name) {\n"
    "        if (name == null || userId == 0) {\n"
    "            return name;\n"
    "        }\n"
    + strip +
    "        try {\n"
    "            String badge = badgeOf(userId);\n"
    "            if (badge == null) {\n"
    "                return name;\n"
    "            }\n"
)
new = (
    "    public static String decorate(long userId, String name) {\n"
    "        if (name == null || userId == 0) {\n"
    "            return name;\n"
    "        }\n"
    + strip +
    "        try {\n"
    "            String badge = badgeOf(userId);\n"
    "            String qbIcon = \"\";\n"
    "            try { org.telegram.messenger.TelegyouQuests.Reward _qr = org.telegram.messenger.TelegyouQuests.activeReward(org.telegram.messenger.TelegyouQuests.TYPE_BADGE, userId); // telegyou:questbadge\n"
    "                if (_qr != null) qbIcon = _qr.icon; }\n"
    "            catch (Throwable ignored) {}\n"
    "            if (badge == null && qbIcon.length() > 0) {\n"
    "                return name + \" \" + qbIcon;\n"
    "            }\n"
    "            if (badge == null) {\n"
    "                return name;\n"
    "            }\n"
)
if s.count(old) == 1:
    s = s.replace(old, new, 1)
    print("questbadge: decorate продлён")
else:
    print("WARNING questbadge: блок decorate не найден однозначно")

open(p, "w", encoding="utf-8").write(s)
print("questbadge: готово")
PY
echo "questbadge: готово"
