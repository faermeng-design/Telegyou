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

import json
def paths(kind):
    data = json.loads(pathlib.Path("mod/assets/m3-" + kind + ".json").read_text())
    for key, path in data.items():
        if not re.fullmatch(r"M[MLCQZ0-9., -]+", path):
            raise ValueError(f"Bad vector {key}")
    return json.dumps(data, separators=(",", ":"))

vectors = """
// BEGIN TGY SVG
const tgIcons = """ + paths("icons") + """;
const tgShapes = """ + paths("shapes") + """;
function tgSvg(name,size=24) {
  const path = (size === 96 ? tgShapes : tgIcons)[name];
  if (!path) throw Error('Missing SVG ' + name);
  return '<svg class="tg-svg" aria-hidden="true" viewBox="0 0 '+size+' '+size+'"><path fill-rule="evenodd" d="'+path+'"/></svg>';
}
// END TGY SVG
"""
if html.count("const MARKS = [") != 1:
    raise SystemExit("Missing vector insertion point")
html = html.replace("const MARKS = [", vectors+"const MARKS = [",1)
for symbol,name in [('🗑️','delete'),('❌','close'),('👻','visibility_off'),('🚫','cancel'),('⛔','lock'),
                    ('💨','cloud'), ('🔥','bolt'), ('🕳','radio_button_unchecked'), ('⚠️','warning'),
                    ('✖️','close'), ('⌫','delete'), ('∅','remove')]:
    html = html.replace("icon: '"+symbol+"'", "icon: tgSvg('"+name+"')")
for symbol,name in [('👻','visibility_off'),('👁️','visibility')]:
    html = html.replace('>'+symbol+'<', ">${tgSvg('"+name+"')}<")
html = html.replace('placeholder="🔍 ', 'placeholder="')
html = html.replace('>←</button>', """>${tgSvg('arrow_back')}</button>""")
html = html.replace('onclick="state.subView=null;render();"', 'aria-label="${esc(T(\'Назад\'))}" onclick="state.subView=null;render();"')
html = html.replace('onclick="setMark(', 'aria-label="${esc(T(m.label))}" aria-pressed="${state.deletedMark === m.id}" onclick="setMark(')
html = html.replace('<span>${state.deletedOpacity}%</span>', '<span id="tg-opacity">${state.deletedOpacity}%</span>')
html = html.replace('<input type="range" min="10" max="100"', """<input class="tg-range" aria-label="${esc(T('Прозрачность'))}" type="range" min="10" max="100" oninput="tgPreviewOpacity(this)" """)
html = html.replace('style="width:100%;accent-color:var(--accent);"',
                    'style="width:100%;accent-color:var(--accent);--fill:${(state.deletedOpacity-10)*100/90}%;"')
html = html.replace("function setDim(v)", """function tgPreviewOpacity(input) {
  const value = Number(input.value);
  input.style.setProperty('--fill', ((value - 10) * 100 / 90)+'%');
  document.getElementById('tg-opacity').textContent = value+'%';
  document.querySelector('.msg-bubble-sample').style.opacity = value / 100;
}
function setDim(v)""")
# Preserve status bar contrast for M3 and return to home after a secondary tab.
for before,after in [
    ("const light = document.body.classList.contains('light-mode');",
     "const light = state.m3e ? !state.m3eDark : document.body.classList.contains('light-mode');"),
    ("NATIVE.chrome(sub, light ? '#F5F5F7' : bg.bg, light);",
     "NATIVE.chrome(sub || state.tab !== 0, state.m3eSurface || (light ? '#F5F5F7' : bg.bg), light);"),
    ("if (open) open.classList.remove('open'); else state.subView = null;",
     """if (open) open.classList.remove('open');
  else if (state.subView) state.subView = null;
  else if (state.tab !== 0) { switchTab(0); return; }"""),
]:
    if html.count(before) != 1:
        raise SystemExit("Missing WebView navigation hook: "+before)
    html = html.replace(before,after,1)
html = html.replace("function render() {", """let tgLastTab = -1;
let tgOpenGroups = [];
function render() {""", 1)
html = html.replace("function saveState() {", """// Navigation is transient. Restore preferences only on a new WebView.
state.tab = 0;
state.subView = null;
function saveState() {""",1)
html = html.replace("  const screen = document.getElementById('screen');", """  const screen = document.getElementById('screen');
  if (tgLastTab === 0) tgOpenGroups = Array.from(screen.querySelectorAll('.tg-group'), el => el.open);
  screen.classList.toggle('tg-enter', tgLastTab !== state.tab);
  tgLastTab = state.tab;""",1)
css = r"""
  /* Appearance, message markers, privacy switches and archive. */
  body.m3e-mode .swatch-grid-3,body.m3e-mode .swatch-grid-2 {
    grid-template-columns:repeat(auto-fit,minmax(min(134px,100%),1fr));gap:6px}
  body.m3e-mode .swatch-btn {min-height:48px;overflow-wrap:anywhere}
  body.m3e-mode .avatar-grid {grid-template-columns:repeat(auto-fit,minmax(96px,1fr));gap:8px}
  body.m3e-mode .avatar-item {border-radius:22px;background:var(--card);padding:10px}
  body.m3e-mode .avatar-item.active,body.m3e-mode .swatch-btn.active {outline:2px solid var(--accent);outline-offset:-2px}
  body.m3e-mode .mark-row {grid-template-columns:repeat(auto-fit,minmax(48px,1fr));gap:4px}
  body.m3e-mode .mark-pill {height:48px;border-radius:14px;padding:0;color:var(--text);background:var(--bg)}
  body.m3e-mode .mark-pill.active {border-radius:24px;outline:2px solid var(--accent);outline-offset:-2px;background:var(--card)}
  body.m3e-mode .switch-row {margin-bottom:2px;border-radius:6px;min-height:72px;gap:14px}
  body.m3e-mode .switch-row:where(:first-of-type,:not(.switch-row + .switch-row)) {border-start-start-radius:24px;border-start-end-radius:24px}
  body.m3e-mode .switch-row:not(:has(+ .switch-row)) {border-end-start-radius:24px;border-end-end-radius:24px}
  body.m3e-mode .switch {flex-shrink:0}
  body.m3e-mode .grid-2 {grid-template-columns:repeat(2,minmax(0,1fr));gap:8px}
  body.m3e-mode .grid-2 .tile-card {min-width:0;overflow-wrap:anywhere;background:var(--card);min-height:136px;padding:16px}
  body.m3e-mode .grid-2 .tile-card .tg-svg {box-sizing:content-box;padding:10px;border-radius:16px;background:rgba(var(--accent-rgb),.2)}
  body.m3e-mode .section-label {letter-spacing:.03em;font-size:13px;color:var(--text-muted);margin:24px 12px 8px}
  body.m3e-mode .dev-input {min-height:52px;user-select:text;-webkit-user-select:text;font-size:16px}
  body.m3e-mode .bell-btn {min-width:48px;min-height:48px;display:grid;place-items:center;color:var(--text)}
  body.m3e-mode .tg-range {
    appearance:none;-webkit-appearance:none;margin:0;height:48px;border:none;cursor:pointer;
    background:linear-gradient(to right,var(--accent) 0 calc(var(--fill) - 6px),transparent calc(var(--fill) - 6px) calc(var(--fill) + 6px),rgba(var(--accent-rgb),.26) calc(var(--fill) + 6px)) center / 100% 12px no-repeat}
  body.m3e-mode .tg-range::-webkit-slider-runnable-track {border-radius:10px;height:12px;background:transparent}
  body.m3e-mode .tg-range::-webkit-slider-thumb {-webkit-appearance:none;width:5px;height:38px;margin-top:-13px;background:var(--accent);border-radius:6px;transition:transform 150ms ease}
  body.m3e-mode .tg-range:active::-webkit-slider-thumb {transform:scaleX(.66)}
  @media(prefers-reduced-motion:no-preference) {
    body.m3e-mode :is(.avatar-item,.mark-pill,.swatch-btn,.tile-card,.switch-row) {transition:transform .2s ease,border-radius .25s ease}
    body.m3e-mode :is(.avatar-item,.mark-pill,.swatch-btn,.tile-card,.switch-row):active {transform:scale(.96);border-radius:18px}
  }
  /* Telegyou home refresh — M3 Expressive */
  @supports not (height:100dvh) {html,body,#app {height:100vh}}
  #app {max-width:800px;container-type:inline-size}
  .scroll-area {padding-bottom:calc(136px + env(safe-area-inset-bottom,0px))}
  .tg-home {max-width:760px;margin:auto;padding-bottom:16px;--ease:cubic-bezier(.2,0,0,1);--ink:var(--text);color:var(--ink)}
  .tg-home button,.tg-home summary {font:inherit;color:inherit;display:flex;align-items:center;gap:14px;min-height:52px;cursor:pointer;position:relative;border:0;text-align:start;background:var(--card);padding:12px 16px;width:100%;transition:transform 220ms var(--ease),border-radius 260ms var(--ease);-webkit-tap-highlight-color:transparent}
  .tg-home button:focus-visible,.tg-home summary:focus-visible {outline:3px solid var(--accent);outline-offset:-3px}
  .tg-svg {width:24px;height:24px;flex-shrink:0;vertical-align:middle;fill:currentColor}
  .tg-bar,.tg-pet {display:flex;align-items:center;gap:8px}
  .tg-bar button {width:48px;min-height:48px;border-radius:50%;padding:0;justify-content:center;background:transparent}
  .tg-bar .tg-logo {width:auto;flex:1;min-width:0;font-size:17px;font-weight:600;gap:8px;overflow-wrap:anywhere}
  .tg-bar .tg-bell,.tg-pet button {background:var(--card)}
  .tg-logo small {font-size:12px;font-weight:500;color:var(--text-muted)}
  .tg-home h1 {font-size:clamp(26px,8vw,36px);line-height:1.12;letter-spacing:-.04em;margin:16px 5px 18px;font-weight:600;overflow-wrap:anywhere}
  .tg-home .tg-find {border-radius:32px;min-height:56px;color:var(--text-muted);padding-inline:20px;margin-bottom:12px}
  .tg-copy {flex:1;min-width:0;overflow-wrap:anywhere}
  .tg-copy small,.tg-hint {display:block;font-size:13px;line-height:1.35;margin-top:3px;font-weight:400;opacity:.83}
  .tg-home .tg-update {border-radius:26px;min-height:84px;font-size:19px;font-weight:600;background:#e9ddff;color:#301254;margin-bottom:8px}
  .tg-iris {--tile:#eee5ff;--fg:#351757;--badge:#d8baff}
  .tg-mint {--tile:#d4f1e6;--fg:#103c33;--badge:#a3e1cc}
  .tg-peach {--tile:#ffe4d7;--fg:#542613;--badge:#ffc7a2}
  .tg-sky {--tile:#dfeaff;--fg:#162e57;--badge:#b7d4ff}
  body:not(.light-mode):not(.m3e-light) .tg-iris {--tile:#332842;--fg:#f2e6ff;--badge:#594175}
  body:not(.light-mode):not(.m3e-light) .tg-mint {--tile:#1c3834;--fg:#bff6df;--badge:#28594b}
  body:not(.light-mode):not(.m3e-light) .tg-peach {--tile:#422d26;--fg:#ffdfc9;--badge:#754731}
  body:not(.light-mode):not(.m3e-light) .tg-sky {--tile:#24334e;--fg:#dbe7ff;--badge:#354f7d}
  body:not(.light-mode):not(.m3e-light) .tg-update {background:#4c3872;color:#f6efff}
  .tg-grid {display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:8px}
  .tg-grid .tg-tile {flex-direction:column;align-items:flex-start;gap:0;border-radius:24px;min-height:132px;padding:14px;background:var(--tile);color:var(--fg);overflow-wrap:anywhere}
  .tg-name {margin-top:12px;font-size:17px;font-weight:600;letter-spacing:-.02em;line-height:1.18;max-width:100%}
  .tg-hint {max-width:100%}
  .tg-badge {width:42px;height:42px;display:grid;place-items:center;flex-shrink:0;position:relative}
  .tg-badge svg:first-child {position:absolute;width:100%;height:100%;color:var(--badge);transition:transform 360ms cubic-bezier(.3,1.55,.45,1)}
  .tg-badge svg:last-child {position:relative;width:22px;height:22px}
  .tg-update .tg-badge {width:52px;height:52px;--badge:#ffdda3;color:#51370b}
  .tg-list {display:grid;gap:2px;border-radius:26px;overflow:hidden;margin-top:16px}
  .tg-list .tg-row,.tg-list summary {min-height:62px;border-radius:5px;font-weight:500}
  .tg-group summary {list-style:none}
  .tg-group summary::-webkit-details-marker {display:none}
  .tg-group summary svg:last-child {transition:transform 240ms var(--ease)}
  .tg-group[open] summary svg:last-child {transform:rotate(180deg)}
  .tg-group[open] summary {border-radius:18px;background:var(--card);background:color-mix(in srgb,var(--card),var(--accent) 18%)}
  .tg-group .tg-row {margin-top:2px;padding-inline-start:26px;font-weight:400}
  .tg-pet {margin:4px 0}
  .tg-pet button {border-radius:30px;justify-content:center;min-width:0;overflow-wrap:anywhere;padding:8px}
  .tg-home button:active,.tg-home summary:active {transform:scale(.965);border-radius:18px}
  .tg-home button:active .tg-badge svg:first-child {transform:rotate(24deg) scale(.86)}
  @keyframes tg-in {from {opacity:0;transform:translateY(10px) scale(.98)} to {opacity:1;transform:none}}
  @media(prefers-reduced-motion:no-preference) {
    .tg-group[open] .tg-row,.tg-enter .tg-grid,.tg-enter .tg-update {animation:tg-in 280ms var(--ease) backwards}
    .tg-enter .tg-grid {animation-delay:45ms}
  }
  @media(prefers-reduced-motion:reduce) {.tg-home * {transition:none!important;transform:none!important}}
  @container(max-width:350px) {.tg-grid .tg-tile {padding:12px}.tg-name {font-size:15px}.tg-hint {font-size:12px}}
  @container(max-width:295px) {.tg-grid {grid-template-columns:1fr}}
  @container(min-width:600px) {.tg-grid {grid-template-columns:repeat(3,minmax(0,1fr))}}
"""
html = html.replace("</style>", css + "\n</style>", 1)
home = r"""
  if (state.tab === 0) {
    const label = s => esc(T(s));
    const badge = (name,shape) => `<span class="tg-badge">${tgSvg(shape,96)}${tgSvg(name)}</span>`;
    const tile = (name,shape,title,hint,action,tone) => `<button type="button" class="tg-tile tg-${tone}" onclick="${action}">
      ${badge(name,shape)}<span class="tg-name">${label(title)}</span><span class="tg-hint">${label(hint)}</span></button>`;
    const row = (name,title,action,hint='') => `<button type="button" class="tg-row" onclick="${action}">${tgSvg(name)}
      <span class="tg-copy">${label(title)}${hint ? '<small>'+esc(hint)+'</small>' : ''}</span>${tgSvg('chevron_right')}</button>`;
    const group = (name,title,content) => `<details class="tg-group"><summary>${tgSvg(name)}<span class="tg-copy">${label(title)}</span>${tgSvg('keyboard_arrow_down')}</summary>${content}</details>`;
    screen.innerHTML = `
      <main class="tg-home">
        <header class="tg-bar">
          <button type="button" onclick="nativeOpen('close')" aria-label="${label('Назад')}">${tgSvg('arrow_back')}</button>
          <button type="button" class="tg-logo" onclick="handleVersionTap()">Telegyou <small>${esc(state.appVersion || '4.0.0')}</small></button>
          <button type="button" class="tg-bell" onclick="openNotifications()" aria-label="${label('Уведомления')}">${tgSvg('notifications')}${state.notifs.length ? '<span class="bell-dot"></span>' : ''}</button>
        </header>
        <h1>${label('Настройки мода')}</h1>
        <button type="button" class="tg-find" onclick="nativeOpen('more')">${tgSvg('search')}<span class="tg-copy">${label('Поиск настроек')}</span>${tgSvg('tune')}</button>
        <button type="button" class="tg-update" onclick="nativeOpen('whatsnew')">
          ${badge('star','Soft Burst')}<span class="tg-copy">${label('Что нового')}<small>Material 3 Expressive</small></span>${tgSvg('chevron_right')}
        </button>
        <div class="tg-grid">
          ${tile('palette','Flower','Внешний вид','Цвета и эффекты',"nativeOpen('appearance')",'iris')}
          ${tile('lock','Puffy Diamond','Защита','Режим призрака',"nativeOpen('security')",'mint')}
          ${tile('send','Sunny','Стрики','Серии общения',"nativeOpen('streaks')",'peach')}
          ${tile('grid_view','4-Leaf Clover','Дизайн',state.designStatus || 'Material 3 Expressive',"nativeOpen('design')",'sky')}
          ${tile('archive','6-Sided Cookie','Архив','Удалённые сообщения',"nativeOpen('archive')",'sky')}
          ${tile('apps','Gem','Плагины','exteraGram',"nativeOpen('plugins')",'iris')}
        </div>
        <section class="tg-list">
          ${group('chat','Чаты',[
            row('visibility','Кто печатает',"nativeOpen('typing')"),row('mic','Расшифровка',"nativeOpen('voice')"),
            row('history','Статистика',"nativeOpen('stats')"),row('label','Метки',"nativeOpen('marks')"),
            `<button type="button" class="tg-row" role="switch" aria-checked="${!!state.show_seconds}" onclick="toggleSeconds()">${tgSvg('schedule')}<span class="tg-copy">${label('Секунды везде')}</span><span class="switch ${state.show_seconds?'on':''}"></span></button>`
          ].join(''))}
          ${group('person','Профиль и язык',[
            row('image','Баннер',"nativeOpen('banner')"),row('language','Языки',"nativeOpen('language')"),
            row('pets','Питомец',"nativeOpen('pet')",[state.petName,state.petMood].filter(Boolean).join(' · ')),
            `<div class="tg-pet"><button onclick="quickPet('pet',event)">${label('Погладить')}</button><button onclick="quickPet('feed',event)">${label('Покормить')}</button></div>`
          ].join(''))}
          ${row('wifi','Прокси',"nativeOpen('proxy')")}
          ${group('forum','Сообщество',row('send','Канал Telegyou',"nativeOpen('channel')")+row('chat','Наш чат',"nativeOpen('chat')"))}
          ${state.isOwner ? row('star','Панель владельца',"nativeOpen('badges')") : ''}
          ${row('settings','Все настройки',"nativeOpen('more')")}
        </section>
      </main>`;
    screen.querySelectorAll('.tg-group').forEach((el,i) => { el.open = !!tgOpenGroups[i]; });
  } else if (state.tab === 1) {"""

pattern = re.compile(r"  if \(state\.tab === 0\) \{.*?\n  \} else if \(state\.tab === 1\) \{", re.S)
html, n = pattern.subn(lambda _: home, html, count=1)
if n != 1:
    raise SystemExit(f"Telegyou home redesign: expected one home render block, found {n}")

# Keep native version metadata in sync with the installed package, never a hard-coded beta string.
sync_marker = "    state.show_seconds = Boolean(s.show_seconds);"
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

