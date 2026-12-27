#!/bin/bash
set -eu
python3 - <<'PY'
from pathlib import Path
import sys
sys.path.insert(0,'mod')
from _ascii import install,to_ascii
root=Path('TMessagesProj/src/main')
ui=root/'java/org/telegram/ui'
for name in ['TelegyouUpdater','TelegyouUpdateAdmin']:
    install(name+'.java',str(ui)+'/')
def replace(p,old,new):
    s=p.read_text()
    if new in s: return
    if s.count(old)!=1: raise ValueError((p,old))
    p.write_text(s.replace(old,new))
anchor='        EditText filter = new EditText(getParentActivity());'
replace(ui/'TelegyouOwnerFragment.java',anchor,to_ascii('''        content.addView(button(getParentActivity(), "Управление обновлениями",
                () -> presentFragment(new TelegyouUpdateAdmin())), lp(8));
''')+anchor)
anchor='public void open(final String page) {'
replace(ui/'TelegyouWebFragment.java',anchor,anchor+'''
            if ("updates".equals(page) || "updateOptions".equals(page)) {
                AndroidUtilities.runOnUIThread(() -> {
                    if (web == null || getParentActivity() == null) return;
                    if ("updates".equals(page)) TelegyouUpdater.checkNow(getParentActivity(), true);
                    else TelegyouUpdater.settings(getParentActivity());
                });
                return;
            }''')
anchor='        showAccountChangeHint();'
replace(ui/'MainTabsActivity.java',anchor,anchor+'''
        AndroidUtilities.runOnUIThread(() -> {
            if (fragmentView != null && fragmentView.isShown() && !isPaused && getParentActivity() != null
                    && !TelegyouRelease.pending(getParentActivity())) {
                TelegyouUpdater.checkNow(getParentActivity(), false);
            }
        }, 2500);''')
html=root/'assets/telegyou/index.html'
replace(html,'''class="update-btn" onclick="nativeOpen('channel')"''','''class="update-btn" onclick="nativeOpen('updates')"''')
anchor="""      <div class="card row-card" onclick="nativeOpen('downloads')">"""
replace(html,anchor,"""      <div class="card row-card" onclick="nativeOpen('updateOptions')">
        <div class="icon-badge" style="margin:0;"><svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M21 12a9 9 0 1 1-3-6.7L21 8m0-6v6h-6"/></svg></div>
        <div><div class="tile-title">${T('Обновления Telegyou')}</div><p class="subtext">${T('Автопроверка и загрузка по Wi-Fi')}</p></div>
      </div>
"""+anchor)
PY
