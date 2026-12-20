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
  .scroll-area { padding: 16px 16px 112px; }
  .home-heading { margin: 0; font-size: 26px; font-weight: 650; letter-spacing: -.035em; }
  .home-header { display:flex; align-items:center; justify-content:space-between; gap:12px; margin-bottom:16px; }
  .home-hero { display:flex; align-items:center; gap:14px; padding:18px; border-radius:28px; margin-bottom:10px;
    background:var(--card); color:var(--text); }
  body.m3e-mode .home-hero { background:color-mix(in srgb,var(--accent) 20%,var(--card)); }
  .home-app-icon { flex:0 0 54px; height:54px; display:grid; place-items:center; border-radius:18px;
    background:var(--accent); color:var(--bg); font-size:29px; }
  .home-app-icon svg { width:30px; height:30px; }
  .home-version { font-size:13px; color:var(--text-muted); margin-top:4px; }
  .home-name { font-size:22px; font-weight:650; }
  .home-section-title { margin:22px 14px 8px; font-size:14px; color:var(--accent); font-weight:600; }
  .home-group { display:flex; flex-direction:column; gap:2px; border-radius:24px; overflow:hidden; }
  .home-row { display:flex; align-items:center; gap:14px; text-align:left; width:100%; min-height:68px;
    border:0; padding:12px 16px; color:var(--text); background:var(--card); border-radius:4px;
    font:inherit; cursor:pointer; -webkit-tap-highlight-color:transparent; transition:transform 180ms cubic-bezier(.2,0,0,1),background 150ms; }
  .home-row:first-child { border-top-left-radius:24px; border-top-right-radius:24px; }
  .home-row:last-child { border-bottom-left-radius:24px; border-bottom-right-radius:24px; }
  .home-row:active { transform:scale(.98); background:color-mix(in srgb,var(--accent) 12%,var(--card)); }
  .home-row:focus-visible { outline:2px solid var(--accent); outline-offset:-3px; }
  .home-icon { width:40px; height:40px; flex:0 0 40px; display:grid; place-items:center;
    border-radius:14px; color:var(--accent); background:rgba(var(--accent-rgb),.12); }
  .home-icon svg { width:22px; height:22px; }
  .home-copy { flex:1; min-width:0; }
  .home-title { font-size:16px; font-weight:550; line-height:1.3; }
  .home-sub { color:var(--text-muted); font-size:13px; line-height:1.35; margin-top:3px; overflow-wrap:anywhere; }
  .home-chevron { font-size:24px; color:var(--text-muted); }
  .home-primary { background:color-mix(in srgb,var(--accent) 19%,var(--card)); }
  .home-quick { display:flex; gap:8px; padding:8px 0; }
  .home-quick button { flex:1; border:0; padding:12px; border-radius:20px; color:var(--text); background:var(--card); font:inherit; }
  .home-quick button:active { transform:scale(.98); }
  @media(prefers-reduced-motion:reduce) { .home-row,.home-quick button { transition:none; transform:none; } }
"""

if "Telegyou home refresh — M3 Expressive" not in html:
    html = html.replace("</style>", css + "\n</style>", 1)

home = r"""
  if (state.tab === 0) {
    const icons = {
      plane:'<path d="M22 3L2 10l8 3 3 8 9-18ZM10 13l7-6"/>',
      sparkle:'<path d="M12 2l2.5 7.5L22 12l-7.5 2.5L12 22l-2.5-7.5L2 12l7.5-2.5L12 2z"/>',
      search:'<circle cx="10" cy="10" r="6"/><path d="m15 15 6 6"/>',
      palette:'<path d="M12 3a9 9 0 1 0 0 18h2a2 2 0 0 0 0-4h0a2 2 0 0 1 0-4h4a3 3 0 0 0 3-3c0-4-4-7-9-7z"/><path d="M7 9h.01M11 6h.01M16 7h.01"/>',
      shield:'<path d="M12 3l8 3v6c0 5-4 8-8 10-4-2-8-5-8-10V6z"/><path d="m8 12 3 3 5-6"/>',
      archive:'<rect x="3" y="4" width="18" height="4" rx="1"/><path d="M5 8v12h14V8M10 12h4"/>',
      image:'<rect x="3" y="3" width="18" height="18" rx="3"/><circle cx="8" cy="8" r="2"/><path d="m3 18 6-6 4 4 4-6 4 5"/>',
      globe:'<circle cx="12" cy="12" r="9"/><path d="M3 12h18M12 3c-5 5-5 13 0 18m0-18c5 5 5 13 0 18"/>',
      eye:'<path d="M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12z"/><circle cx="12" cy="12" r="3"/>',
      mic:'<rect x="9" y="2" width="6" height="12" rx="3"/><path d="M5 11a7 7 0 0 0 14 0m-7 7v4"/>',
      plugin:'<rect x="3" y="3" width="7" height="7" rx="1.5"/><rect x="14" y="3" width="7" height="7" rx="1.5"/><rect x="3" y="14" width="7" height="7" rx="1.5"/><rect x="14" y="14" width="7" height="7" rx="1.5"/>',
      pet:'<circle cx="6" cy="9" r="1.5"/><circle cx="10" cy="5" r="1.5"/><circle cx="15" cy="5" r="1.5"/><circle cx="19" cy="9" r="1.5"/><path d="M6 18c0-4 3-6 6-6s6 2 6 6c0 3-4 2-6 1-2 1-6 2-6-1z"/>',
      stats:'<path d="M4 20V10h4v10m3 0V4h4v16m3 0v-7h3v7"/>',
      clock:'<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
      chat:'<path d="M21 11a9 9 0 0 1-9 9H4l2-5a9 9 0 1 1 15-4z"/>'
    };
    const icon = k => '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">'+icons[k]+'</svg>';
    const row = (key,title,sub,action,extra='') => `<button type="button" class="home-row ${extra}" onclick="${action}"><span class="home-icon">${icon(key)}</span><span class="home-copy"><span class="home-title">${esc(T(title))}</span><span class="home-sub" style="display:block">${esc(T(sub))}</span></span><span class="home-chevron">›</span></button>`;
    screen.innerHTML = `
      <div class="home-header"><h1 class="home-heading">${T('Настройки мода')}</h1>
        <button class="bell-btn" onclick="openNotifications()" aria-label="${esc(T('Уведомления'))}"><svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9"/><path d="M13.73 21a2 2 0 0 1-3.46 0"/></svg>${state.notifs.length ? '<span class="bell-dot"></span>' : ''}</button></div>
      <section class="home-hero" onclick="handleVersionTap()"><div class="home-app-icon">${icon('plane')}</div><div><div class="home-name">Telegyou 4.0.0</div><div class="home-version">${esc(state.designStatus || '')}</div></div></section>
      <div class="home-group">
        ${row('sparkle','Что нового','Обновления Telegyou',"nativeOpen('whatsnew')",'home-primary')}
        ${row('search','Все настройки','Поиск настроек',"nativeOpen('more')")}
      </div>
      <div class="home-section-title">${T('Интерфейс')}</div>
      <div class="home-group">
        ${row('palette','Внешний вид','Цвета, иконки, тема, снег и эффекты',"nativeOpen('appearance')")}
        ${row('sparkle','Дизайн',state.designStatus || 'Material 3 Expressive',"nativeOpen('design')")}
        ${row('image','Баннер','Картинка в твоём профиле',"nativeOpen('banner')")}
        ${row('globe','Языки','Язык интерфейса',"nativeOpen('language')")}
      </div>
      <div class="home-section-title">${T('Чаты и приватность')}</div>
      <div class="home-group">
        ${row('shield','Защита','Призрак, удалённые, изменённые',"nativeOpen('security')")}
        ${row('archive','Архив','История удалённых и изменённых сообщений',"nativeOpen('archive')")}
        ${row('eye','Кто печатает','Подсказка, когда тебе пишут',"nativeOpen('typing')")}
        ${row('mic','Расшифровка','Голос в текст: Telegyou',"nativeOpen('voice')")}
        ${row('stats','Статистика','Статистика общения',"nativeOpen('stats')")}
        ${row('eye','Метки','Настройки отметок сообщений',"nativeOpen('marks')")}
        <button type="button" class="home-row" onclick="toggleSeconds()" role="switch" aria-checked="${!!state.show_seconds}"><span class="home-icon">${icon('clock')}</span><span class="home-copy"><span class="home-title">${T('Секунды везде')}</span><span class="home-sub" style="display:block">${T('Показывать секунды во времени сообщений')}</span></span><span class="switch ${state.show_seconds ? 'on' : ''}"></span></button>
      </div>
      <div class="home-section-title">${T('Дополнительно')}</div>
      <div class="home-group">
        ${row('plugin','Плагины','exteraGram',"nativeOpen('plugins')")}
        ${row('pet',state.petFace+' '+state.petName,state.petMood,"nativeOpen('pet')")}
        ${state.isOwner ? row('sparkle','Панель владельца','Бейджи и проверка стриков',"nativeOpen('badges')") : ''}
      </div>
      <div class="home-quick"><button onclick="quickPet('pet',event)">${T('Погладить')}</button><button onclick="quickPet('feed',event)">${T('Покормить')}</button></div>
      <div class="home-section-title">${T('Сообщество')}</div>
      <div class="home-group">
        ${row('plane','Канал Telegyou','t.me/telegyoumod',"nativeOpen('channel')")}
        ${row('chat','Наш чат','Обсуждение Telegyou',"nativeOpen('chat')")}
      </div>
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
    # A missing or renamed bridge must fail the build rather than ship a dead settings button.
    routes = set(re.findall(r"nativeOpen\('([a-z]+)'\)", html))
    native_routes = set(re.findall(r'"([a-z]+)"\.equals\(page\)', java))
    required = {"more", "whatsnew", "security", "appearance", "design", "archive", "pet", "plugins", "stats", "marks", "badges"}
    if routes - native_routes or required - routes:
        raise SystemExit(f"Telegyou settings route regression: unhandled={routes-native_routes}, missing={required-routes}")
    print(f"Telegyou settings: verified {len(routes)} WebView routes")
else:
    raise SystemExit("Telegyou home redesign: generated native WebView bridge is missing")

print("Telegyou home redesign: M3 Expressive home and live app version installed")
PY

