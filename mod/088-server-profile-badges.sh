#!/bin/bash
set -e
python3 - <<'PY'
p = "TMessagesProj/src/main/java/org/telegram/messenger/BadgeManager.java"
s = open(p, encoding="utf-8").read()
if "telegyou:server-profile-badge" in s:
    print("server profile badge already installed")
    raise SystemExit(0)

anchor = "    private static volatile long lastFetch = 0;"
fields = """    private static final java.util.concurrent.ConcurrentHashMap<Long, String> serverProfileBadges = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.ConcurrentHashMap<Long, Long> serverProfileBadgeTimes = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Set<Long> serverProfileBadgeRequests = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<Long, Boolean>());
"""
if s.count(anchor) != 1:
    raise SystemExit("BadgeManager cache anchor not found uniquely")
s = s.replace(anchor, fields + anchor, 1)

anchor = "    /** Заменяет эмодзи значка на картинку (вызывается из Emoji.replaceEmoji). */"
method = """    /** Render the server-selected inventory badge for a Telegram profile. */
    public static String decorateProfile(long userId, String name) { // telegyou:server-profile-badge
        if (name == null || userId == 0) return name;
        Long checked = serverProfileBadgeTimes.get(userId);
        long now = System.currentTimeMillis();
        if ((checked == null || now - checked > 60000L) && serverProfileBadgeRequests.add(userId)) {
            org.telegram.ui.TelegyouTestQuest.profileBadge(userId, (result, error) -> {
                serverProfileBadgeRequests.remove(userId);
                if (error == null) {
                    JSONObject badge = result == null ? null : result.optJSONObject("badge");
                    if (badge == null || badge.optString("name", "").isEmpty()) {
                        serverProfileBadges.remove(userId);
                    } else {
                        String key = badge.optString("name", "");
                        String icon = badge.optString("icon_emoji", "🏅");
                        String url = badge.optString("icon_url", "");
                        icons.put(key, icon);
                        if (url.startsWith("https://")) {
                            images.put(key, url);
                            loadServerProfileBadgeImage(key, url);
                        }
                        serverProfileBadges.put(userId, key);
                    }
                    serverProfileBadgeTimes.put(userId, System.currentTimeMillis());
                    org.telegram.messenger.NotificationCenter.getGlobalInstance().postNotificationName(
                            org.telegram.messenger.NotificationCenter.updateInterfaces,
                            org.telegram.messenger.MessagesController.UPDATE_MASK_NAME);
                }
            });
        }
        String serverBadge = serverProfileBadges.get(userId);
        if (serverBadge != null) {
            String icon = icons.get(serverBadge);
            if (icon != null) {
                boolean hasImage = (images.containsKey(serverBadge) || svgImages.containsKey(serverBadge))
                        && bitmapOf(serverBadge) != null;
                return name + " " + icon + (hasImage ? String.valueOf(MARK) : "");
            }
        }
        return decorate(userId, name);
    }

    private static void loadServerProfileBadgeImage(final String key, final String url) {
        new Thread(() -> {
            java.net.HttpURLConnection c = null;
            try {
                c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(10000);
                android.graphics.Bitmap bitmap = android.graphics.BitmapFactory.decodeStream(c.getInputStream());
                if (bitmap != null) {
                    synchronized (bitmaps) { bitmaps.put(key, bitmap); }
                    org.telegram.messenger.NotificationCenter.getGlobalInstance().postNotificationName(
                            org.telegram.messenger.NotificationCenter.updateInterfaces,
                            org.telegram.messenger.MessagesController.UPDATE_MASK_NAME);
                }
            } catch (Throwable ignored) {
            } finally {
                if (c != null) c.disconnect();
            }
        }, "telegyou-profile-badge-image").start();
    }

"""
if s.count(anchor) != 1:
    raise SystemExit("BadgeManager image anchor not found uniquely")
s = s.replace(anchor, method + anchor, 1)
open(p, "w", encoding="utf-8").write(s)
print("server-selected profile badges enabled")
PY
