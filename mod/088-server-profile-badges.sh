#!/bin/bash
set -e
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import install
install("TelegyouBadgeImage.java", "TMessagesProj/src/main/java/org/telegram/ui/")
p = "TMessagesProj/src/main/java/org/telegram/messenger/BadgeManager.java"
s = open(p, encoding="utf-8").read()
if "telegyou:server-profile-badge" in s:
    print("server profile badge already installed")
    raise SystemExit(0)

anchor = "    private static volatile long lastFetch = 0;"
fields = """    private static final java.util.concurrent.ConcurrentHashMap<Long, String> serverProfileBadges = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.ConcurrentHashMap<Long, String> serverProfileLabels = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.ConcurrentHashMap<Long, String> serverProfileDescriptions = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.ConcurrentHashMap<Long, String> serverProfileEmojis = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.ConcurrentHashMap<Long, Long> serverProfileBadgeTimes = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.ConcurrentHashMap<Long, Long> serverProfileBadgeGenerations = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Set<Long> serverProfileBadgeRequests = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<Long, Boolean>());
"""
if s.count(anchor) != 1:
    raise SystemExit("BadgeManager cache anchor not found uniquely")
s = s.replace(anchor, fields + anchor, 1)

anchor = "    public static CharSequence applyImages("
method = """    /** Render the server-selected inventory badge for a Telegram profile. */
    public static String decorateProfile(long userId, String name) { // telegyou:server-profile-badge
        if (name == null || userId == 0) return name;
        Long checked = serverProfileBadgeTimes.get(userId);
        long now = System.currentTimeMillis();
        if ((checked == null || now - checked > 60000L) && serverProfileBadgeRequests.add(userId)) {
            final long generation = serverProfileBadgeGenerations.getOrDefault(userId, 0L);
            org.telegram.ui.TelegyouTestQuest.profileBadge(userId, (result, error) -> {
                if (generation != serverProfileBadgeGenerations.getOrDefault(userId, 0L)) return;
                serverProfileBadgeRequests.remove(userId);
                if (error == null) {
                    JSONObject badge = result == null ? null : result.optJSONObject("badge");
                    if (badge == null || badge.optString("name", "").isEmpty()) {
                        serverProfileBadges.remove(userId);
                        serverProfileLabels.remove(userId);
                        serverProfileDescriptions.remove(userId);
                        serverProfileEmojis.remove(userId);
                    } else {
                        String key = badge.optString("name", "");
                        String icon = badge.optString("icon_emoji", "🏅");
                        String label = badge.optString("display_name", key);
                        String description = badge.optString("description", "");
                        String url = badge.optString("icon_url", "");
                        icons.put(key, icon);
                        if (url.startsWith("https://")) {
                            images.put(key, url);
                            loadServerProfileBadgeImage(key, url);
                        }
                        serverProfileBadges.put(userId, key);
                        serverProfileLabels.put(userId, label);
                        serverProfileDescriptions.put(userId, description);
                        serverProfileEmojis.put(userId, icon);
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
                boolean hasAsset = images.containsKey(serverBadge) || svgImages.containsKey(serverBadge);
                boolean hasImage = hasAsset && bitmapOf(serverBadge) != null;
                labels.put(serverBadge, serverProfileLabels.get(userId));
                return name + (hasImage ? String.valueOf(MARK) : " " + icon);
            }
        }
        return name;
    }

    public static void refreshServerProfileBadge(long userId) { // telegyou:refresh-server-badge
        if (userId <= 0) return;
        serverProfileBadgeGenerations.merge(userId, 1L, (a, b) -> a + b);
        serverProfileBadgeTimes.remove(userId);
        serverProfileBadgeRequests.remove(userId);
        serverProfileBadges.remove(userId);
        serverProfileLabels.remove(userId);
        serverProfileDescriptions.remove(userId);
        serverProfileEmojis.remove(userId);
        decorateProfile(userId, "");
        org.telegram.messenger.NotificationCenter.getGlobalInstance().postNotificationName(
                org.telegram.messenger.NotificationCenter.updateInterfaces,
                org.telegram.messenger.MessagesController.UPDATE_MASK_NAME);
    }

    private static java.io.File serverBadgeCacheFile(String url) {
        java.io.File dir = new java.io.File(ApplicationLoader.applicationContext.getCacheDir(), "telegyou_profile_badges");
        if (!dir.exists()) dir.mkdirs();
        return new java.io.File(dir, Integer.toHexString(url.hashCode()) + ".img");
    }

    private static android.graphics.Bitmap decodeServerBadgeFile(java.io.File file) {
        try {
            android.graphics.BitmapFactory.Options options = new android.graphics.BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeFile(file.getAbsolutePath(), options);
            if (options.outWidth <= 0 || options.outHeight <= 0) return null;
            int sample = 1;
            while (Math.max(options.outWidth, options.outHeight) / sample > 160) sample *= 2;
            options.inJustDecodeBounds = false;
            options.inSampleSize = sample;
            options.inPreferredConfig = android.graphics.Bitmap.Config.RGB_565;
            return android.graphics.BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        } catch (Throwable ignored) { return null; }
    }

    private static void loadServerProfileBadgeImage(final String key, final String url) {
        new Thread(() -> {
            java.net.HttpURLConnection c = null;
            java.io.File target = serverBadgeCacheFile(url);
            java.io.File temp = new java.io.File(target.getAbsolutePath() + ".tmp");
            android.graphics.Bitmap bitmap = target.exists() ? decodeServerBadgeFile(target) : null;
            try {
                if (bitmap == null) {
                    c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(12000);
                    c.setUseCaches(true);
                    try (java.io.InputStream in = c.getInputStream(); java.io.FileOutputStream out = new java.io.FileOutputStream(temp)) {
                        byte[] buffer = new byte[8192];
                        int count, total = 0;
                        while ((count = in.read(buffer)) > 0) {
                            total += count;
                            if (total > 8 * 1024 * 1024) throw new java.io.IOException("Badge image too large");
                            out.write(buffer, 0, count);
                        }
                        out.flush();
                    }
                    if (!temp.renameTo(target)) { temp.delete(); throw new java.io.IOException("Badge cache write failed"); }
                    bitmap = decodeServerBadgeFile(target);
                }
                if (bitmap != null) {
                    synchronized (bitmaps) { bitmaps.put(key, bitmap); }
                    org.telegram.messenger.AndroidUtilities.runOnUIThread(() ->
                            org.telegram.messenger.NotificationCenter.getGlobalInstance().postNotificationName(
                                    org.telegram.messenger.NotificationCenter.updateInterfaces,
                                    org.telegram.messenger.MessagesController.UPDATE_MASK_NAME));
                }
            } catch (Throwable ignored) {
                temp.delete();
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
print("server-selected profile badges enabled; refresh protection active")
PY
