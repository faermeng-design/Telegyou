#!/bin/bash
set -eu
python3 - <<'PY'
from pathlib import Path
base=Path('TMessagesProj/src/main')
web=base/'java/org/telegram/ui/TelegyouWebFragment.java'
s=web.read_text()
marker='        public void open(final String page) {'
insert='''        public boolean hasPlugins() { return org.telegram.messenger.TelegyouPluginOpen.available(); }

        @JavascriptInterface
'''
if 'public boolean hasPlugins()' not in s:
    assert s.count(marker)==1
    s=s.replace(marker,insert+marker)
guard=marker+'''
            if ("plugins".equals(page) && !org.telegram.messenger.TelegyouPluginOpen.available()) return;'''
if guard not in s:s=s.replace(marker,guard)
web.write_text(s)
html=base/'assets/telegyou/index.html'
s=html.read_text()
a='<div class="card row-card" onclick="nativeOpen(\'plugins\')">'
b='<div class="card row-card" style="display:${telegyouHasPlugins() ? \'\' : \'none\'}" onclick="nativeOpen(\'plugins\')">'
if b not in s:
    assert s.count(a)==1
    s=s.replace(a,b)
anchor='const NATIVE = window.TgyNative || null;'
helper=anchor+'''
function telegyouHasPlugins() {
  try { return !!(NATIVE && NATIVE.hasPlugins && NATIVE.hasPlugins()); }
  catch (_) { return false; }
}'''
if 'function telegyouHasPlugins()' not in s:
    assert s.count(anchor)==1
    s=s.replace(anchor,helper)
html.write_text(s)
PY
