#!/bin/bash
set -eu
python3 - <<'PY'
from pathlib import Path
import sys
sys.path.insert(0,'mod')
from _ascii import install,to_ascii
root=Path('TMessagesProj/src/main')
ui=root/'java/org/telegram/ui'
for name in ['TelegyouUpdater','TelegyouUpdateAdmin','TelegyouCatalogControl']:
    install(name+'.java',str(ui)+'/')
def replace(p,old,new):
    s=p.read_text()
    if new in s: return
    if s.count(old)!=1: raise ValueError((p,old))
    p.write_text(s.replace(old,new))
anchor='        EditText filter = new EditText(getParentActivity());'
replace(ui/'TelegyouOwnerFragment.java',anchor,to_ascii('''        content.addView(button(getParentActivity(), "Доступ к каталогу Kangel",
                () -> TelegyouCatalogControl.open(getParentActivity())), lp(8));
        content.addView(button(getParentActivity(), "Управление обновлениями",
                () -> presentFragment(new TelegyouUpdateAdmin())), lp(8));
''')+anchor)
replace(ui/'ChatActivity.java','int custom = org.telegram.messenger.TelegyouColors.chatBackground();',"""int custom = (themeDelegate.wallpaper != null || (Theme.getCurrentTheme()!=null && Theme.getCurrentTheme().overrideWallpaper!=null)) ? 0 : org.telegram.messenger.TelegyouColors.chatBackground();""")
anchor='public void open(final String page) {'
replace(ui/'TelegyouWebFragment.java',anchor,anchor+'''
            if ("wallpapers".equals(page)) {
                AndroidUtilities.runOnUIThread(() -> { if (getParentActivity()!=null) presentFragment(new WallpapersListActivity(WallpapersListActivity.TYPE_ALL)); });
                return;
            }
            if ("updates".equals(page) || "updateOptions".equals(page)) {
                AndroidUtilities.runOnUIThread(() -> {
                    if (web == null || getParentActivity() == null) return;
                    if ("updates".equals(page)) TelegyouUpdater.checkNow(getParentActivity(), true);
                    else TelegyouUpdater.settings(getParentActivity());
                });
                return;
            }''')
html=root/'assets/telegyou/index.html'
replace(html,'''class="update-btn" onclick="nativeOpen('channel')"''','''class="update-btn" onclick="nativeOpen('updates')"''')
anchor="""      <div class="card row-card" onclick="nativeOpen('downloads')">"""
replace(html,anchor,"""      <div class="card row-card" onclick="nativeOpen('wallpapers')"><div class="tile-title">${T('Обои чата')}</div></div>
      <div class="card row-card" onclick="nativeOpen('updateOptions')">
        <div class="icon-badge" style="margin:0;"><svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M21 12a9 9 0 1 1-3-6.7L21 8m0-6v6h-6"/></svg></div>
        <div><div class="tile-title">${T('Обновления Telegyou')}</div><p class="subtext">${T('Проверка вручную и загрузка по Wi-Fi')}</p></div>
      </div>
"""+anchor)
PY
