"""Install the local hub after WebView home, archive and account hooks."""
from pathlib import Path
import shutil
import sys
sys.path.insert(0, "mod")
from _ascii import install

base = Path("TMessagesProj/src/main")
ui = base / "java/org/telegram/ui"
assets = base / "assets/telegyou"
install("TelegyouDesignHub.java", str(ui)+"/")
shutil.copyfile(Path(__file__).with_name("design.html"), assets / "design.html")
web = ui / "TelegyouWebFragment.java"
java = web.read_text()
if "new TelegyouDesignHub(" not in java:
    anchor = "public void open(final String page) {"
    assert java.count(anchor) == 1
    java = java.replace(anchor, anchor + '''
            if (page != null && (page.startsWith("hub:") || page.equals("design") || page.equals("appearance") || page.equals("colors"))) {
                AndroidUtilities.runOnUIThread(() -> {
                    if (web != null) presentFragment(new TelegyouDesignHub(page.startsWith("hub:") ? page.substring(4) : ""));
                });
                return;
            }
            if ("inventory".equals(page)) {
                AndroidUtilities.runOnUIThread(() -> {
                    if (web != null) presentFragment(new TelegyouInventoryFragment());
                });
                return;
            }''')
    java = java.replace("root.addView(web, lp);", """root.addView(web, lp);
        TelegyouGarland.strip(root, TelegyouGarland.EDGE_TOP, AndroidUtilities.statusBarHeight, 4, .8f);""")
    web.write_text(java)

page = assets / "index.html"
html = page.read_text()
if "design-entry" not in html:
    # Pair Deleted with Security. The former panel row becomes the single wide hub.
    second = html.index('        <div class="tile-card" onclick="switchTab(2)">')
    end = html.index('\n      </div>', second)
    security = html.index('        <div class="tile-card" onclick="nativeOpen(\'security\')">')
    appearance = html.index('        <div class="tile-card" onclick="nativeOpen(\'appearance\')">',security)
    group = html.rindex('      <div class="grid-2">', end, security)
    after = html.index('\n      </div>',appearance)+len('\n      </div>')
    html = html[:second]+html[security:appearance].rstrip()+html[end:group]+html[after:]
    start = html.index('<button class="card row-card panel-entry"')
    end = html.index('</button>',start)
    row = html[start:html.index('<span><span class="tile-title">',start)].replace("panel-entry","panel-entry design-entry")
    html = html[:start]+row+"""<span><span class="tile-title">${T('Дизайн')}</span>
          <span class="subtext">${T('Стиль')} · ${T('Эффекты')} · ${T('Палитра')} · ${T('Нижняя панель')}</span></span>
      """+html[end:]
    html = html.replace("function switchTab(idx) {", """function switchTab(idx) {
  if (idx === 2) {
    updateDockPill(state.tab);
    return nativeOpen('design');
  }""").replace("'Удалённые', 'Стиль', 'Архив'", "'Удалённые', 'Дизайн', 'Архив'")
    html = html.replace("<span>Внешний вид</span>", "<span>Дизайн</span>")
    html = html.replace("</head>", """<style>
    #screen .design-entry {min-height:94px; padding:20px; gap:16px; border-radius:28px; background:var(--secondary);color:var(--on-secondary)!important}
    #screen .design-entry .tile-title {display:block;font-size:20px}
    #screen .design-entry .subtext {display:block;white-space:normal;line-height:1.4;margin-top:5px;color:inherit;opacity:.78}
    </style></head>""")
    page.write_text(html)

# Keep the search index aligned with palette, archive and privacy labels.
import json
import re
index = []
for flag, title, note in re.findall(r"\['((?:no_|keep_)\w+)', '([^']+)', '([^']+)'\]", html):
    index.append([title, "flag:"+flag, note])
colors = Path("mod/java/TelegyouColors.java").read_text().split("String[] TITLES = {")[1].split("};")[0]
for i, label in enumerate(re.findall(r'"([^"]+)"', colors)):
    index.append([label, "hub:color"+str(i), "палитра цвет"])
html = html.replace("/* hub-search-index */", "entries.push(..."+json.dumps(index,ensure_ascii=False)+");")
page.write_text(html)
