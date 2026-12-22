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
old = (
    "    public static String decorate(long userId, String name) {\n"
    "        if (name == null || userId == 0) {\n"
    "            return name;\n"
    "        }\n"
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


# Wire the Supabase-selected badge into the user's profile name.
python3 - <<'PY'
p = "TMessagesProj/src/main/java/org/telegram/ui/ProfileActivity.java"
s = open(p, encoding="utf-8").read()
old = """                nameTextView.setText(newString);
                if (simpleActionBar != null) {
                    simpleActionBar.setTitle(newString);
                }"""
new = """                newString = org.telegram.messenger.BadgeManager.decorateProfile(user.id, newString.toString()); // telegyou:user-profile-badge
                try {
                    newString = Emoji.replaceEmoji(newString, nameTextView.getPaint().getFontMetricsInt(), false);
                } catch (Exception ignore) {
                }
                nameTextView.setText(newString);
                if (simpleActionBar != null) {
                    simpleActionBar.setTitle(newString);
                }"""
if "telegyou:user-profile-badge" in s:
    print("profilebadge: уже подключено")
elif s.count(old) != 1:
    print("WARNING profilebadge: место вывода имени не найдено однозначно", s.count(old))
else:
    s = s.replace(old, new, 1)
    open(p, "w", encoding="utf-8").write(s)
    print("profilebadge: бейдж подключён к имени профиля")
PY
