#!/bin/bash
set -e
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import install, to_ascii
install("TelegyouBadgeImage.java", "TMessagesProj/src/main/java/org/telegram/ui/")
p = "TMessagesProj/src/main/java/org/telegram/messenger/BadgeManager.java"
s = open(p, encoding="utf-8").read()
if "telegyou:server-profile-badge" in s:
    print("server profile badge already installed")
    raise SystemExit(0)

anchor = "    private static volatile long lastFetch = 0;"
fields = """    public static final char WORD_JOINER = '\\u2060';
    private static final java.util.List<String> badgeTagOrder = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final java.util.concurrent.ConcurrentHashMap<String, Integer> badgeTagIds = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.ConcurrentHashMap<Long, String> serverProfileBadges = new java.util.concurrent.ConcurrentHashMap<>();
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

# Allow bitmapOf(name) to resolve already-cached https server badge files on frame 1.
bmp_anchor = "            File f = imageFile(name);"
bmp_server_check = """            if (org.telegram.ui.TelegyouBadgeImage.preferBundled(name)) {
                Bitmap local = android.graphics.BitmapFactory.decodeResource(ApplicationLoader.applicationContext.getResources(),
                        org.telegram.ui.TelegyouBadgeImage.bundled(name));
                if (local != null) { bitmaps.put(name, local); return local; }
            }
            String remoteUrl = images.get(name);
            if (remoteUrl != null && remoteUrl.startsWith("https://")) {
                File cachedRemote = serverBadgeCacheFile(remoteUrl);
                if (cachedRemote.exists()) {
                    Bitmap remoteBmp = decodeServerBadgeFile(cachedRemote);
                    if (remoteBmp != null) {
                        bitmaps.put(name, remoteBmp);
                        return remoteBmp;
                    }
                }
            }
            int fallbackId = org.telegram.ui.TelegyouBadgeImage.bundled(name);
            if (fallbackId != 0) {
                Bitmap fallback = BitmapFactory.decodeResource(ApplicationLoader.applicationContext.getResources(), fallbackId);
                if (fallback != null) bitmaps.put(name, fallback);
                return fallback;
            }
            if (remoteUrl != null && remoteUrl.startsWith("https://")) {
                return null; // Never substitute a legacy asset for a server URL.
            }
            File f = imageFile(name);"""
if s.count(bmp_anchor) != 1:
    raise SystemExit("BadgeManager bitmapOf anchor not found uniquely")
s = s.replace(bmp_anchor, bmp_server_check, 1)

anchor = "    public static CharSequence applyImages("
method = """    public static String tagForBadge(String key) {
        if (key == null || key.isEmpty()) return "";
        Integer idx = badgeTagIds.get(key);
        if (idx == null) {
            synchronized (badgeTagOrder) {
                idx = badgeTagIds.get(key);
                if (idx == null) {
                    if (badgeTagOrder.size() >= 255) return "";
                    idx = badgeTagOrder.size();
                    badgeTagOrder.add(key);
                    badgeTagIds.put(key, idx);
                }
            }
        }
        int v = idx.intValue();
        char[] bits = new char[8];
        for (int b = 7; b >= 0; b--) {
            bits[7 - b] = ((v >> b) & 1) == 1 ? '\\u200C' : '\\u200B';
        }
        return new String(bits);
    }

    public static String badgeFromTag(CharSequence cs, int markIndex) {
        if (cs == null || markIndex < 8) return null;
        int v = 0;
        for (int i = markIndex - 8; i < markIndex; i++) {
            char c = cs.charAt(i);
            if (c == '\\u200B') {
                v = (v << 1);
            } else if (c == '\\u200C') {
                v = (v << 1) | 1;
            } else {
                return null;
            }
        }
        return v >= 0 && v < badgeTagOrder.size() ? badgeTagOrder.get(v) : null;
    }

    public static boolean isAlreadyDecorated(CharSequence text) {
        if (text == null) return false;
        return TextUtils.indexOf(text, MARK) >= 0 || TextUtils.indexOf(text, WORD_JOINER) >= 0;
    }

    public static String formatBadgeSuffix(String badgeKey, String icon, boolean hasImage) {
        if (icon == null || icon.isEmpty()) icon = "\\uD83C\\uDFC5";
        if (hasImage) {
            return " " + icon + tagForBadge(badgeKey) + String.valueOf(MARK);
        }
        return " " + icon + String.valueOf(WORD_JOINER);
    }

    public static void notifyBadgesChanged() {
        org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
            int mask = org.telegram.messenger.MessagesController.UPDATE_MASK_NAME
                    | org.telegram.messenger.MessagesController.UPDATE_MASK_ALL;
            for (int a = 0; a < org.telegram.messenger.UserConfig.MAX_ACCOUNT_COUNT; a++) {
                try {
                    org.telegram.messenger.NotificationCenter.getInstance(a).postNotificationName(
                            org.telegram.messenger.NotificationCenter.updateInterfaces, mask);
                } catch (Throwable ignored) {}
            }
            try {
                org.telegram.messenger.NotificationCenter.getGlobalInstance().postNotificationName(
                        org.telegram.messenger.NotificationCenter.updateInterfaces, mask);
            } catch (Throwable ignored) {}
        });
    }

    /** Render the server-selected inventory badge for a Telegram profile. */
    public static String decorateProfile(long userId, String name) { // telegyou:server-profile-badge
        if (name == null || userId <= 0) return name;
        if (isAlreadyDecorated(name)) return name;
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
                        String icon = badge.optString("icon_emoji", "\\uD83C\\uDFC5");
                        if (icon.isEmpty()) icon = "\\uD83C\\uDFC5";
                        String label = badge.optString("display_name", key);
                        String description = badge.optString("description", "");
                        String url = badge.optString("icon_url", "");
                        icons.put(key, icon);
                        labels.put(key, label);
                        if (!description.isEmpty()) infos.put(key, description);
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
                    notifyBadgesChanged();
                } else {
                    // Back off for 15s on transient/unpaired error to prevent per-frame thread churn.
                    serverProfileBadgeTimes.put(userId, System.currentTimeMillis() - 285000L);
                }
            });
        }
        if (name.isEmpty()) return name;
        String serverBadge = serverProfileBadges.get(userId);
        if (serverBadge != null) {
            String icon = serverProfileEmojis.get(userId);
            if (icon == null || icon.isEmpty()) icon = icons.get(serverBadge);
            if (icon != null && !icon.isEmpty()) {
                boolean hasAsset = org.telegram.ui.TelegyouBadgeImage.bundled(serverBadge) != 0 || images.containsKey(serverBadge) || svgImages.containsKey(serverBadge);
                boolean hasImage = hasAsset && bitmapOf(serverBadge) != null;
                String lbl = serverProfileLabels.get(userId);
                if (lbl != null) labels.put(serverBadge, lbl);
                return name + formatBadgeSuffix(serverBadge, icon, hasImage);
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
        notifyBadgesChanged();
    }

    private static java.io.File serverBadgeCacheFile(String url) {
        java.io.File dir = new java.io.File(ApplicationLoader.applicationContext.getCacheDir(), "telegyou_profile_badges_v2");
        if (!dir.exists()) dir.mkdirs();
        return new java.io.File(dir, Integer.toHexString(url.hashCode()) + ".img");
    }

    private static android.graphics.Bitmap decodeServerBadgeFile(java.io.File file) {
        try {
            byte[] head = new byte[1024];
            int readBytes;
            try (java.io.FileInputStream fin = new java.io.FileInputStream(file)) {
                readBytes = fin.read(head);
            }
            if (readBytes > 0) {
                String header = new String(head, 0, readBytes, "UTF-8");
                if (header.contains("<svg") || header.contains("<?xml")) {
                    android.graphics.Bitmap svgBmp = null;
                    try { svgBmp = TelegyouSvg.render(file, 192); } catch (Throwable ignored) {}
                    if (svgBmp == null) {
                        try { svgBmp = SvgHelper.getBitmap(file, 192, 192, false); } catch (Throwable ignored) {}
                    }
                    if (svgBmp != null) return svgBmp;
                }
            }
            android.graphics.BitmapFactory.Options options = new android.graphics.BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeFile(file.getAbsolutePath(), options);
            if (options.outWidth <= 0 || options.outHeight <= 0) return null;
            int sample = 1;
            while (Math.max(options.outWidth, options.outHeight) / sample > 192) sample *= 2;
            options.inJustDecodeBounds = false;
            options.inSampleSize = sample;
            options.inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888;
            return android.graphics.BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        } catch (Throwable ignored) { return null; }
    }

    private static void loadServerProfileBadgeImage(final String key, final String url) {
        if (org.telegram.ui.TelegyouBadgeImage.preferBundled(key)) return;
        new Thread(() -> {
            java.net.HttpURLConnection c = null;
            java.io.File target = serverBadgeCacheFile(url);
            java.io.File temp = new java.io.File(target.getAbsolutePath() + ".tmp");
            android.graphics.Bitmap bitmap = target.exists() && System.currentTimeMillis() - target.lastModified() < 3600000L ? decodeServerBadgeFile(target) : null;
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
                    if (target.exists()) target.delete();
                    if (!temp.renameTo(target)) { temp.delete(); throw new java.io.IOException("Badge cache write failed"); }
                    bitmap = decodeServerBadgeFile(target);
                }
                if (bitmap != null && url.equals(images.get(key))) {
                    synchronized (bitmaps) { if (url.equals(images.get(key))) bitmaps.put(key, bitmap); }
                    notifyBadgesChanged();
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

# Upgrade applyImages to resolve exact tagged badges first (avoiding shared-emoji collisions like 🎨),
# then fall back to legacy emoji+MARK matching for untagged channel badges.
loop_old = """                if (sp.charAt(i) != MARK) {
                    continue;
                }
                for (Map.Entry<String, String> e : icons.entrySet()) {"""
loop_new = """                if (sp.charAt(i) != MARK) {
                    continue;
                }
                String taggedBadge = badgeFromTag(sp, i);
                if (taggedBadge != null) {
                    Bitmap taggedBmp = bitmapOf(taggedBadge);
                    if (taggedBmp != null) {
                        String taggedIcon = iconOf(taggedBadge);
                        int tagStart = i - 8;
                        int spanStart = (!taggedIcon.isEmpty() && tagStart >= taggedIcon.length()
                                && taggedIcon.equals(sp.subSequence(tagStart - taggedIcon.length(), tagStart).toString()))
                                ? (tagStart - taggedIcon.length()) : tagStart;
                        Drawable d = makeDrawable(taggedBadge, taggedBmp);
                        int telegyouSize = (int) (size * 1.25f);
                        d.setBounds(0, 0, telegyouSize, telegyouSize);
                        DynamicDrawableSpan[] old = sp.getSpans(spanStart, i + 1, DynamicDrawableSpan.class);
                        for (int j = 0; j < old.length; j++) {
                            sp.removeSpan(old[j]);
                        }
                        sp.setSpan(new org.telegram.messenger.TelegyouBadgeSpan(d), spanStart, i + 1,
                                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        continue;
                    }
                }
                for (Map.Entry<String, String> e : icons.entrySet()) {"""
if s.count(loop_old) != 1:
    raise SystemExit("BadgeManager applyImages loop anchor not found uniquely")
s = s.replace(loop_old, loop_new, 1)

open(p, "w", encoding="ascii").write(to_ascii(s))
print("server-selected profile badges enabled; refresh protection active")
PY
