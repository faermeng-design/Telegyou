#!/bin/bash
set -e
python3 - <<'PY'
from pathlib import Path

manager = Path("TMessagesProj/src/main/java/org/telegram/messenger/BadgeManager.java")
s = manager.read_text(encoding="utf-8")
if "public static String entityBadge(" not in s:
    fields = """
    private static final java.util.concurrent.ConcurrentHashMap<String, String> publicEntityBadges = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.ConcurrentHashMap<String, Long> publicEntityBadgeTimes = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Set<String> publicEntityBadgeRequests = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<String, Boolean>());
"""
    if "publicEntityBadges =" not in s:
        pos = s.rstrip().rfind("}")
        s = s[:pos] + fields + s[pos:]
    methods = """
    public static String entityBadge(String username) {
        if (username == null) return null;
        String key = username.replaceFirst("^@+", "").toLowerCase(java.util.Locale.ROOT);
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

    public static void refreshEntityBadge(String username) {
        if (username == null) return;
        String key = username.replaceFirst("^@+", "").toLowerCase(java.util.Locale.ROOT);
        publicEntityBadges.remove(key);
        publicEntityBadgeTimes.remove(key);
        publicEntityBadgeRequests.remove(key);
        org.telegram.messenger.NotificationCenter.getGlobalInstance().postNotificationName(
                org.telegram.messenger.NotificationCenter.updateInterfaces,
                org.telegram.messenger.MessagesController.UPDATE_MASK_NAME);
    }
"""
    pos = s.rstrip().rfind("}")
    s = s[:pos] + methods + s[pos:]
    manager.write_text(s, encoding="utf-8")

# The generic username decorator must use the equipped Supabase badge for people.
s = manager.read_text(encoding="utf-8")
old_fallback = "if (badge == null) return decorate(user.id, title);"
new_fallback = "if (badge == null) return user.bot ? decorate(user.id, title) : decorateProfile(user.id, title);"
if old_fallback in s:
    s = s.replace(old_fallback, new_fallback, 1)
manager.write_text(s, encoding="utf-8")

# Keep every badge artwork inside the same fixed square viewport in inventory.
inventory = Path("TMessagesProj/src/main/java/org/telegram/ui/TelegyouInventoryFragment.java")
if inventory.exists():
    ui = inventory.read_text(encoding="utf-8")
    old_icon = "iconHolder.addView(icon, new FrameLayout.LayoutParams(-1, -1));"
    new_icon = "iconHolder.addView(icon, new FrameLayout.LayoutParams(AndroidUtilities.dp(42), AndroidUtilities.dp(42), Gravity.CENTER));"
    if old_icon in ui:
        ui = ui.replace(old_icon, new_icon, 1)
        inventory.write_text(ui, encoding="utf-8")

settings = Path("TMessagesProj/src/main/java/org/telegram/ui/TelegyouSettingsFragment.java")
if settings.exists():
    s = settings.read_text(encoding="utf-8")
    block = """    @Override
    public void onResume() {
        super.onResume();
        if (fragmentView != null) rebuild();
    }

"""
    while s.count(block) > 1:
        i = s.rfind(block)
        s = s[:i] + s[i + len(block):]
    settings.write_text(s, encoding="utf-8")
    if "Переход к квестам и инвентарю" not in s:
        anchor = "        if (ownerAdmin) {"
        tiles = """        // Переход к квестам и инвентарю
        View questsTile = tile(c, TelegyouUi.STAR, "Задания", "Квесты и награды", new TelegyouUi.OnClick() {
            @Override public void run() { presentFragment(new TelegyouQuestsFragment()); }
        });
        View inventoryTile = tile(c, TelegyouUi.DASH, "Инвентарь", "Бейджи и награды", new TelegyouUi.OnClick() {
            @Override public void run() { presentFragment(new TelegyouInventoryFragment()); }
        });
        list.addView(row2(c, questsTile, inventoryTile));

"""
        if s.count(anchor) != 1:
            raise SystemExit("M3 navigation tile anchor not found uniquely")
        s = s.replace(anchor, tiles + anchor, 1)
        settings.write_text(s, encoding="utf-8")
PY
