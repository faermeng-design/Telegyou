"""Check the fully generated Android sources (ordinary and plugin builds)."""
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import sys

root = Path("TMessagesProj/src/main")
html = (root / "assets/telegyou/index.html").read_text(encoding="utf-8")
ui = root / "java/org/telegram/ui"
bridge = (ui / "TelegyouWebFragment.java").read_text(encoding="utf-8")
tabs = (ui / "MainTabsActivity.java").read_text(encoding="utf-8")
routes = set(re.findall(r"nativeOpen\('([a-z_]+)'\)", html))
native = set(re.findall(r'"([a-z_]+)"\.equals\(page\)', bridge))
required = {"more", "whatsnew", "security", "appearance", "design", "archive", "pet",
            "plugins", "stats", "marks", "badges", "language", "typing", "voice", "banner", "close", "streaks", "proxy", "archive_settings"}
missing = (routes - native) | (required - routes)
if missing:
    sys.exit(f"UI regression: missing settings routes {sorted(missing)}")
for marker in ["TelegyouGarland.abovePanel(contentView, tabsViewWrapper)",
               "TelegyouExpressive.styleTabs(tabsView, tabsViewBackground",
               "TelegyouWhatsNew.maybeShow"]:
    if marker not in tabs:
        sys.exit(f"UI regression: missing main tabs hook {marker}")
assert (ui / "Components/TelegyouWhatsNew.java").is_file()
hooks = {
    "MainTabsLayout.java": ["drawTelegyouPill(canvas)", "TelegyouExpressive.tabsIndicator("],
    "Components/FilterTabsView.java": ["TelegyouExpressive.drawFolderChips(", "if (materialFolders) drawSelector(canvas);"],
    "Components/SeekBarView.java": ["TelegyouExpressive.drawM3Slider("],
    "Components/FragmentFloatingButton.java": ["int s = org.telegram.messenger.TelegyouExpressive.fabSizeDp();"],
    "Components/RecyclerListView.java": ["tgSectionColor", "TelegyouExpressive.attachUniversalList"],
    "Components/ChatAvatarContainer.java": ["tgMaterialTitle"],
    "SettingsActivity.java": ["tgIconSurface"],
    "TelegyouSettingsFragment.java": ["View whatsNew = tile(", "new TelegyouStreakListFragment()"],
    "TelegyouDesignFragment.java": ["new TelegyouSlider("],
    "TelegyouUi.java": ["TelegyouM3Icons.PALETTE"],
    "TelegyouSlider.java": ["TelegyouExpressive.drawM3Slider("],
    "../messenger/TelegyouExpressive.java": ["tabsSurface(dark())"],
}
for file, markers in hooks.items():
    source = (ui/file).read_text(encoding="utf-8")
    for marker in markers:
        if marker not in source:
            sys.exit(f"UI regression: {file} missing {marker}")
if "TelegyouBadgeAdmin.isOwner(currentAccount)) presentFragment" not in bridge:
    sys.exit("UI regression: native owner guard missing")
node = shutil.which("node")
if node:
    js = "\n".join(re.findall(r"<script[^>]*>(.*?)</script>", html, re.S))
    assert js, "Generated HTML has no script"
    with tempfile.TemporaryDirectory() as directory:
        target = Path(directory) / "index.js"
        target.write_text(js, encoding="utf-8")
        subprocess.run([node, "--check", str(target)], check=True)
        # Execute the complete generated page with a minimal DOM and a local Android bridge.
        harness = r"""
const element=()=>({
  style:{setProperty(){},removeProperty(){}}, classList:{add(){},remove(){},toggle(){}},
  addEventListener(){},querySelectorAll(){return []},innerHTML:''
});
const elements=new Map();
const document={body:element(),documentElement:element(),addEventListener(){},
  querySelector(){return null},querySelectorAll(){return []},
  getElementById(id){if (!elements.has(id)) elements.set(id,element());return elements.get(id)}
};
let mockOwner=false, mockDark=false;
const window={TgyNative:{t:s=>s,load:()=>JSON.stringify({isOwner:mockOwner,m3e:true,
  m3e_dark:mockDark, app_version:'4.0.0',petName:'<img src=x>',label:2,dim:50}),loadArchive:()=>'[]'}};
const localStorage={getItem:()=>JSON.stringify({tab:3,subView:'ghost'}),setItem(){}};
""" + js + r"""
if (state.tab!==0 || state.subView) throw Error('Stale tab after cold start');
const rootScreen = document.getElementById('screen');
for (mockOwner of [false,true]) for (mockDark of [false,true]) {
  refreshFromNative();
  const home = rootScreen.innerHTML;
  if ((home.match(/class="tg-tile /g)||[]).length !== 6 || !home.includes('viewBox="0 0 96 96"'))
    throw Error('Missing expressive cards or Figma shapes');
  if (home.includes('<img src=x>') || home.includes('undefined')) throw Error('Bad home data');
  for (const route of ['more','whatsnew','security','appearance','design','archive','pet','plugins',
                       'stats','marks','proxy','streaks','language','typing','voice','banner','close']) {
    if (!home.includes("nativeOpen('" + route + "')")) throw Error('Missing rendered route: ' + route);
  }
  if (home.includes("nativeOpen('badges')") !== mockOwner) throw Error('Owner route visibility');
  toggleSeconds();
  if (!rootScreen.innerHTML.includes('aria-checked="true"')) throw Error('Seconds toggle');
  for(const tab of [1,2,3,0]){
    switchTab(tab);
    if(!rootScreen.innerHTML.trim()) throw Error('Empty tab '+tab);
    if(tab===1) for(const sub of ['ghost','deletedView']) {state.subView=sub;render()}
  }
}
"""
        target.write_text(harness, encoding="utf-8")
        subprocess.run([node, str(target)], check=True, timeout=25)
else:
    sys.exit("Node.js required to verify generated settings")
print(f"Generated UI verified: {len(routes)} HTML routes, {len(hooks)} native sources, both themes and owner states")
