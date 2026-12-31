#!/bin/bash
set -e
python3 - <<'PY'
from pathlib import Path

# Patch the WebView Java source that backs the exact settings screen shown in the screenshots.
p = Path("TMessagesProj/src/main/java/org/telegram/ui/TelegyouWebFragment.java")
if p.exists():
    s = p.read_text(encoding="utf-8")
    if "telegyou:live-server-stats" not in s:
        anchor = """        @JavascriptInterface
        public void setFlag(String key, boolean value) {"""
        method = """        @JavascriptInterface
        public void refreshServerStats() { // telegyou:live-server-stats
            org.telegram.ui.TelegyouTestQuest.call("server_stats", (result, error) -> {
                if (web == null) return;
                boolean connected = error == null && result != null && result.optBoolean("connected", false);
                int state = error!=null || result==null || result.optBoolean("unverified",false)
                        ? 2 : (result.optBoolean("cached",false) ? 1 : 0);
                int count = error == null && result != null ? result.optInt("connected_users", -1) : -1;
                AndroidUtilities.runOnUIThread(() -> {
                    if (web != null) web.evaluateJavascript(
                            "window.updateServerStatus && window.updateServerStatus(" + connected + "," + count + "," + state + ");", null);
                });
            });
        }

"""
        if s.count(anchor) != 1:
            raise SystemExit("web bridge anchor missing for live server count")
        s = s.replace(anchor, method + anchor, 1)
    old_finished = """                loaded = true;
                updateFont();"""
    new_finished = """                loaded = true;
                updateFont();
                new Bridge().refreshServerStats();"""
    if new_finished not in s:
        if s.count(old_finished) != 1:
            raise SystemExit("web page-finished anchor missing")
        s = s.replace(old_finished, new_finished, 1)
    open_code = """                } else if ("connect".equals(page)) {
                    TelegyouDataConsent.openFromSettings(getParentActivity());
                } else if ("quests".equals(page)) {
                    presentFragment(new TelegyouQuestsFragment());
                } else if ("inventory".equals(page)) {
                    presentFragment(new TelegyouInventoryFragment());
                } else if ("security".equals(page)) {"""
    if open_code not in s:
        open_anchor = '                } else if ("security".equals(page)) {'
        if open_anchor not in s:
            open_anchor = '                } else if ("more".equals(page)) {'
        if s.count(open_anchor) != 1:
            raise SystemExit("web native-open anchor missing")
        s = s.replace(open_anchor, open_code, 1)
    p.write_text(s, encoding="utf-8")

# Keep the M3 home, connection count, quests, and inventory on the native Android screen.
p = Path("TMessagesProj/src/main/java/org/telegram/ui/SettingsActivity.java")
if p.exists():
    settings = p.read_text(encoding="utf-8")
    old = "presentSettingFragment(new TelegyouWebFragment());"
    new = "presentSettingFragment(new TelegyouSettingsFragment());"
    if old in settings:
        p.write_text(settings.replace(old, new, 1), encoding="utf-8")

# The badge image stays in one fixed square and is cropped proportionally, not shrunk
# to its own varying transparent canvas.
p = Path("TMessagesProj/src/main/java/org/telegram/ui/TelegyouInventoryFragment.java")
if p.exists():
    s = p.read_text(encoding="utf-8")
    s = s.replace("icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);",
                  "icon.setScaleType(ImageView.ScaleType.CENTER_CROP);")
    s = s.replace("iconHolder.addView(icon, new FrameLayout.LayoutParams(-1, -1));",
                  "iconHolder.addView(icon, new FrameLayout.LayoutParams(AndroidUtilities.dp(42), AndroidUtilities.dp(42), Gravity.CENTER));")
    p.write_text(s, encoding="utf-8")

# Route the inventory-selected badge into Telegram's real user-name rendering hooks.
p = Path("TMessagesProj/src/main/java/org/telegram/messenger/BadgeManager.java")
if p.exists():
    s = p.read_text(encoding="utf-8")
    # Enlarge inline badge artwork consistently wherever Telegram applies BadgeManager spans.
    s = s.replace("int telegyouSize = (int) (size * 0.9f);", "int telegyouSize = (int) (size * 1.25f);")
    s = s.replace("int telegyouSize = (int) (size * 1.2f);", "int telegyouSize = (int) (size * 1.25f);")
    if "public static String decorateUser(" not in s:
        anchor = "    public static String entityBadge("
        if anchor not in s:
            anchor = "    public static String decorateChat("
        method = """    public static String decorateUser(org.telegram.tgnet.TLRPC.User user, String title) { // telegyou:active-profile-name
        if (user == null || title == null || title.isEmpty() || isAlreadyDecorated(title)) return title;
        if (user.bot) {
            String entity = user.username == null ? null : entityBadge(user.username);
            if (entity != null) {
                String icon = iconOf(entity);
                boolean hasImage = (images.containsKey(entity) || svgImages.containsKey(entity)) && bitmapOf(entity) != null;
                return title + formatBadgeSuffix(entity, icon, hasImage);
            }
            return title;
        }
        return decorateProfile(user.id, title);
    }

"""
        if anchor not in s:
            raise SystemExit("BadgeManager user decorator insertion anchor missing")
        s = s.replace(anchor, method + anchor, 1)
    p.write_text(s, encoding="utf-8")

# This is the actual profile/list/chat title path; do not depend on the failed #103 script.
hooks = [
    ("TMessagesProj/src/main/java/org/telegram/ui/ProfileActivity.java",
     "CharSequence newString = UserObject.getUserName(user);",
     "CharSequence newString = org.telegram.messenger.BadgeManager.decorateUser(user, UserObject.getUserName(user));"),
    ("TMessagesProj/src/main/java/org/telegram/ui/Cells/DialogCell.java",
     "nameString = AndroidUtilities.escape(UserObject.getUserName(user));",
     "nameString = org.telegram.messenger.BadgeManager.decorateUser(user, AndroidUtilities.escape(UserObject.getUserName(user)));"),
    ("TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java",
     "avatarContainer.setTitle(AndroidUtilities.removeRTL(AndroidUtilities.removeDiacritics(UserObject.getUserName(user))), user.scam",
     "avatarContainer.setTitle(org.telegram.messenger.BadgeManager.decorateUser(user, AndroidUtilities.removeRTL(AndroidUtilities.removeDiacritics(UserObject.getUserName(user)))), user.scam"),
]
for name, old, new in hooks:
    p = Path(name)
    if not p.exists():
        continue
    s = p.read_text(encoding="utf-8")
    if new not in s and old in s:
        s = s.replace(old, new, 1)
        p.write_text(s, encoding="utf-8")
PY
