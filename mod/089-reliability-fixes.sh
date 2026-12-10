#!/bin/bash
# Telegyou 1.0.0 beta: notification, list-layout and compatibility hardening.
set -e
python3 - <<'PY'
from pathlib import Path
import re

def replace(path, old, new, label, count=1):
    p = Path(path)
    s = p.read_text(encoding="utf-8")
    if new in s:
        print(label + ": already applied")
        return
    if s.count(old) != count:
        print(label + ": skipped; Telegram source anchor changed")
        return
    p.write_text(s.replace(old, new, count), encoding="utf-8")
    print(label + ": applied")

# Upgrade migration: turn on Telegram's native background connection and the foreground
# service for existing installs exactly once; preserve later user choices.
p = Path("TMessagesProj/src/main/java/org/telegram/messenger/ApplicationLoader.java")
s = p.read_text(encoding="utf-8")
marker = "// telegyou:background-default-migration-v1"
if marker not in s:
    anchor = '''    public static void startPushService() {
        SharedPreferences preferences = MessagesController.getGlobalNotificationsSettings();
'''
    migration = '''    public static void startPushService() {
        SharedPreferences preferences = MessagesController.getGlobalNotificationsSettings();
        // telegyou:background-default-migration-v1
        if (!preferences.getBoolean("telegyou_background_migrated_v1", false)) {
            preferences.edit().putBoolean("pushService", true).apply();
            for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
                if (!UserConfig.isClientActivated(account)) continue;
                try {
                    MessagesController.getMainSettings(account).edit().putBoolean("keepAliveService", true).apply();
                    ConnectionsManager.getInstance(account).setPushConnectionEnabled(true);
                } catch (Throwable t) {
                    FileLog.e(t);
                }
            }
            preferences.edit().putBoolean("telegyou_background_migrated_v1", true).apply();
        }
'''
    if s.count(anchor) != 1:
        raise SystemExit("reliability: startPushService migration anchor not found")
    s = s.replace(anchor, migration, 1)
    s = s.replace('''                applicationContext.startService(new Intent(applicationContext, NotificationsService.class));''', '''                Intent serviceIntent = new Intent(applicationContext, NotificationsService.class);
                if (Build.VERSION.SDK_INT >= 26) {
                    applicationContext.startForegroundService(serviceIntent);
                } else {
                    applicationContext.startService(serviceIntent);
                }''', 1)
    p.write_text(s, encoding="utf-8")
    print("background migration: applied")
else:
    print("background migration: already applied")

# New installations get Telegram's persistent background connection by default.
replace("TMessagesProj/src/main/java/org/telegram/messenger/AppGlobalConfig.java",
        'ConfigBoolean.builder().name("keep_alive_service").storageKey("keepAliveService").build(registry)',
        'ConfigBoolean.builder().name("keep_alive_service").storageKey("keepAliveService").defaultValue(true).build(registry)',
        "keep-alive default")

# Archive events should notify unless the user explicitly switches them off.
p = Path("TMessagesProj/src/main/java/org/telegram/messenger/TelegyouDeletedArchive.java")
if p.exists():
    replace(str(p), 'getBoolean("archive_event_notifications", false)',
            'getBoolean("archive_event_notifications", true)', "archive notifications default")
else:
    print("archive notifications: source installed by module later; patched by mod source")

# The edit-history action remains available for Telegram messages that carry an edit date,
# even when local history could not be reconstructed from a previous message object.
p = Path("TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java")
if p.exists():
    old = 'selectedObject != null && !options.contains(9001) && org.telegram.messenger.EditHistory.has(selectedObject.getDialogId(), selectedObject.getId())'
    new = 'selectedObject != null && selectedObject.messageOwner != null && !options.contains(9001) && (org.telegram.messenger.EditHistory.has(selectedObject.getDialogId(), selectedObject.getId()) || selectedObject.messageOwner.edit_date != 0)'
    replace(str(p), old, new, "edited-message menu availability")
else:
    print("edit history: ChatActivity source not installed by module order")

# Shared glass lists (including ChatEditActivity and DebugSettingsActivity) get a real
# navigation-safe tail when Android reports no bottom inset, and a small thumb clearance otherwise.
p = Path("TMessagesProj/src/main/java/org/telegram/ui/ActionBar/BaseFragment.java")
if p.exists():
    old = 'BaseFragmentSimpleGlass.setListViewParams(listViewForSimpleGlass, getSimpleGlassTopInset(), mSystemInsets.bottom, ActionBar.getCurrentActionBarHeight(), 0);'
    new = 'BaseFragmentSimpleGlass.setListViewParams(listViewForSimpleGlass, getSimpleGlassTopInset(), mSystemInsets.bottom, ActionBar.getCurrentActionBarHeight(), mSystemInsets.bottom > 0 ? AndroidUtilities.dp(16) : AndroidUtilities.navigationBarHeight + AndroidUtilities.dp(16));'
    if new in p.read_text(encoding="utf-8"):
        print("glass list navigation clearance: already applied")
    else:
        replace(str(p), old, new, "glass list navigation clearance", count=2)

# TelegyouPage: safe scroll tail and avoid clipping content at system/navigation insets.
p = Path("TMessagesProj/src/main/java/org/telegram/ui/TelegyouPage.java")
if p.exists():
    replace(str(p), '''        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);''', '''        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setClipToPadding(false);
        scroll.setFillViewport(false);''', "page scroll clipping")
    replace(str(p), 'list.setPadding(0, top, 0, TelegyouUi.dp(56));',
            'list.setPadding(0, top, 0, TelegyouUi.dp(112));', "page navigation clearance")
else:
    print("page scroll: source not installed by module order")

# Avoid suppressing all snow on battery-saver devices; lower the refresh rate there instead.
p = Path("TMessagesProj/src/main/java/org/telegram/ui/TelegyouSnow.java")
if p.exists():
    replace(str(p), 'private static final long FRAME = 33;', 'private static final long FRAME = 48;', "snow frame budget")
    replace(str(p), '''        if (!isOn() || isPowerSave(getContext())) {
            last = 0;
            postInvalidateDelayed(1000);
            return;
        }''', '''        if (!isOn()) {
            last = 0;
            postInvalidateDelayed(1000);
            return;
        }''', "snow on battery saver")
    replace(str(p), '''        postInvalidateDelayed(FRAME);
    }

    @Override
    protected void onWindowVisibilityChanged''', '''        postInvalidateDelayed(isPowerSave(getContext()) ? 120 : FRAME);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        last = 0;
        postInvalidateOnAnimation();
    }

    @Override
    protected void onWindowVisibilityChanged''', "snow first frame")
else:
    print("snow overlay: source not installed by module order")

# Voice notes continue at a reduced volume on short, transient audio-focus interruptions.
p = Path("TMessagesProj/src/main/java/org/telegram/messenger/MediaController.java")
s = p.read_text(encoding="utf-8")
old = '''                if (isPlayingMessage(getPlayingMessageObject()) && !isMessagePaused()) {
                    pauseMessage(playingMessageObject);
                    resumeAudioOnFocusGain = true;
                }'''
new = '''                MessageObject focusedMessage = getPlayingMessageObject();
                boolean voiceNote = focusedMessage != null && focusedMessage.isVoice() && !focusedMessage.isRoundVideo();
                if (!voiceNote && isPlayingMessage(focusedMessage) && !isMessagePaused()) {
                    pauseMessage(focusedMessage);
                    resumeAudioOnFocusGain = true;
                }'''
replace(str(p), old, new, "transient voice focus")

# Banner photo packing must cap even small/high-detail images and release temporary bitmaps.
p = Path("TMessagesProj/src/main/java/org/telegram/messenger/TelegyouBannerNet.java")
if p.exists():
    old = '''        int width = Math.min(1280, b.getWidth());
        int quality = 85;
        while (true) {
            int height = Math.max(1, Math.round(b.getHeight() * (width / (float) b.getWidth())));
            Bitmap s = Bitmap.createScaledBitmap(b, width, height, true);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            s.compress(Bitmap.CompressFormat.JPEG, quality, out);
            if (out.size() <= MAX_UPLOAD || width <= 320) {
                return out.toByteArray();
            }
            width = width * 4 / 5;
            quality = Math.max(60, quality - 5);
        }'''
    new = '''        int width = Math.min(1280, b.getWidth());
        int quality = 84;
        while (true) {
            int height = Math.max(1, Math.round(b.getHeight() * (width / (float) b.getWidth())));
            Bitmap scaled = (width == b.getWidth() && height == b.getHeight()) ? b : Bitmap.createScaledBitmap(b, width, height, true);
            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(MAX_UPLOAD, Math.max(4096, width * height / 2)));
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out);
            byte[] result = out.toByteArray();
            if (scaled != b && !scaled.isRecycled()) scaled.recycle();
            if (result.length <= MAX_UPLOAD) return result;
            if (quality > 48) {
                quality -= 8;
            } else if (width > 256) {
                width = Math.max(256, width * 4 / 5);
                quality = 76;
            } else {
                throw new IllegalStateException("banner cannot be compressed under upload limit");
            }
        }'''
    replace(str(p), old, new, "banner image size/memory")
    replace(str(p), 'private static final HashSet<Long> LOADING = new HashSet<>();',
            'private static final java.util.Set<Long> LOADING = java.util.Collections.synchronizedSet(new HashSet<Long>());', "banner fetch de-duplication")
    replace(str(p), 'private static final HashSet<Long> VIDEO_LOADING = new HashSet<>();',
            'private static final java.util.Set<Long> VIDEO_LOADING = java.util.Collections.synchronizedSet(new HashSet<Long>());', "banner video fetch de-duplication")
else:
    print("banner network: source not installed by module order")
PY

# Keep snow and garland controls only in the native Appearance page, not the legacy web page.
python3 - <<'PY'
from pathlib import Path
p = Path("mod/068-mod-settings-page.sh")
s = p.read_text(encoding="utf-8")
# Remove only the legacy web appearance insertion; the native Appearance page is canonical.
start = s.find("# выключатели снега и гирлянды")
end = s.find("# кнопка назад на остальных вкладках", start)
if start >= 0 and end > start:
    s = s[:start] + "# Snow and garland are controlled only from the native Appearance page.\n\n" + s[end:]
elif 'onclick="toggleSnow()"' in s or 'onclick="toggleGarland()"' in s:
    raise SystemExit("reliability: legacy web appearance block could not be located")
p.write_text(s, encoding="utf-8")
print("legacy web duplicate controls removed")
PY

# The input snow was hidden whenever Telegram skipped drawing its optional blur background.
python3 - <<'PY'
from pathlib import Path
p = Path("mod/066-snow-and-proxy.sh")
s = p.read_text(encoding="utf-8")
s = s.replace('''        if (drawInputBackground && blurredBackgroundDrawable != null) {''', '''        if (blurredBackgroundDrawable != null) {''', 1)
p.write_text(s, encoding="utf-8")
print("input snow draw guard relaxed")
PY
