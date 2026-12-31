#!/bin/bash
set -eu
python3 - <<'PY'
from pathlib import Path
import sys
sys.path.insert(0,'mod')
from _ascii import install
root=Path('TMessagesProj/src/main')
ui=root/'java/org/telegram/ui'
for name in ['TelegyouSettingsFormat','TelegyouSettingsBackup']:
    install(name+'.java',str(ui)+'/')
def replace(p,old,new):
    s=p.read_text()
    if new in s: return
    if s.count(old)!=1: raise ValueError((p,old))
    p.write_text(s.replace(old,new))
web=ui/'TelegyouWebFragment.java'
anchor='public class TelegyouWebFragment extends BaseFragment {'
replace(web,anchor,anchor+"""
    private final TelegyouSettingsBackup settingsBackup = new TelegyouSettingsBackup(this);

    @Override
    public void onActivityResultFragment(int code, int result, android.content.Intent data) {
        super.onActivityResultFragment(code, result, data);
        settingsBackup.result(code, result, data);
    }
""")
anchor='public void onFragmentDestroy() {'
replace(web,anchor,anchor+"""
        settingsBackup.dispose();""")
anchor='public void open(final String page) {'
replace(web,anchor,anchor+"""
            if ("settingsBackup".equals(page)) {
                AndroidUtilities.runOnUIThread(() -> {
                    if (web != null) settingsBackup.show();
                });
                return;
            }""")
html=root/'assets/telegyou/index.html'
anchor="""      <div class="card row-card" onclick="nativeOpen('downloads')">"""
replace(html,anchor,"""      <div class="card row-card" onclick="nativeOpen('settingsBackup')">
        <div class="icon-badge" style="margin:0;"><svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M7 16V3m-4 4 4-4 4 4m6 1v13m-4-4 4 4 4-4"/></svg></div>
        <div><div class="tile-title">${T('Экспорт и импорт настроек')}</div><p class="subtext">${T('Telegyou и Telegram')}</p></div>
      </div>
"""+anchor)
PY
