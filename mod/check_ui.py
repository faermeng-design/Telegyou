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
    "TelegyouDesignFragment.java": ["new TelegyouSlider(", "addPanelChoice("],
    "Components/RadialProgressView.java": ["TelegyouExpressive.drawLoadingMorph(canvas, cicleRect, progressPaint)"],
    "../messenger/TelegyouContours.java": ["float[][] RADII", "Flower", "Soft Burst", "Gem"],
    "../messenger/TelegyouPasswordShapes.java": ["TelegyouContours.RADII"],
    "TelegyouGarland.java": ["tabsRef.get()", "tabsPos[1] - overlayPos[1]"],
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
  style:{setProperty(){},removeProperty(){}}, classList:{
    names:new Set(),add(key){this.names.add(key)},remove(key){this.names.delete(key)},
    contains(key){return this.names.has(key)},toggle(key,on){if(on===undefined) on=!this.contains(key);
      if(on) this.add(key); else this.remove(key);return on}
  },
  addEventListener(){},querySelectorAll(){return []},innerHTML:''
});
const elements=new Map();
const document={body:element(),documentElement:element(),addEventListener(){},
  querySelector(){return null},querySelectorAll(){return []},
  getElementById(id){if (!elements.has(id)) elements.set(id,element());return elements.get(id)}
};
let mockOwner=false, mockDark=false;
const window={TgyNative:{t:s=>s,chrome(sub,bg,light){window.lastChrome={sub,bg,light}},load:()=>JSON.stringify({isOwner:mockOwner,m3e:true,
  m3e_dark:mockDark, app_version:'4.0.0',petName:'<img src=x>',label:2,dim:50}),loadArchive:()=>'[]'}};
const localStorage={getItem:()=>JSON.stringify({tab:3,subView:'ghost'}),setItem(){}};
""" + js + r"""
if (state.tab!==0 || state.subView) throw Error('Stale tab after cold start');
const rootScreen = document.getElementById('screen');
for (mockOwner of [false,true]) for (mockDark of [false,true]) {
  refreshFromNative();
  if(window.lastChrome.light === mockDark || window.lastChrome.sub) throw Error('Wrong home status bar');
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
  switchTab(1);
  if(!window.lastChrome.sub) throw Error('Wrong back target');
  state.subView='ghost';goBack();
  if(state.tab!==1 || state.subView) throw Error('Back from ghost settings');
  goBack();
  if(state.tab!==0) throw Error('Back to home');
  for(const tab of [1,2,3,0]){
    switchTab(tab);
    if(!rootScreen.innerHTML.trim()) throw Error('Empty tab '+tab);
    if(tab===1){
      for(const sub of ['ghost','deletedView']) {state.subView=sub;render()}
      if(!rootScreen.innerHTML.includes('class="tg-range"') ||
         !rootScreen.innerHTML.includes('id="tg-opacity"')) throw Error('Missing opacity slider');
    }
  }
}
"""
        target.write_text(harness, encoding="utf-8")
        subprocess.run([node, str(target)], check=True, timeout=25)
else:
    sys.exit("Node.js required to verify generated settings")
print(f"Generated UI verified: {len(routes)} HTML routes, {len(hooks)} native sources, both themes and owner states")

# Real CSS layout and button events on the Chrome installed on hosted Linux runners.
# Use a local fixture only, with no user session, Telegram API or network assets.
chrome = shutil.which("google-chrome") or shutil.which("google-chrome-stable")
if chrome:
    with tempfile.TemporaryDirectory() as directory:
        page = Path(directory)/"mobile.html"
        stub = """<script>
const seenRoutes=[];
window.TgyNative={t:s=>s,chrome(){},open:s=>seenRoutes.push(s),load:()=>JSON.stringify({
  m3e:true,m3e_dark:true,designStatus:"Material 3 Expressive",app_version:"4.0.0",label:2,dim:50
})};
</script>"""
        check = """<script>
const dashboard = document.querySelector('.tg-home');
const cards=dashboard.querySelectorAll('.tg-tile');
const layoutResults=[];
for(const px of [320,360,412,720]) {
  const app=document.getElementById('app');
  app.style.width=px+'px';
  const scroll=document.getElementById('screen');
  for(const d of dashboard.querySelectorAll('details')) d.open=true;
  const cols=getComputedStyle(dashboard.querySelector('.tg-grid')).gridTemplateColumns.split(' ').length;
  if(cols!==(px<600 ? 2 : 3) || scroll.scrollWidth>scroll.clientWidth+1 ||
     [...cards].some(c=>c.scrollWidth>c.clientWidth+1 || c.clientHeight<48)) {
    throw Error('Overflow or wrong grid at '+px);
  }
  layoutResults.push(px);
}
for(const button of [...cards,dashboard.querySelector('.tg-update'),dashboard.querySelector('.tg-find')]) button.click();
switchTab(1);
state.subView='deletedView';
render();
const range=document.querySelector('.tg-range');
range.value='73';
range.dispatchEvent(new Event('input'));
if(document.getElementById('tg-opacity').textContent!=='73%' ||
   document.querySelector('.msg-bubble-sample').style.opacity!=='0.73') throw Error('Opacity preview');
if(layoutResults.length===4 && seenRoutes.join(',')==='appearance,security,streaks,design,archive,plugins,whatsnew,more')
  document.documentElement.dataset.layoutTest='pass';
</script>"""
        page.write_text(html.replace("<script>",stub+"<script>",1).replace("</body>",check+"</body>"),encoding="utf-8")
        command = [chrome,"--headless=new","--disable-gpu","--disable-background-networking",
                   "--no-first-run","--disable-dev-shm-usage","--window-size=900,900",
                   "--user-data-dir="+directory+"/chrome","--dump-dom",page.as_uri()]
        result=subprocess.run(command,capture_output=True,text=True,timeout=35)
        if result.returncode or 'data-layout-test="pass"' not in result.stdout:
            sys.exit("Chrome settings layout/click check failed: "+result.stderr[-800:])
        print("Chrome: verified 320, 360, 412 and 720 CSS px layouts and 8 button events")
else:
    print("Chrome not available locally. Skipped browser-only layout checks.")
