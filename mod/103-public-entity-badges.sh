#!/bin/bash
set -e
python3 - <<'PY'
from pathlib import Path

manager = Path("TMessagesProj/src/main/java/org/telegram/messenger/BadgeManager.java")
s = manager.read_text(encoding="utf-8")
if "telegyou:public-bot-badges" not in s:
    anchor = "private static volatile Map<String, String> channels = new HashMap<>();"
    if s.count(anchor) != 1:
        raise SystemExit("public bot badge: channels field anchor not found uniquely")
    s = s.replace(anchor, anchor + "\n    private static volatile Map<String, String> botUsers = new HashMap<>();\n    private static final java.util.concurrent.ConcurrentHashMap<String, String> publicEntityBadges = new java.util.concurrent.ConcurrentHashMap<>();\n    private static final java.util.concurrent.ConcurrentHashMap<String, Long> publicEntityBadgeTimes = new java.util.concurrent.ConcurrentHashMap<>();\n    private static final java.util.Set<String> publicEntityBadgeRequests = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<String, Boolean>());", 1)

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
            String badge = entityBadge(username);
            if (badge == null) badge = botUsers.get(username);
            if (badge == null) return decorate(user.id, title);
            String icon = icons.get(badge);
            if (icon == null) return title;
            boolean hasImage = (images.containsKey(badge) || svgImages.containsKey(badge)) && bitmapOf(badge) != null;
            return title + (hasImage ? String.valueOf(MARK) : " " + icon);
        } catch (Throwable ignored) { return title; }
    }

    public static String entityBadge(String username) { // telegyou:server-entity-badges
        if (username == null) return null;
        String key = username.replaceFirst("^@+", "").toLowerCase();
        if (!key.matches("[a-z0-9_]{5,32}")) return null;
        try {
            if (!org.telegram.ui.TelegyouDataConsent.isPaired(ApplicationLoader.applicationContext)) return null;
        } catch (Throwable ignored) { return null; }
        Long checked = publicEntityBadgeTimes.get(key);
        if ((checked == null || System.currentTimeMillis() - checked > 300000L) && publicEntityBadgeRequests.add(key)) {
            try {
                org.telegram.ui.TelegyouTestQuest.call("entity_badge", new org.json.JSONObject().put("username", key), (result, error) -> {
                    publicEntityBadgeRequests.remove(key);
                    if (error != null) return;
                    org.json.JSONObject badge = result == null ? null : result.optJSONObject("badge");
                    if (badge == null || badge.optString("name", "").isEmpty()) {
                        publicEntityBadges.remove(key);
                    } else {
                        String name = badge.optString("name", "");
                        icons.put(name, badge.optString("icon_emoji", "🏅"));
                        labels.put(name, badge.optString("display_name", name));
                        String url = badge.optString("icon_url", "");
                        if (url.startsWith("https://")) {
                            images.put(name, url);
                            loadServerProfileBadgeImage(name, url);
                        }
                        publicEntityBadges.put(key, name);
                    }
                    publicEntityBadgeTimes.put(key, System.currentTimeMillis());
                    org.telegram.messenger.NotificationCenter.getGlobalInstance().postNotificationName(
                            org.telegram.messenger.NotificationCenter.updateInterfaces,
                            org.telegram.messenger.MessagesController.UPDATE_MASK_NAME);
                });
            } catch (Throwable ignored) { publicEntityBadgeRequests.remove(key); }
        }
        return publicEntityBadges.get(key);
    }

    public static void refreshEntityBadge(String username) { // telegyou:refresh-entity-badge
        if (username == null) return;
        String key = username.replaceFirst("^@+", "").toLowerCase();
        publicEntityBadges.remove(key);
        publicEntityBadgeTimes.remove(key);
        publicEntityBadgeRequests.remove(key);
        org.telegram.messenger.NotificationCenter.getGlobalInstance().postNotificationName(
                org.telegram.messenger.NotificationCenter.updateInterfaces,
                org.telegram.messenger.MessagesController.UPDATE_MASK_NAME);
    }
"""
    i = s.rstrip().rfind("}")
    s = s[:i] + method + s[i:]
    manager.write_text(s, encoding="utf-8")

def replace_once(path, old, new, label):
    p = Path(path)
    text = p.read_text(encoding="utf-8")
    if new in text:
        print(label + ": already patched")
        return
    if text.count(old) != 1:
        print(label + ": anchor not found uniquely; skipped")
        return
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
