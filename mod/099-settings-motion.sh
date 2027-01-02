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
s=s.replace('<strong>4.1.0</strong>', '<strong>5.0.4</strong>')
change("</head>", """<style>
#serverCountCard { flex-wrap:nowrap; gap:6px; justify-content:space-between; max-width:100%; box-sizing:border-box }
#serverCountCard .server-count-caption { flex:1 1 auto; min-width:0; overflow-wrap:anywhere }
#serverCountValue { white-space:nowrap; flex:none; font-size:clamp(16px,5vw,24px); overflow-wrap:normal }
#screen .grid-2 { grid-template-columns:repeat(2,minmax(0,1fr)) }
#screen .tile-card { min-width:0; overflow-wrap:anywhere }
@media(max-width:320px){#screen .grid-2 {grid-template-columns:minmax(0,1fr)}}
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
build = int(next(line.split("=")[1] for line in Path("gradle.properties").read_text().splitlines()
                 if line.startswith("APP_VERSION_CODE=")))
change("Telegyou · 4.1.0", f"Telegyou · 5.0.4 ({build})")
# Avoid repeated synchronous WebView-to-Java calls for the same setting labels.
change("function T(s) {", """var labelCache;
function T(s) {""")
change("    return (NATIVE && NATIVE.t) ? NATIVE.t(s) : s;", """    if (!NATIVE || !NATIVE.t) return s;
    if (!labelCache || labelCache.size > 256) labelCache = new Map();
    if (!labelCache.has(s)) labelCache.set(s, NATIVE.t(s));
    return labelCache.get(s);""")
change("function syncFromNative() {", "function syncFromNative() {\n  if (labelCache) labelCache.clear();")
change("function applyTheme() {", """function applyTheme() {
  const palette = COLORS.find(c => c.id === state.color) || COLORS[0];
  const rgb = (state.m3eAccentRgb || palette.rgb).split(',').map(Number);
  const light = state.m3e ? !state.m3eDark : Boolean(palette.light);
  const channels = rgb.map(v => {
    const x = v / 255;
    return x <= .04045 ? x / 12.92 : ((x + .055) / 1.055) ** 2.4;
  });
  const luminance = channels[0]*.2126 + channels[1]*.7152 + channels[2]*.0722;
  const css = document.body.style;
  css.setProperty('--pri', 'rgb(' + rgb.join(',') + ')');
  css.setProperty('--on-pri', luminance > .179 ? '#101014' : '#ffffff');
  css.setProperty('--secondary', 'rgb(' + rgb.map(v => Math.round(v*.18 + (light ? 207 : 38))).join(',') + ')');
  css.setProperty('--on-secondary', light ? '#211f26' : '#f4f1fa');""")
change("  state.color = id;", """  state.color = id;
  const picked = COLORS.find(c => c.id === id);
  if (picked) {
    state.m3eAccent = picked.hex;
    state.m3eAccentRgb = picked.rgb;
  }""")
change('''<div class="card row-card" onclick="nativeOpen('proxy')">''', '''<button class="card row-card panel-entry" onclick="nativeOpen('design')" style="width:100%;text-align:start;font:inherit;color:inherit">
        <span class="icon-badge"><svg width="22" height="22" fill="currentColor"><use href="#m3-tune"/></svg></span>
        <span><span class="tile-title">${T('Нижняя панель')}</span><br><span class="subtext">${T('Размер панели')} · ${T('Стиль')}</span></span>
      </button>
      <div class="card row-card" onclick="nativeOpen('proxy')">''')
p.write_text(s)
PY

