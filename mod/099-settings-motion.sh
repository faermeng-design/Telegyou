#!/bin/bash
set -eu
python3 - <<'PY'
from pathlib import Path
p = Path("TMessagesProj/src/main/assets/telegyou/index.html")
s = p.read_text()
if "function enterSettingsPage(" in s:
    raise SystemExit(0)
def change(a,b,n=1):
    global s
    if s.count(a)!=n:
        raise ValueError(a[:70])
    s=s.replace(a,b)

marker = """      <div class="grid-2">
        <div class="tile-card" onclick="switchTab(1)">"""
change(marker, """      <div class="grid-2">
        <button class="tile-card streak-entry" onclick="nativeOpen('streaks')">
          <span class="icon-badge"><svg width="24" height="24" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M2 3.4 22 12 2 20.6l.01-6.7L16 12 2.01 10.1Z"/></svg></span>
          <span class="tile-title">${T('Стрики')}</span>
          <span class="subtext">${T('Серии и статистика')}</span>
        </button>
        <button class="tile-card quest-entry" onclick="nativeOpen('quests')">
          <span class="icon-badge"><svg width="24" height="24" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M5 2h14v2h3v4a5 5 0 0 1-5 5h-.4A7 7 0 0 1 13 15v3h4v3H7v-3h4v-3a7 7 0 0 1-3.6-2H7a5 5 0 0 1-5-5V4h3zm0 4H4v2a3 3 0 0 0 2 2.8A10 10 0 0 1 5 6zm14 0a10 10 0 0 1-1 4.8A3 3 0 0 0 20 8V6Z"/></svg></span>
          <span class="tile-title">${T('Задания')}</span>
          <span class="subtext">${T('Прогресс и награды')}</span>
        </button>
      </div>
""" + marker)
change("</head>", """<style>
#screen button.tile-card { font:inherit; text-align:start; color:var(--text); align-items:flex-start; width:100% }
#screen button.tile-card span { display:block }
#screen button.tile-card .icon-badge { display:grid; place-items:center; margin:0 0 10px }
#screen button.tile-card .subtext { margin-top:4px }
#screen .streak-entry svg { transform:rotate(-35deg) }
#screen .switch { transition:background-color .22s ease }
#screen .switch::after { transition:transform .32s var(--spring) }
#dock-bar .nav-btn { transition-timing-function:cubic-bezier(.24,.12,.18,1) }
@media(prefers-reduced-motion:reduce) {
  #screen *,#screen *::after,#dock-bar *,.modal-box * { transition:none!important; animation:none!important }
}
</style></head>""")
change("function openSettingsSearch()", Path("mod/expressive/motion.js").read_text()+"\nfunction openSettingsSearch()")
change("function switchTab(idx) {", """function switchTab(idx) {
  const direction = Math.sign(idx-state.tab);""")
change("  updateDockPill(idx);\n  render();", "  updateDockPill(idx);\n  render();\n  enterSettingsPage(direction);")
change("""onclick="toggleKey('${k}')\"""", """role="switch" aria-checked="${!!state[k]}" data-flag="${k}" onclick="toggleKey('${k}')\"""",2)
change("  saveState();\n  render();\n}\n\nfunction switchTab", "  saveState();\n  updateSettingsSwitches();\n}\n\nfunction switchTab")
change("Telegyou · 3.9.2", "Telegyou · 3.9.2 (7381)")
# Avoid repeated synchronous WebView-to-Java calls for the same setting labels.
change("function T(s) {", """var labelCache;
function T(s) {""")
change("    return (NATIVE && NATIVE.t) ? NATIVE.t(s) : s;", """    if (!NATIVE || !NATIVE.t) return s;
    if (!labelCache || labelCache.size > 256) labelCache = new Map();
    if (!labelCache.has(s)) labelCache.set(s, NATIVE.t(s));
    return labelCache.get(s);""")
change("function syncFromNative() {", "function syncFromNative() {\n  if (labelCache) labelCache.clear();")
p.write_text(s)
PY
