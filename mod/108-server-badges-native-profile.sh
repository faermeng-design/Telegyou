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
    if "window.updateServerStatus && window.updateServerStatus(" not in s:
        raise SystemExit("existing server stats bridge callback missing")
    p.write_text(s, encoding="utf-8")

# Put the live user count in the open area of the existing home hero card.
home = Path("TMessagesProj/src/main/assets/telegyou/index.html")
if home.exists():
    h = home.read_text(encoding="utf-8")
    if "telegyou:server-count-card" not in h:
        count_css = """
  /* telegyou:server-count-card */
  .server-count-pill {
    grid-column: 1 / -1;
    grid-row: 4;
    min-width: 0;
    margin-top: 12px;
    padding: 9px 12px;
    display: flex;
    flex-direction: row;
    align-items: center;
    justify-content: center;
    gap: 10px;
    border-radius: 20px;
    background: rgba(var(--accent-rgb), .16);
    border: 1px solid rgba(var(--accent-rgb), .28);
    color: var(--text);
    text-align: center;
  }
  #screen .hero-card .m3-shortcut { grid-row: 5; margin-top: 10px; }
  @media (min-width: 420px) {
    #screen .card.hero-card { grid-template-columns: auto minmax(0, 1fr) minmax(104px, 29%); }
    #screen .hero-card .hero-title { font-size: 19px; overflow-wrap: anywhere; }
    #screen .hero-card .server-count-pill {
      grid-column: 3;
      grid-row: 1 / 4;
      flex-direction: column;
      gap: 4px;
      margin-top: 0;
      padding: 9px 6px;
    }
    #screen .hero-card .m3-shortcut { grid-row: 4; margin-top: 16px; }
  }
  .server-count-caption {
    overflow-wrap: anywhere;
    min-width: 0;
    font-size: 12px;
    line-height: 1.2;
    font-weight: 600;
    color: var(--text-muted);
  }
  .server-count-value {
    overflow-wrap: anywhere;
    max-width: 100%;
    font-size: 21px;
    line-height: 1;
    font-weight: 800;
    letter-spacing: .01em;
  }
  .server-count-pill.is-disconnected {
    opacity: .78;
  }
"""
        style_anchor = """  body.light-mode .hero-card {
    background: #FFFFFF;
  }"""
        if h.count(style_anchor) != 1: raise SystemExit("home hero card style-end anchor missing")
        h = h.replace(style_anchor, style_anchor + count_css, 1)
        m_ver = re.search(r'([ \t]*<div class="version-trigger" onclick="handleVersionTap\(\)">[^\n]*</div>)', h)
        if not m_ver: raise SystemExit("home hero card markup anchor missing")
        markup_anchor = m_ver.group(1)
        markup = markup_anchor + """
        <div class="server-count-pill${window.telegyouStats && window.telegyouStats.connected ? '' : ' is-disconnected'}" id="serverCountCard" role="status" aria-live="polite">
          <span class="server-count-caption">${window.telegyouStats ? window.telegyouStats.caption : 'Подключено пользователей'}</span>
          <strong class="server-count-value" id="serverCountValue">${window.telegyouStats ? window.telegyouStats.label : '—'}</strong>
        </div>"""
        h = h.replace(markup_anchor, markup, 1)
        js_anchor = """syncFromNative();
setupDockDrag();"""
        js_new = """window.updateServerStatus = function(connected, count, state) { // telegyou:server-count-card
  var label = Number.isSafeInteger(count) && count >= 0 ? count.toLocaleString('ru-RU') : '—';
  var caption = state === 2 ? 'Связь не подтверждена' : state === 1 ? 'Пользователей по последним данным' : 'Подключено пользователей';
  window.telegyouStats = {connected: !!connected, label: label, caption: caption};
  var card = document.getElementById('serverCountCard');
  var value = document.getElementById('serverCountValue');
  if (!card || !value) return;
  card.querySelector('.server-count-caption').textContent = caption;
  value.textContent = label;
  card.classList.toggle('is-disconnected', !connected);
};
syncFromNative();
setupDockDrag();"""
        if h.count(js_anchor) != 1: raise SystemExit("home server count callback anchor missing")
        h = h.replace(js_anchor, js_new, 1)
        home.write_text(h, encoding="utf-8")

# Add the M3 Expressive lavender header to the real native Telegram profile.
p = base / "ui/ProfileActivity.java"
if p.exists():
    s = p.read_text(encoding="utf-8")
    old = """                if (userId != 0) { // telegyou:banner
                    org.telegram.messenger.TelegyouBannerNet.draw"""
    new = """                if (userId != 0) { // telegyou:banner
                    if (!isBot && org.telegram.messenger.TelegyouExpressive.design()) { // telegyou:m3-profile-header
                        // Keep Telegram's contrast decisions and draw custom banners above the tint.
                        int tint = TelegyouPalette.tonal();
                        if (profileTintColor != tint) {
                            profileTintColor = tint;
                            profileTint.setOrientation(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM);
                            profileTint.setColors(new int[]{tint, TelegyouPalette.surface()});
                            float r = dp(28);
                            profileTint.setCornerRadii(new float[]{0,0,0,0,r,r,r,r});
                        }
                        profileTint.setAlpha(peerColor != null ? 48 : 144);
                        profileTint.setBounds(0, 0, getMeasuredWidth(), y1);
                        profileTint.draw(canvas);
                    }
                    org.telegram.messenger.TelegyouBannerNet.draw"""
    if "telegyou:m3-profile-header" not in s:
        if s.count(old) != 1: raise SystemExit("profile header M3 anchor missing")
        s = s.replace(old, new, 1)
        p.write_text(s, encoding="utf-8")

# GitHub badges.json is no longer an assignment or fallback source. Keep only the
# negative-ID cache needed by server-assigned channels; all person badges come from profile_badge.
p = base / "messenger/BadgeManager.java"
s = p.read_text(encoding="utf-8")
pattern = re.compile(r"(?ms)^    private static synchronized void ensureLoaded\(\) \{.*?^    \}")
s, n = pattern.subn("    private static synchronized void ensureLoaded() {\n        cacheLoaded = true;\n    }", s, count=1)
if n != 1: raise SystemExit("badge loader method not found")

force_pattern = re.compile(r"(?ms)^    public static void forceRefresh\(\) \{.*?^    \}")
force_body = '''    public static void forceRefresh() {
        serverProfileBadgeTimes.clear();
        serverProfileBadgeRequests.clear();
        publicEntityBadgeTimes.clear();
        publicEntityBadgeRequests.clear();
        notifyBadgesChanged();
    }'''
s, n = force_pattern.subn(force_body, s, count=1)
if n != 1: raise SystemExit("forceRefresh method not found")

pattern = re.compile(r"(?ms)^    public static String badgeOf\(long userId\) \{.*?^    \}")
body = '''    public static String badgeOf(long userId) {
        if (userId < 0) {
            synchronized (chatBadges) { return chatBadges.get(-userId); }
        }
        if (userId > 0) {
            String badge = serverProfileBadges.get(userId);
            if (badge == null) {
                decorateProfile(userId, "");
                badge = serverProfileBadges.get(userId);
            }
            return badge;
        }
        return null;
    }'''
s, n = pattern.subn(body, s, count=1)
if n != 1: raise SystemExit("legacy badge lookup method not found")

dec_pattern = re.compile(r"(?ms)^    public static String decorate\(long userId, String name\) \{.*?^    \}")
dec_body = '''    public static String decorate(long userId, String name) {
        if (name == null || userId == 0 || isAlreadyDecorated(name)) {
            return name;
        }
        if (userId > 0) {
            return decorateProfile(userId, name);
        }
        try {
            String badge = badgeOf(userId);
            if (badge == null) return name;
            String icon = icons.get(badge);
            if (icon == null || icon.isEmpty()) return name;
            boolean hasImage = (images.containsKey(badge) || svgImages.containsKey(badge)) && bitmapOf(badge) != null;
            return name + formatBadgeSuffix(badge, icon, hasImage);
        } catch (Throwable t) {
            return name;
        }
    }'''
s, n = dec_pattern.subn(dec_body, s, count=1)
if n != 1: raise SystemExit("decorate method not found")

old = "if (badge == null) badge = botUsers.get(username);"
if old in s:
    s = s.replace(old, "if (badge == null && user.bot) return title;\n            if (badge == null) return decorateProfile(user.id, title);", 1)
# Cache server-owned description for entity popup details.
if 'infos.put(name, badge.optString("description", ""));' not in s:
    s = s.replace('labels.put(name, badge.optString("display_name", name));',
                  'labels.put(name, badge.optString("display_name", name));\n                        infos.put(name, badge.optString("description", ""));', 1)
p.write_text(to_ascii(s), encoding="ascii")

# Route UserObject.getUserName through decorateUser so both user and bot badges resolve consistently everywhere.
p_user = base / "messenger/UserObject.java"
if p_user.exists():
    us = p_user.read_text(encoding="utf-8")
    us_new = re.sub(
        r"return BadgeManager\.decorate\((\w+) == null \? 0 : \1\.id, getUserNameOriginal\(\1\)\);",
        r"return BadgeManager.decorateUser(\1, getUserNameOriginal(\1));",
        us,
        count=1,
    )
    if us_new != us:
        p_user.write_text(us_new, encoding="utf-8")

# Render badge ImageSpans on Settings profile header and account switcher rows, and refresh on updateInterfaces.
p_set = base / "ui/SettingsActivity.java"
if p_set.exists():
    st = p_set.read_text(encoding="utf-8")
    st = st.replace(
        "        titleView.setText(UserObject.getUserName(user));",
        "        titleView.setText(org.telegram.messenger.Emoji.replaceEmoji(UserObject.getUserName(user), titleView.getPaint().getFontMetricsInt(), false));",
    )
    st = st.replace(
        "            textView.setText(UserObject.getUserName(user));",
        "            textView.setText(org.telegram.messenger.Emoji.replaceEmoji(UserObject.getUserName(user), textView.getPaint().getFontMetricsInt(), false));",
    )
    st = st.replace(
        "        } else if (id == NotificationCenter.updateInterfaces) {\n            setInfo();",
        "        } else if (id == NotificationCenter.updateInterfaces) {\n            setInfo();\n            if (listView != null && listView.adapter != null) {\n                listView.adapter.update(true);\n            }",
    )
    p_set.write_text(st, encoding="utf-8")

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
    old = to_ascii('content.addView(button(getParentActivity(), "Перенести иконки бейджей в Supabase", () -> {')
    new = to_ascii('content.addView(button(getParentActivity(), "Проверить каталог иконок Supabase", () -> {')
    if old in s: s = s.replace(old, new, 1)
    old_result = to_ascii('"В Supabase скопировано изображений: " + result.optInt("uploaded", 0)')
    new_result = to_ascii('"Каталог иконок Supabase проверен."')
    s = s.replace(old_result, new_result, 1)
    user_anchor = to_ascii('            card.addView(button(getParentActivity(), "Выдать бейдж", () -> chooseBadge(id, title)), lp(8));')
    user_button = to_ascii('            card.addView(button(getParentActivity(), "Забрать бейдж", () -> chooseRevokeBadge(id, title, telegram)), lp(8));')
    user_new = user_anchor + "\n" + user_button
    if "chooseRevokeBadge(id, title, telegram)" not in s:
        if s.count(user_anchor) != 1: raise SystemExit("owner user revoke button anchor missing")
        s = s.replace(user_anchor, user_new, 1)
    entity_anchor = to_ascii('''        content.addView(button(getParentActivity(), "Выдать бейдж боту или каналу", () -> {
            entityUsername = entityInput.getText().toString().trim();
            chooseEntityBadge(entityUsername);
        }), lp(6));
''')
    entity_button = to_ascii('''        content.addView(button(getParentActivity(), "Снять бейдж у бота или канала", () ->
                removeEntityBadge(entityInput.getText().toString().trim())), lp(6));
''')
    if to_ascii("Снять бейдж у бота или канала") not in s:
        if s.count(entity_anchor) != 1: raise SystemExit("owner entity revoke button anchor missing")
        s = s.replace(entity_anchor, entity_anchor + entity_button, 1)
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
                                    if (telegramId > 0) org.telegram.messenger.BadgeManager.refreshServerProfileBadge(telegramId);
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
                        org.telegram.messenger.BadgeManager.refreshEntityBadge(username);
                        status.setText("Бейдж снят у @" + username + ".");
                        reload();
                    });
        } catch (Throwable error) { status.setText("Не удалось подготовить снятие бейджа."); }
    }

'''
        if s.count(marker) != 1: raise SystemExit("owner revoke method insertion anchor missing")
        s = s.replace(marker, to_ascii(revoke_method) + marker, 1)
    p.write_text(s, encoding="utf-8")

# Use native Telegyou profile and quest/inventory fragments. The HTML is a visual reference;
# the existing Telegram bottom navigation is left exactly as it is.
PY
