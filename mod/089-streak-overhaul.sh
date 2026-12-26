#!/bin/bash
# Telegyou 4.0.0 — finish the streak screens, lifecycle and M3 plane UI.
set -e

python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import install, to_ascii

B = "TMessagesProj/src/main/java/org/telegram/"
for name in (
    "TelegyouPlaneView.java",
    "TelegyouStreakListFragment.java",
    "TelegyouStreakFragment.java",
):
    install(name, B + "ui/")
install("TelegyouStreakPill.java", B + "messenger/")

# Keep the animated plane attached to the actual text baseline during profile expansion.
p = B + "ui/ProfileActivity.java"
s = open(p, encoding="utf-8").read()
if "TelegyouStreak.profileName(" not in s:
    old = "nameTextView.setText(newString);"
    if s.count(old) != 1: raise SystemExit("profile name anchor missing")
    s = s.replace(old, "nameTextView.setText(myProfile || userId == getUserConfig().getClientUserId() ? newString : org.telegram.messenger.TelegyouStreak.profileName(userId, newString, nameTextView));")
    s = s.replace("simpleActionBar.setTitle(newString);",
                  "simpleActionBar.setTitle(myProfile || userId == getUserConfig().getClientUserId() ? newString : org.telegram.messenger.TelegyouStreak.decorateName(userId, newString));")
    open(p, "w", encoding="utf-8").write(s)

# Conversation header: static state-aware plane badge (never animated in chat).
p = B + "ui/ChatActivity.java"
s = open(p, encoding="utf-8").read()
old = "avatarContainer.setTitle(AndroidUtilities.removeRTL(AndroidUtilities.removeDiacritics(UserObject.getUserName(user))), user.scam, user.fake, user.verified, user.premium, user.emoji_status, animated);"
new = "avatarContainer.setTitle(org.telegram.messenger.TelegyouStreak.decorateName(dialog_id, AndroidUtilities.removeRTL(AndroidUtilities.removeDiacritics(UserObject.getUserName(user)))), user.scam, user.fake, user.verified, user.premium, user.emoji_status, animated); // telegyou:streak-chat-title"
if "telegyou:streak-chat-title" not in s:
    if s.count(old) != 1:
        raise SystemExit("streak 3.9.0: ChatActivity user title anchor missing")
    s = s.replace(old, new, 1)

old2 = "avatarContainer.setTitle(AndroidUtilities.removeRTL(AndroidUtilities.removeDiacritics(UserObject.getUserName(currentUser))), currentUser.scam, currentUser.fake, spam, currentUser.verified, premium, emojiStatus, animated);"
new2 = "avatarContainer.setTitle(org.telegram.messenger.TelegyouStreak.decorateName(dialog_id, AndroidUtilities.removeRTL(AndroidUtilities.removeDiacritics(UserObject.getUserName(currentUser)))), currentUser.scam, currentUser.fake, spam, currentUser.verified, premium, emojiStatus, animated); // telegyou:streak-chat-title-2"
if "telegyou:streak-chat-title-2" not in s:
    if s.count(old2) != 1:
        raise SystemExit("streak 3.9.0: ChatActivity current user title anchor missing")
    s = s.replace(old2, new2, 1)
for who in ("user", "currentUser"):
    name = "AndroidUtilities.removeRTL(AndroidUtilities.removeDiacritics(UserObject.getUserName(" + who + ")))"
    s = s.replace("avatarContainer.setTitle(" + name,
                  "avatarContainer.setTitle(org.telegram.messenger.TelegyouStreak.decorateName(dialog_id, " + name + ")")
open(p, "w", encoding="utf-8").write(s)

print("streak 3.9.0: animated profile/list/detail and static chat badge installed")
PY
echo "streak 3.9.0: ready"
