#!/bin/bash
set -e
python3 - <<'PY'
from pathlib import Path

manager = Path("TMessagesProj/src/main/java/org/telegram/messenger/BadgeManager.java")
s = manager.read_text(encoding="ascii")
if "telegyou:public-bot-badges" not in s:
    anchor = "private static volatile Map<String, String> channels = new HashMap<>();"
    if s.count(anchor) != 1:
        raise SystemExit("public bot badge: channels field anchor not found uniquely")
    s = s.replace(anchor, anchor + "\n    private static volatile Map<String, String> botUsers = new HashMap<>();", 1)

    anchor = "channels = newChannels;"
    if s.count(anchor) != 1:
        raise SystemExit("public bot badge: channels parse anchor not found uniquely")
    extra = """Map<String, String> newBotUsers = new HashMap<>();
            JSONObject botsObj = root.optJSONObject("bots");
            if (botsObj != null) {
                Iterator<String> botIt = botsObj.keys();
                while (botIt.hasNext()) {
                    String botName = botIt.next();
                    newBotUsers.put(botName.toLowerCase(), botsObj.optString(botName));
                }
            }
            botUsers = newBotUsers;
            """
    s = s.replace(anchor, extra + anchor, 1)

    method = """
    /** Decorate bot accounts by public username and people by their server-selected badge. */
    public static String decorateUser(org.telegram.tgnet.TLRPC.User user, String title) { // telegyou:public-bot-badges
        if (user == null || title == null) return title;
        try {
            ensureLoaded();
            String username = user.username == null ? "" : user.username.toLowerCase();
            String badge = botUsers.get(username);
            if (badge == null) return decorate(user.id, title);
            String icon = icons.get(badge);
            if (icon == null) return title;
            boolean hasImage = (images.containsKey(badge) || svgImages.containsKey(badge)) && bitmapOf(badge) != null;
            return title + " " + icon + (hasImage ? String.valueOf(MARK) : "");
        } catch (Throwable ignored) {
            return title;
        }
    }
"""
    i = s.rstrip().rfind("}")
    s = s[:i] + method + s[i:]
    manager.write_text(s, encoding="ascii")

def replace_once(path, old, new, label):
    p = Path(path)
    text = p.read_text(encoding="utf-8")
    if new in text:
        print(label + ": already patched")
        return
    if text.count(old) != 1:
        raise SystemExit(label + ": anchor not found uniquely")
    p.write_text(text.replace(old, new, 1), encoding="utf-8")

replace_once(
    "TMessagesProj/src/main/java/org/telegram/ui/ProfileActivity.java",
    "CharSequence newString = UserObject.getUserName(user);",
    "CharSequence newString = org.telegram.messenger.BadgeManager.decorateUser(user, UserObject.getUserName(user));",
    "profile user title")
replace_once(
    "TMessagesProj/src/main/java/org/telegram/ui/Cells/DialogCell.java",
    "nameString = AndroidUtilities.escape(UserObject.getUserName(user));",
    "nameString = org.telegram.messenger.BadgeManager.decorateUser(user, AndroidUtilities.escape(UserObject.getUserName(user)));",
    "dialog user title")
replace_once(
    "TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java",
    "avatarContainer.setTitle(AndroidUtilities.removeRTL(AndroidUtilities.removeDiacritics(UserObject.getUserName(user))), user.scam",
    "avatarContainer.setTitle(org.telegram.messenger.BadgeManager.decorateUser(user, AndroidUtilities.removeRTL(AndroidUtilities.removeDiacritics(UserObject.getUserName(user)))), user.scam",
    "chat user title")
PY
