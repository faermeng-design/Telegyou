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
routes = set(re.findall(r"nativeOpen\('([a-z]+)'\)", html))
native = set(re.findall(r'"([a-z]+)"\.equals\(page\)', bridge))
required = {"more", "whatsnew", "security", "appearance", "design", "archive", "pet",
            "plugins", "stats", "marks", "badges", "language", "typing", "voice", "banner"}
missing = (routes - native) | (required - routes)
if missing:
    sys.exit(f"UI regression: missing settings routes {sorted(missing)}")
for marker in ["TelegyouGarland.abovePanel(contentView, tabsViewWrapper)",
               "TelegyouExpressive.styleTabs(tabsView, tabsViewBackground",
               "TelegyouWhatsNew.maybeShow"]:
    if marker not in tabs:
        sys.exit(f"UI regression: missing main tabs hook {marker}")
assert (ui / "Components/TelegyouWhatsNew.java").is_file()
node = shutil.which("node")
if node:
    js = "\n".join(re.findall(r"<script[^>]*>(.*?)</script>", html, re.S))
    assert js, "Generated HTML has no script"
    with tempfile.TemporaryDirectory() as directory:
        target = Path(directory) / "index.js"
        target.write_text(js, encoding="utf-8")
        subprocess.run([node, "--check", str(target)], check=True)
        # Exercise the actual render block in both entitlement states. No private data.
        m = re.search(r"  if \(state\.tab === 0\) \{(.*?)\n  \} else if \(state\.tab === 1\)", js, re.S)
        assert m, "Generated settings home is missing"
        harness = """
const T = s => String(s);
const esc = s => String(s);
const state = {petFace:'(o_o)',petName:'Test',petMood:'OK',notifs:[],show_seconds:false,designStatus:'Material 3 Expressive'};
const screen = {};
function renderHome() {
""" + m.group(1) + """
}
for (const owner of [false, true]) {
  state.isOwner = owner;
  renderHome();
  for (const route of ['more','whatsnew','security','appearance','design','archive','pet','plugins','stats','marks']) {
    if (!screen.innerHTML.includes("nativeOpen('" + route + "')")) throw Error('Missing rendered route: ' + route);
  }
  if (screen.innerHTML.includes("nativeOpen('badges')") !== owner) throw Error('Owner route visibility regression');
}
"""
        target.write_text(harness, encoding="utf-8")
        subprocess.run([node, str(target)], check=True)
else:
    print("Node.js unavailable: route cross-check passed, JavaScript runtime check skipped")
print(f"Generated UI verified: {len(routes)} HTML routes, native hooks, home render, release notes")
