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
                int count = error == null && result != null ? result.optInt("connected_users", 0) : -1;
                AndroidUtilities.runOnUIThread(() -> {
                    if (web != null) web.evaluateJavascript(
                            "window.updateServerStatus && window.updateServerStatus(" + connected + "," + count + ");", null);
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

# Make the HTML home screen match the real screenshot route: live connection count,
# pairing prompt, and direct entries to the M3 quest and inventory screens.
p = Path("TMessagesProj/src/main/assets/telegyou/index.html")
if p.exists():
    h = p.read_text(encoding="utf-8")
    if "telegyou:home-server-status" not in h:
        old_hero = """        <div class="version-trigger" onclick="handleVersionTap()">${T('Версия')} 1.0.0 beta • Telegyou Build</div>
      </div>

      <div class="grid-2">"""
        new_hero = """        <div class="version-trigger" onclick="handleVersionTap()">Telegyou · 3.9.4</div>
        <div class="server-status" id="telegyou-server-status" aria-live="polite">
          <span class="server-status-label">${T('Количество подключенных пользователей')}: <b id="telegyou-server-count">…</b></span>
          <span id="telegyou-server-note"></span>
          <button id="telegyou-connect" class="go-btn" style="display:none" onclick="nativeOpen('connect')">${T('Подключиться')}</button>
        </div>
      </div>

      <div class="grid-2 telegyou-reward-links">
        <div class="tile-card" onclick="nativeOpen('quests')">
          <div class="icon-badge"><span aria-hidden="true">🏆</span></div>
          <div><div class="tile-title">${T('Задания')}</div><p class="subtext">${T('Прогресс и награды')}</p></div>
        </div>
        <div class="tile-card" onclick="nativeOpen('inventory')">
          <div class="icon-badge"><span aria-hidden="true">🎒</span></div>
          <div><div class="tile-title">${T('Инвентарь')}</div><p class="subtext">${T('Бейджи и награды')}</p></div>
        </div>
      </div>

      <div class="grid-2">"""
        if h.count(old_hero) != 1:
            raise SystemExit("home hero anchor missing for server stats and rewards links")
        h = h.replace(old_hero, new_hero, 1)
        style_anchor = """  .grid-2 {"""
        css = """  /* telegyou:home-server-status */
  .server-status {
    margin: 12px 0 2px; padding: 12px 14px; border-radius: 20px;
    background: color-mix(in srgb, var(--accent) 13%, var(--card));
    display: flex; flex-wrap: wrap; align-items: center; gap: 8px 12px;
    text-align: left; font-size: 12px; color: var(--text);
  }
  .server-status-label { flex: 1 1 100%; color: var(--text-muted); }
  .server-status-label b { color: var(--text); font-size: 14px; }
  #telegyou-server-note { flex: 1 1 auto; color: var(--text-muted); }
  #telegyou-connect { display: inline-flex; border: 0; cursor: pointer; }
  .telegyou-reward-links { margin-top: 12px; }
  .telegyou-reward-links .tile-card { min-height: 112px; }
"""
        if h.count(style_anchor) != 1:
            raise SystemExit("home grid css anchor missing")
        h = h.replace(style_anchor, css + style_anchor, 1)
        render_anchor = """function render() {"""
        updater = """function updateServerStatus(connected, count) {
  const countNode = document.getElementById('telegyou-server-count');
  const note = document.getElementById('telegyou-server-note');
  const button = document.getElementById('telegyou-connect');
  if (!countNode || !note || !button) return;
  if (count < 0) {
    countNode.textContent = '—';
    note.textContent = T('Не удалось проверить подключение к серверу Telegyou');
    button.style.display = '';
    return;
  }
  countNode.textContent = String(count);
  note.textContent = connected ? T('Вы подключены к серверу Telegyou') : T('Вы не подключены к серверу Telegyou');
  button.style.display = connected ? 'none' : '';
}
"""
        if h.count(render_anchor) != 1:
            raise SystemExit("home render JS anchor missing")
        h = h.replace(render_anchor, updater + "\n" + render_anchor, 1)
        p.write_text(h, encoding="utf-8")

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
    # The ImageSpan needs its emoji immediately before the invisible marker.
    s = s.replace('return name + (hasImage ? String.valueOf(MARK) : " " + icon);', 'return name + " " + icon + (hasImage ? String.valueOf(MARK) : "");')
    # Enlarge inline badge artwork consistently wherever Telegram applies BadgeManager spans.
    s = s.replace("int telegyouSize = (int) (size * 1.2f);", "int telegyouSize = (int) (size * 1.65f);")
    if "telegyou:active-profile-name" not in s:
        anchor = "    public static String entityBadge("
        if anchor not in s:
            anchor = "    public static String decorateChat("
        method = """    public static String decorateUser(org.telegram.tgnet.TLRPC.User user, String title) { // telegyou:active-profile-name
        if (user == null || title == null) return title;
        if (user.bot) {
            String entity = user.username == null ? null : entityBadge(user.username);
            if (entity != null) {
                String icon = iconOf(entity);
                return title + " " + icon + String.valueOf(MARK);
            }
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
