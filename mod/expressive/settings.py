"""Apply the shared skin after all settings pages have been assembled."""
from pathlib import Path

assets = Path(__file__).parent
page = Path("TMessagesProj/src/main/assets/telegyou/index.html")
html = page.read_text()
if 'id="m3-home"' in html:
    raise SystemExit(0)


def replace(old, new):
    global html
    if html.count(old) != 1:
        raise ValueError(f"Expected one settings hook for {old[:64]}")
    html = html.replace(old, new)


def icon(name):
    return (f'<svg aria-hidden="true" width="22" height="22" fill="currentColor" '
            f'viewBox="0 0 24 24"><use href="#m3-{name}"/></svg>')


replace('</head>', '<style>\n' + (assets / 'settings.css').read_text() + '</style>\n</head>')
replace('<body>', '<body>\n' + (assets / 'icons.svg').read_text())


def replace_icon(anchor, name):
    global html
    start = html.index('<svg', html.index(anchor))
    end = html.index('</svg>', start) + 6
    html = html[:start] + icon(name) + html[end:]


for i, name in enumerate(['home', 'delete', 'palette', 'archive']):
    replace_icon(f'data-tab="{i}"', name)
    if i:
        replace_icon(f'card" onclick="switchTab({i})"', name)

for action, name in [('security', 'lock'), ('appearance', 'tune'), ('banner', 'image'),
                     ('language', 'translate'), ('typing', 'keyboard'), ('voice', 'mic')]:
    replace_icon(f"""class="tile-card" onclick="nativeOpen('{action}')""", name)

replace_icon('onclick="openNotifications()"', 'search')
replace('onclick="openNotifications()"', """aria-label="${T('Поиск по настройкам')}" onclick="openSettingsSearch()" """)
replace('🌐', icon('language'))
for emoji, name in [('👻', 'visibility_off'), ('👁️', 'visibility')]:
    replace(f'<div style="font-size:28px;">{emoji}</div>', '<div class="icon-badge">' + icon(name) + '</div>')
replace("const dockNames = ['Главная', 'Удалённые', 'Внешний вид', 'Архив'];",
        "const dockNames = ['Главная', 'Удалённые', 'Стиль', 'Архив'];")
replace('<input class="dev-input" style="margin:0 0 12px;" placeholder="🔍 ',
        '<div class="archive-search">' + icon('search') + '<input class="dev-input" placeholder="')
replace('oninput="state.archiveQuery=this.value;updateArchiveList();" enterkeyhint="search" onkeydown="if(event.key===\'Enter\')this.blur();" />',
        'oninput="state.archiveQuery=this.value;updateArchiveList();" enterkeyhint="search" onkeydown="if(event.key===\'Enter\')this.blur();" /></div>')
replace('class="mark-pill ${', 'aria-label="${esc(T(m.label))}" class="mark-pill ${')
replace("    btn.classList.toggle('active', i === idx);",
        "    btn.classList.toggle('active', i === idx);\n    btn.setAttribute('aria-pressed', String(i === idx));")
# Freeze hit boundaries while flex-grow animates to prevent oscillation during a drag.
start = html.index('  const place = (clientX)')
end = html.index("  bar.addEventListener('pointerdown'", start)
html = html[:start] + """  const buttons = Array.from(bar.querySelectorAll('.nav-btn'));
  let edges = [];
  const place = (clientX) => {
    const idx = edges.findIndex(right => clientX <= right);
    const target = idx < 0 ? buttons.length - 1 : idx;
    buttons.forEach((button, i) => button.classList.toggle('active', i === target));
    return target;
  };

""" + html[end:]
replace('    pointer = e.pointerId; startX = e.clientX; dragging = false; swallow = false;',
        '    edges = buttons.map(button => button.getBoundingClientRect().right);\n    pointer = e.pointerId; startX = e.clientX; dragging = false; swallow = false;')
replace('onchange="setDim(Number(this.value))"', '''aria-label="${T('Прозрачность')}"
                 oninput="this.style.setProperty('--fill', (this.value-10)/.9+'%');this.previousElementSibling.lastElementChild.textContent=this.value+'%'"
                 onchange="setDim(Number(this.value))"''')
replace('value="${state.deletedOpacity}" style="width:100%;',
        'value="${state.deletedOpacity}" style="--fill:${(state.deletedOpacity-10)/.9}%;width:100%;')
# Keep the message preview faithful to the selected Telegram marker.
replace('${m.icon}', """${m.id === 'off' ? esc(T(m.label)) :
                  `<svg width="22" height="22" fill="currentColor" aria-hidden="true"><use href="#m3-${m.id === 'trash' ? 'delete' : m.id}"/></svg>`}""")
replace("${T('Версия')} 1.0.0 beta • Telegyou Build", "Telegyou · 3.9.4")
replace('<div class="card hero-card">', """<div class="card hero-card">
        <button class="m3-shortcut" onclick="nativeOpen('release')">
          <span class="m3-sample" aria-hidden="true"><i></i><i></i><i></i><i></i><i></i></span>
          <span>${T('Что нового')}</span>
          <strong>3.9.4</strong>
        </button>""")
replace("""${state.notifs.length ? '<span class="bell-dot"></span>' : ''}""", "")
replace('<div id="notif-modal"', """<div id="settings-search" role="dialog" aria-modal="true" aria-label="Поиск по настройкам" class="modal-backdrop" onclick="if(event.target===this)closeModal('settings-search')">
  <div class="modal-box">
    <header><input type="search" class="dev-input" aria-label="Поиск по настройкам" placeholder="Поиск по настройкам">
      <button aria-label="Закрыть" onclick="closeModal('settings-search')">""" + icon('x') + """</button>
    </header>
    <div class="search-results"></div>
  </div>
</div>
<div id="notif-modal" """.rstrip())
replace("function openNotifications()", (assets / "search.js").read_text() + "\nfunction openNotifications()")
page.write_text(html)

