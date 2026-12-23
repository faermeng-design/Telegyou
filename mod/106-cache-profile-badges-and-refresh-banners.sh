#!/bin/bash
set -e
python3 - <<'PY'
from pathlib import Path

# Profile names can be rendered many times by Telegram. Cache badge lookups for five
# minutes; inventory equip explicitly invalidates the current user's entry.
p = Path("TMessagesProj/src/main/java/org/telegram/messenger/BadgeManager.java")
s = p.read_text(encoding="utf-8")
old = "if ((checked == null || now - checked > 60000L) && serverProfileBadgeRequests.add(userId)) {"
new = "if ((checked == null || now - checked > 300000L) && serverProfileBadgeRequests.add(userId)) { // telegyou:badge-cache-five-min"
if "telegyou:badge-cache-five-min" not in s:
    if s.count(old) != 1:
        raise SystemExit("badge cache TTL anchor missing or ambiguous")
    p.write_text(s.replace(old, new, 1), encoding="utf-8")

# An open banner gallery needs a refresh action to fetch posts uploaded by other users.
p = Path("TMessagesProj/src/main/java/org/telegram/ui/TelegyouBannerFragment.java")
s = p.read_text(encoding="utf-8")
if "telegyou:banner-refresh-control" not in s:
    anchor = '        content.addView(status, matchWrap());\n'
    button = '''        content.addView(status, matchWrap());
        TextView refresh = text(context, "↻  Обновить список", 14, Theme.key_windowBackgroundWhiteBlackText); // telegyou:banner-refresh-control
        refresh.setGravity(Gravity.CENTER);
        refresh.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(12), AndroidUtilities.dp(12), AndroidUtilities.dp(12));
        refresh.setOnClickListener(v -> {
            if (status != null) status.setText("Обновляю список баннеров…");
            loadBanners();
        });
        content.addView(refresh, matchWrap());
'''
    if s.count(anchor) != 1:
        raise SystemExit("banner status anchor missing or ambiguous")
    s = s.replace(anchor, button, 1)
    old = "if (content.getChildCount() > 3) content.removeViews(3, content.getChildCount() - 3);"
    new = "if (content.getChildCount() > 4) content.removeViews(4, content.getChildCount() - 4);"
    if s.count(old) != 1:
        raise SystemExit("banner list clear anchor missing or ambiguous")
    s = s.replace(old, new, 1)
    p.write_text(s, encoding="utf-8")
PY
