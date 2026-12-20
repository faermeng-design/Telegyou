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

# The profile of a person with a streak gets the animated M3 plane.
p = B + "ui/ProfileActivity.java"
s = open(p, encoding="utf-8").read()
anchor = "        avatarContainer2.addView(nameTextView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 109, -6, 0, 0));\n"
if "telegyou:profile-streak-plane" not in s:
    if s.count(anchor) != 1:
        raise SystemExit("streak 3.9.0: ProfileActivity header anchor missing")
    addition = anchor + to_ascii("""        try { // telegyou:profile-streak-plane
            if (userId != 0 && userId != getUserConfig().getClientUserId()) {
                org.telegram.messenger.TelegyouStreak.Entry _streak = org.telegram.messenger.TelegyouStreak.get(userId);
                if (_streak != null && (_streak.days >= 3 || ((_streak.brokenAt != 0 || _streak.ended) && _streak.bestDays >= 3))) {
                    String _streakState = org.telegram.messenger.TelegyouStreak.visualState(_streak);
                    _streak = org.telegram.messenger.TelegyouStreak.get(userId);
                    if (_streak != null) {
                        TelegyouPlaneView _streakPlane = new TelegyouPlaneView(context);
                        _streakPlane.setStreakDays(_streak.ended ? 0 : _streak.days);
                        _streakPlane.setState(_streakState, true);
                        _streakPlane.setContentDescription(org.telegram.messenger.TelegyouLang.t("Стрик"));
                        avatarContainer2.addView(_streakPlane, LayoutHelper.createFrame(42, 42, Gravity.RIGHT | Gravity.TOP, 0, 20, 14, 0));
                    }
                }
            }
        } catch (Throwable ignored) {}
""")
    s = s.replace(anchor, addition, 1)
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
open(p, "w", encoding="utf-8").write(s)

print("streak 3.9.0: animated profile/list/detail and static chat badge installed")
PY
echo "streak 3.9.0: ready"

