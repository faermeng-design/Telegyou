#!/bin/bash
set -e
python3 - <<'PY'
from pathlib import Path
import re
import sys
sys.path.insert(0, "mod")
from _ascii import to_ascii

base = Path("TMessagesProj/src/main/java/org/telegram")

# Return to the existing WebView settings page and add only the live user count there.
p = base / "ui/SettingsActivity.java"
if p.exists():
    s = p.read_text(encoding="utf-8")
    old = "presentSettingFragment(new TelegyouSettingsFragment());"
    new = "presentSettingFragment(new TelegyouWebFragment());"
    if old in s:
        if s.count(old) != 1: raise SystemExit("settings route anchor ambiguous")
        p.write_text(s.replace(old, new, 1), encoding="utf-8")

p = base / "ui/TelegyouWebFragment.java"
if p.exists():
    s = p.read_text(encoding="utf-8")
    s = s.replace("presentFragment(new TelegyouBadgeAdmin());", "presentFragment(new TelegyouOwnerFragment());")
    old = '''                if (web != null) web.evaluateJavascript(
                            "window.updateServerStatus && window.updateServerStatus(" + connected + "," + count + ");", null);'''
    new = '''                if (web != null) {
                        String js = "(function(c,n){var e=[].slice.call(document.querySelectorAll('*')).filter(function(x){return x.children.length===0&&x.textContent.trim()==='Твой Telegyou';})[0];if(!e)return;var w=window.innerWidth||document.documentElement.clientWidth,h=e,p=null;while(h&&h!==document.body){var r=h.getBoundingClientRect();if(r.width>w*.65&&r.height>=55&&r.height<=190){p=h;break;}h=h.parentElement;}if(!p)p=e.parentElement;if(!p)return;p.style.position='relative';var b=document.getElementById('telegyouConnectedUsers');if(!b){b=document.createElement('div');b.id='telegyouConnectedUsers';b.style.cssText='position:absolute;right:12px;top:50%;transform:translateY(-50%);z-index:2;padding:8px 11px;border-radius:18px;background:rgba(255,255,255,.16);color:white;font:600 12px sans-serif;max-width:40%;text-align:center;box-sizing:border-box';p.appendChild(b);}b.textContent=c?'Количество подключенных пользователей: '+n:'Вы не подключены к серверу Telegyou';})(" + connected + "," + count + ");";
                        web.evaluateJavascript(js, null);
                    }'''
    if "window.updateServerStatus && window.updateServerStatus(" in s:
        s = s.replace(old, new, 1)
    elif "telegyouConnectedUsers" not in s:
        raise SystemExit("server count bridge anchor missing")
    p.write_text(s, encoding="utf-8")

# GitHub badges.json is no longer an assignment or fallback source. Keep only the
# negative-ID cache needed by server-assigned channels; all person badges come from profile_badge.
p = base / "messenger/BadgeManager.java"
s = p.read_text(encoding="utf-8")
pattern = re.compile(r"(?ms)^    private static synchronized void ensureLoaded\(\) \{.*?^    \}")
s, n = pattern.subn("    private static synchronized void ensureLoaded() {\n        cacheLoaded = true;\n    }", s, count=1)
if n != 1: raise SystemExit("badge loader method not found")
pattern = re.compile(r"(?ms)^    public static String badgeOf\(long userId\) \{.*?^    \}")
body = '''    public static String badgeOf(long userId) {
        if (userId < 0) {
            synchronized (chatBadges) { return chatBadges.get(-userId); }
        }
        return null;
    }'''
s, n = pattern.subn(body, s, count=1)
if n != 1: raise SystemExit("legacy badge lookup method not found")
old = "if (badge == null) badge = botUsers.get(username);"
if old in s:
    s = s.replace(old, "if (badge == null && user.bot) return title;\n            if (badge == null) return decorateProfile(user.id, title);", 1)
# Cache server-owned description for entity popup details.
s = s.replace('labels.put(name, badge.optString("display_name", name));',
              'labels.put(name, badge.optString("display_name", name));\n                        infos.put(name, badge.optString("description", ""));', 1)
p.write_text(s, encoding="utf-8")

# The profile's selected server badge is the sole badge appended to a person name.
# Keep the profile popup bound to the same server metadata and enlarge fixed artwork once.
s = p.read_text(encoding="utf-8")
# Preserve a single rendered badge: image-backed badges use MARK; emoji-only badges use icon.
s = s.replace("int telegyouSize = (int) (size * 1.2f);", "int telegyouSize = (int) (size * 1.65f);")
p.write_text(s, encoding="utf-8")

# Match icon dimensions in the native inventory screen.
p = base / "ui/TelegyouInventoryFragment.java"
if p.exists():
    s = p.read_text(encoding="utf-8")
    s = s.replace("icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);",
                  "icon.setScaleType(ImageView.ScaleType.CENTER_CROP);")
    s = s.replace("iconHolder.addView(icon, new FrameLayout.LayoutParams(-1, -1));",
                  "iconHolder.addView(icon, new FrameLayout.LayoutParams(AndroidUtilities.dp(42), AndroidUtilities.dp(42), Gravity.CENTER));")
    p.write_text(s, encoding="utf-8")

# Add revoke actions to the server-authorized owner panel (users, bots and channels).
p = base / "ui/TelegyouOwnerFragment.java"
if p.exists():
    s = p.read_text(encoding="utf-8")
    old = 'content.addView(button(getParentActivity(), "Перенести иконки бейджей в Supabase", () -> {'
    if old in s: s = s.replace(old, 'content.addView(button(getParentActivity(), "Проверить каталог иконок Supabase", () -> {', 1)
    s = s.replace('"В Supabase скопировано изображений: " + result.optInt("uploaded", 0)\n                            + ". Копии на GitHub оставлены."',
                  '"Каталог иконок Supabase проверен."')
    user_anchor = '            card.addView(button(getParentActivity(), "Выдать бейдж", () -> chooseBadge(id, title)), lp(8));'
    user_new = user_anchor + '''
            card.addView(button(getParentActivity(), "Забрать бейдж", () -> chooseRevokeBadge(id, title, telegram)), lp(8));'''
    if "chooseRevokeBadge(id, title, telegram)" not in s:
        if s.count(user_anchor) != 1: raise SystemExit("owner user revoke button anchor missing")
        s = s.replace(user_anchor, user_new, 1)
    entity_anchor = '''        content.addView(button(getParentActivity(), "Выдать бейдж боту или каналу", () -> {
            entityUsername = entityInput.getText().toString().trim();
            chooseEntityBadge(entityUsername);
        }), lp(6));
'''
    entity_new = entity_anchor + '''        content.addView(button(getParentActivity(), "Снять бейдж у бота или канала", () ->
                removeEntityBadge(entityInput.getText().toString().trim())), lp(6));
'''
    if "Снять бейдж у бота или канала" not in s:
        if s.count(entity_anchor) != 1: raise SystemExit("owner entity revoke button anchor missing")
        s = s.replace(entity_anchor, entity_new, 1)
    if "private void chooseRevokeBadge(" not in s:
        marker = "    private void loadIcon(String iconUrl, ImageView image) {"
        revoke_method = '''    private void chooseRevokeBadge(String userId, String userName, long telegramId) {
        if (badges.length() == 0) { status.setText("Каталог бейджей пуст."); return; }
        CharSequence[] labels = new CharSequence[badges.length()];
        for (int i = 0; i < badges.length(); i++) {
            JSONObject badge = badges.optJSONObject(i);
            labels[i] = badge == null ? "Бейдж" : badge.optString("display_name", badge.optString("name", "Бейдж"));
        }
        new AlertDialog.Builder(getParentActivity()).setTitle("Какой бейдж забрать у " + userName + "?")
                .setItems(labels, (dialog, which) -> {
                    JSONObject badge = badges.optJSONObject(which);
                    if (badge == null) return;
                    String badgeName = badge.optString("name", "");
                    try {
                        TelegyouTestQuest.call("admin_revoke",
                                new JSONObject().put("user_id", userId).put("badge_name", badgeName),
                                (result, error) -> {
                                    if (result == null || error != null || !result.optBoolean("removed", false)) {
                                        status.setText("Не удалось снять этот бейдж.");
                                        return;
                                    }
                                    if (telegramId > 0) BadgeManager.refreshServerProfileBadge(telegramId);
                                    status.setText("Бейдж «" + badge.optString("display_name", badgeName) + "» снят у " + userName + ".");
                                    reload();
                                });
                    } catch (Throwable error) { status.setText("Не удалось подготовить снятие бейджа."); }
                }).show();
    }

    private void removeEntityBadge(String rawUsername) {
        String username = rawUsername == null ? "" : rawUsername.trim().replaceFirst("^@+", "").toLowerCase(java.util.Locale.ROOT);
        if (!username.matches("[a-z0-9_]{5,32}")) {
            status.setText("Введите username Telegram‑канала или бота длиной от 5 символов.");
            return;
        }
        try {
            TelegyouTestQuest.call("admin_entity_grant",
                    new JSONObject().put("username", username).put("badge_name", ""),
                    (result, error) -> {
                        if (result == null || error != null || !result.has("granted") || result.optBoolean("granted", true)) {
                            status.setText("Не удалось снять бейдж у @" + username + ".");
                            return;
                        }
                        BadgeManager.refreshEntityBadge(username);
                        status.setText("Бейдж снят у @" + username + ".");
                        reload();
                    });
        } catch (Throwable error) { status.setText("Не удалось подготовить снятие бейджа."); }
    }

'''
        if s.count(marker) != 1: raise SystemExit("owner revoke method insertion anchor missing")
        s = s.replace(marker, revoke_method + marker, 1)
    p.write_text(s, encoding="utf-8")

# Use native Telegyou profile and quest/inventory fragments. The HTML is a visual reference;
# the existing Telegram bottom navigation is left exactly as it is.
PY
