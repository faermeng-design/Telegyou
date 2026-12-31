#!/bin/bash
set -eu
python3 - <<'PY'
from pathlib import Path
import sys
sys.path.insert(0, "mod")
from _ascii import install, to_ascii

base = Path("TMessagesProj/src/main")
root = base / "java/org/telegram"
install("TelegyouDownloads.java", str(root / "messenger") + "/")
loader = root / "messenger/FileLoadOperation.java"
s = loader.read_text()
if "TelegyouDownloads.window" not in s:
    i = s.index("        if (paused || reuploadingCdn", s.index("protected void startDownloadRequest(int useConnectionType)"))
    j = s.index("        int count = 1;", i)
    end = s.index(";", s.index("currentMaxDownloadRequests - requestInfos.size() -",j))
    assert s[i:end].count("currentMaxDownloadRequests") == 3
    loader.write_text(s[:i] + """        int requestWindow = useDownloadByteBudget && !forceSmallChunk && !isStory
                && !isPreloadVideoOperation && totalBytesCount >= 4L * 1024 * 1024
                ? TelegyouDownloads.window(currentMaxDownloadRequests, currentDownloadChunkSize)
                : currentMaxDownloadRequests;
""" + s[i:end].replace("currentMaxDownloadRequests","requestWindow") + s[end:])

web = root / "ui/TelegyouWebFragment.java"
s = web.read_text()
anchor = "public void open(final String page) {"
assert s.count(anchor) == 1
if '"downloads".equals(page)' not in s:
    web.write_text(s.replace(anchor, anchor + to_ascii("""
            if ("downloads".equals(page)) {
                AndroidUtilities.runOnUIThread(() -> {
                    if (web == null || getParentActivity() == null) return;
                    int selected = org.telegram.messenger.TelegyouDownloads.mode();
                    CharSequence[] modes = {
                        org.telegram.messenger.TelegyouLang.t("Стандартный"),
                        org.telegram.messenger.TelegyouLang.t("Автоматический"),
                        org.telegram.messenger.TelegyouLang.t("Ускоренный"),
                        org.telegram.messenger.TelegyouLang.t("Только Wi-Fi")
                    };
                    if (selected >= 0 && selected < modes.length) modes[selected] = "✓  " + modes[selected];
                    org.telegram.ui.ActionBar.AlertDialog.Builder dialog = new org.telegram.ui.ActionBar.AlertDialog.Builder(getParentActivity());
                    dialog.setTitle(org.telegram.messenger.TelegyouLang.t("Ускорение загрузки"));
                    dialog.setMessage(org.telegram.messenger.TelegyouLang.t("Для файлов от 4 МБ. Стандартный режим отключает ускорение. Автоматический учитывает скорость безлимитной сети. При заряде до 20%, перегреве или экономии энергии действует стандартный режим."));
                    dialog.setItems(modes, (d, index) -> org.telegram.messenger.TelegyouDownloads.select(index));
                    showDialog(dialog.create());
                });
                return;
            }""")))
home = base / "assets/telegyou/index.html"
s = home.read_text()
anchor = """      <div class="card row-card" onclick="nativeOpen('proxy')">"""
assert s.count(anchor) == 1
if "nativeOpen('downloads')" not in s:
    home.write_text(s.replace(anchor, """      <div class="card row-card" onclick="nativeOpen('downloads')">
        <div class="icon-badge" style="margin:0;"><svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 3v12m-5-5 5 5 5-5M4 16v4h16v-4"/></svg></div>
        <div><div class="tile-title">${T('Данные и память')}</div><p class="subtext">${T('Ускорение загрузки')}</p></div>
      </div>
""" + anchor))
PY
