#!/bin/bash
# Telegyou 4.0.0: M3 Expressive mod home screen and navigation.
set -e

HTML="TMessagesProj/src/main/assets/telegyou/index.html"
JAVA="TMessagesProj/src/main/java/org/telegram/ui/TelegyouWebFragment.java"

python3 - "$HTML" "$JAVA" <<'PY'
import pathlib
import re
import sys

html_path, java_path = map(pathlib.Path, sys.argv[1:])
if not html_path.is_file():
    raise SystemExit("Telegyou home redesign: generated WebView page is missing")
html = html_path.read_text(encoding="utf-8")

css = r"""
  /* Telegyou home refresh — M3 Expressive */
  :root {
    --dock-surface: #4A4458;
    --dock-ink: #E8DEF8;
    --m3-spring: cubic-bezier(0.22, 1.25, 0.32, 1);
  }
  body.light-mode {
    --dock-surface: #E8DEF8;
    --dock-ink: #211B2B;
  }
  body.m3e-mode {
    --dock-surface: color-mix(in srgb, var(--accent) 18%, var(--card));
    --dock-ink: var(--text);
  }
  .scroll-area { padding: 18px 18px 112px; }
  .home-kicker {
    color: var(--text-muted);
    font-size: 11px;
    font-weight: 800;
    letter-spacing: .16em;
    margin: 0 0 5px;
  }
  .home-heading {
    margin: 0;
    font-size: 25px;
    line-height: 1.1;
    letter-spacing: -.045em;
    font-weight: 850;
  }
  .home-brand {
    position: relative;
    overflow: hidden;
    display: flex;
    align-items: center;
    gap: 16px;
    padding: 22px;
    margin-bottom: 14px;
    border-radius: 30px;
    background:
      radial-gradient(circle at 100% 0%, rgba(var(--accent-rgb),.28), transparent 48%),
      linear-gradient(145deg, color-mix(in srgb, var(--accent) 18%, var(--card)), var(--card));
    border: 1px solid var(--card-border);
  }
  body.m3e-mode .home-brand { border: 0; }
  .app-mark {
    width: 76px;
    height: 76px;
    flex: 0 0 76px;
    display: grid;
    place-items: center;
    border-radius: 25px;
    color: #24143D;
    background: var(--accent);
    box-shadow: 0 10px 28px rgba(var(--accent-rgb),.28);
  }
  .app-mark svg { width: 48px; height: 48px; }
  .brand-copy { min-width: 0; }
  .brand-name {
    margin: 0 0 5px;
    font-size: 25px;
    font-weight: 900;
    letter-spacing: -.055em;
  }
  .brand-caption {
    color: var(--text-muted);
    font-size: 12px;
    line-height: 1.35;
  }
  .brand-chip {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    margin-top: 10px;
    padding: 5px 10px;
    border-radius: 999px;
    background: rgba(var(--accent-rgb),.15);
    color: var(--text);
    font-size: 10px;
    font-weight: 800;
    letter-spacing: .08em;
  }
  .brand-chip:before {
    content: "";
    width: 6px; height: 6px; border-radius: 50%;
    background: var(--accent);
    box-shadow: 0 0 0 3px rgba(var(--accent-rgb),.13);
  }
  .version-panel {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
    padding: 14px 16px;
    margin-bottom: 20px;
    border-radius: 20px;
    background: var(--card);
    border: 1px solid var(--card-border);
  }
  .version-label { color: var(--text-muted); font-size: 11px; margin-bottom: 3px; }
  .version-value { font-size: 14px; font-weight: 800; }
  .version-build {
    flex: 0 0 auto;
    border-radius: 999px;
    padding: 7px 10px;
    background: rgba(var(--accent-rgb),.14);
    font-size: 10px;
    font-weight: 800;
    color: var(--text);
  }
  .home-section-title {
    margin: 20px 4px 10px;
    color: var(--text-muted);
    font-size: 11px;
    font-weight: 850;
    letter-spacing: .12em;
    text-transform: uppercase;
  }
  .home-grid {
    display: grid;
    grid-template-columns: repeat(2,minmax(0,1fr));
    gap: 10px;
    margin-bottom: 10px;
  }
  .home-tile {
    min-height: 116px;
    padding: 15px;
    display: flex;
    flex-direction: column;
    justify-content: space-between;
    border-radius: 23px;
    background: var(--card);
    border: 1px solid var(--card-border);
    cursor: pointer;
    transition: transform .22s var(--m3-spring), background .2s ease;
  }
  .home-tile:active { transform: scale(.97); }
  .home-tile-icon {
    width: 38px; height: 38px;
    display: grid; place-items: center;
    border-radius: 14px;
    background: rgba(var(--accent-rgb),.15);
    color: var(--accent);
  }
  .home-tile-icon svg { width: 21px; height: 21px; }
  .home-tile-title { font-size: 15px; font-weight: 800; margin-bottom: 3px; }
  .home-tile-sub { font-size: 11px; line-height: 1.35; color: var(--text-muted); }
  .home-wide {
    display: flex;
    align-items: center;
    gap: 13px;
    padding: 15px 16px;
    margin-bottom: 10px;
    border-radius: 22px;
    background: var(--card);
    border: 1px solid var(--card-border);
    cursor: pointer;
  }
  .home-wide .home-tile-icon { flex: 0 0 40px; }
  .home-wide-copy { flex: 1; min-width: 0; }
  .home-chevron { color: var(--text-muted); font-size: 22px; }
  .home-update {
    width: 100%;
    min-height: 54px;
    margin: 2px 0 4px;
    border: 0;
    border-radius: 20px;
    background: var(--accent);
    color: #24143D;
    font-size: 14px;
    font-weight: 850;
    box-shadow: 0 8px 22px rgba(var(--accent-rgb),.2);
  }
  .home-update svg { vertical-align: middle; margin-right: 8px; }
  .home-community {
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 15px;
    border-radius: 22px;
    background: var(--card);
    border: 1px solid var(--card-border);
    margin-bottom: 10px;
  }
  .community-mark {
    flex: 0 0 42px; width: 42px; height: 42px;
    display: grid; place-items: center;
    border-radius: 15px;
    color: #24143D;
    background: var(--accent);
    font-size: 20px; font-weight: 900;
  }
  .community-copy { min-width: 0; flex: 1; }
  .community-title { font-size: 14px; font-weight: 800; margin-bottom: 3px; }
  .community-sub { color: var(--text-muted); font-size: 11px; }
  .community-actions { display: flex; gap: 7px; }
  .community-actions .go-btn { padding: 9px 11px; font-size: 11px; }
  @media (max-width: 350px) {
    .home-brand { padding: 17px; gap: 12px; }
    .app-mark { width: 64px; height: 64px; flex-basis: 64px; border-radius: 21px; }
    .brand-name { font-size: 22px; }
  }
"""

if "Telegyou home refresh — M3 Expressive" not in html:
    html = html.replace("</style>", css + "\n</style>", 1)

home = r"""
  if (state.tab === 0) {
    const modVersion = '4.0.0';
    const appVersion = esc(state.appVersion || '—');
    screen.innerHTML = `
      <div class="top-row">
        <div>
          <div class="home-kicker">TELEGYOU • MOD CENTER</div>
          <h1 class="home-heading">${T('Настройки мода')}</h1>
        </div>
        <button class="bell-btn" onclick="openNotifications()" aria-label="Уведомления">
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9"/><path d="M13.73 21a2 2 0 0 1-3.46 0"/></svg>
          ${state.notifs.length ? '<span class="bell-dot"></span>' : ''}
        </button>
      </div>

      <section class="home-brand">
        <div class="app-mark" aria-label="Telegyou app icon">
          <svg viewBox="0 0 48 48" fill="none">
            <path d="M41 8L7 21.8l13.2 4.1L24.5 40 41 8Z" fill="currentColor" fill-opacity=".16" stroke="currentColor" stroke-width="2.8" stroke-linejoin="round"/>
            <path d="M41 8L20.2 25.9" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"/>
            <path d="M7 21.8L41 8" stroke="currentColor" stroke-width="1.3" stroke-linecap="round" opacity=".45"/>
          </svg>
        </div>
        <div class="brand-copy">
          <div class="brand-name">Telegyou</div>
          <div class="brand-caption">${T('Твой Telegram. Твои правила.')}</div>
          <div class="brand-chip">MATERIAL 3 EXPRESSIVE</div>
        </div>
      </section>

      <div class="version-panel">
        <div>
          <div class="version-label">${T('Версия мода')}</div>
          <div class="version-value">${modVersion}</div>
        </div>
        <div class="version-build">ANDROID ${appVersion}</div>
      </div>

      <button class="home-update" onclick="nativeOpen('channel')">
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.3"><path d="M21 12a9 9 0 1 1-2.64-6.36"/><polyline points="21 3 21 9 15 9"/></svg>
        ${T('Новости и обновления')}
      </button>

      <div class="home-section-title">${T('Быстрый доступ')}</div>
      <div class="home-grid">
        <div class="home-tile" onclick="switchTab(1)">
          <div class="home-tile-icon"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M4 7h16M7 7V4h10v3M6 7l1 13h10l1-13"/><path d="M10 11v5M14 11v5"/></svg></div>
          <div><div class="home-tile-title">${T('Удалённые')}</div><div class="home-tile-sub">${T('Сохранённые сообщения')}</div></div>
        </div>
        <div class="home-tile" onclick="switchTab(2)">
          <div class="home-tile-icon"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="9"/><path d="M12 3v18M3 12h18"/></svg></div>
          <div><div class="home-tile-title">${T('Внешний вид')}</div><div class="home-tile-sub">${T('Цвета и оформление')}</div></div>
        </div>
      </div>

      <div class="home-wide" onclick="switchTab(3)">
        <div class="home-tile-icon"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="3" y="4" width="18" height="4" rx="1"/><path d="M5 8v11a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V8M12 12v5"/></svg></div>
        <div class="home-wide-copy"><div class="home-tile-title">${T('Архив')}</div><div class="home-tile-sub">${T('История удалённых и изменённых сообщений')}</div></div>
        <div class="home-chevron">›</div>
      </div>

      <div class="home-wide" onclick="nativeOpen('more')">
        <div class="home-tile-icon"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.7 1.7 0 0 0 .34 1.88l.06.06-1.7 2.94-.08-.02a1.7 1.7 0 0 0-1.78.54l-.05.07h-3.4l-.05-.07a1.7 1.7 0 0 0-1.78-.54l-.08.02-1.7-2.94.06-.06A1.7 1.7 0 0 0 9.6 15l-.08-.04v-3.4l.08-.04a1.7 1.7 0 0 0-.34-1.88L9.2 9.58l1.7-2.94.08.02a1.7 1.7 0 0 0 1.78-.54l.05-.07h3.4l.05.07a1.7 1.7 0 0 0 1.78.54l.08-.02 1.7 2.94-.06.06A1.7 1.7 0 0 0 19.4 11.5l.08.04v3.4z"/></svg></div>
        <div class="home-wide-copy"><div class="home-tile-title">${T('Все настройки')}</div><div class="home-tile-sub">${T('Дополнительные функции и инструменты')}</div></div>
        <div class="home-chevron">›</div>
      </div>

      <div class="home-section-title">${T('Сообщество')}</div>
      <div class="home-community">
        <div class="community-mark">T</div>
        <div class="community-copy"><div class="community-title">${T('Канал и чат Telegyou')}</div><div class="community-sub">t.me/telegyoumod</div></div>
        <div class="community-actions">
          <a class="go-btn" href="#" onclick="nativeOpen('channel');return false;">${T('Канал')}</a>
          <a class="go-btn" href="#" onclick="nativeOpen('chat');return false;">${T('Чат')}</a>
        </div>
      </div>

      <div class="card switch-row" onclick="toggleSeconds()">
        <div>
          <div class="tile-title" style="font-size:15px;">${T('Секунды везде')}</div>
          <p class="subtext">${T('Показывать секунды во времени сообщений')}</p>
        </div>
        <div class="switch ${state.show_seconds ? 'on' : ''}"></div>
      </div>
      <div style="text-align:center;padding:8px 0 2px;color:var(--text-muted);font-size:10px;letter-spacing:.04em;">TELEGYOU • MOD ${modVersion}</div>
    `;
  } else if (state.tab === 1) {"""

pattern = re.compile(r"  if \(state\.tab === 0\) \{.*?\n  \} else if \(state\.tab === 1\) \{", re.S)
html, n = pattern.subn(home, html, count=1)
if n != 1:
    raise SystemExit(f"Telegyou home redesign: expected one home render block, found {n}")

# Keep native version metadata in sync with the installed package, never a hard-coded beta string.
sync_marker = "    state.archiveItems = s.archive;"
if sync_marker in html and "state.appVersion = s.app_version" not in html:
    html = html.replace(sync_marker, sync_marker + "\n    state.appVersion = s.app_version || '';\n    state.appVersionCode = s.app_version_code || '';")

html_path.write_text(html, encoding="utf-8")

if java_path.is_file():
    java = java_path.read_text(encoding="utf-8")
    marker = "                JSONObject o = new JSONObject();"
    addition = """                JSONObject o = new JSONObject();
                try {
                    android.content.pm.PackageInfo packageInfo = getParentActivity().getPackageManager()
                            .getPackageInfo(getParentActivity().getPackageName(), 0);
                    o.put("app_version", packageInfo.versionName == null ? "" : packageInfo.versionName);
                    o.put("app_version_code", packageInfo.versionCode);
                } catch (Throwable ignored) {
                    o.put("app_version", "");
                    o.put("app_version_code", "");
                }"""
    if "app_version_code" not in java:
        if marker not in java:
            raise SystemExit("Telegyou home redesign: native version bridge marker not found")
        java = java.replace(marker, addition, 1)
        java_path.write_text(java, encoding="utf-8")
else:
    raise SystemExit("Telegyou home redesign: generated native WebView bridge is missing")

print("Telegyou home redesign: M3 Expressive home and live app version installed")
PY
