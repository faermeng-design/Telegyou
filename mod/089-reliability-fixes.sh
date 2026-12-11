#!/bin/bash
# Telegyou 1.0.0 beta: notification, list-layout and compatibility hardening.
set -e
python3 - <<'PY'
import sys
sys.path.insert(0, "mod")
from _ascii import install
B = "TMessagesProj/src/main/java/org/telegram/"
for name, target in (("TelegyouSnow.java", "ui/"), ("TelegyouGarland.java", "ui/"),
                     ("TelegyouDesignFragment.java", "ui/"), ("TelegyouKit.java", "ui/"),
                     ("TelegyouTranslate.java", "messenger/"), ("TelegyouTimeFormat.java", "messenger/"),
                     ("TelegyouSettingsLinks.java", "ui/"), ("TelegyouGarlandEditorFragment.java", "ui/")):
    install(name, B + target)
PY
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
            // Only seed defaults when the user has never made an explicit choice.
            if (!preferences.contains("pushService")) {
                boolean legacyChoiceFound = false;
                boolean legacyChoice = true;
                for (int offset = 0; offset < UserConfig.MAX_ACCOUNT_COUNT; offset++) {
                    int account = (UserConfig.selectedAccount + offset) % UserConfig.MAX_ACCOUNT_COUNT;
                    if (!UserConfig.getInstance(account).isClientActivated()) continue;
                    SharedPreferences accountNotifications = MessagesController.getNotificationsSettings(account);
                    if (accountNotifications.contains("pushService")) {
                        legacyChoice = accountNotifications.getBoolean("pushService", true);
                        legacyChoiceFound = true;
                        break;
                    }
                }
                preferences.edit().putBoolean("pushService", legacyChoiceFound ? legacyChoice : true).apply();
            }
            boolean migrationComplete = true;
            for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
                if (!UserConfig.getInstance(account).isClientActivated()) continue;
                try {
                    SharedPreferences accountSettings = MessagesController.getMainSettings(account);
                    if (!accountSettings.contains("keepAliveService")) {
                        accountSettings.edit().putBoolean("keepAliveService", true).apply();
                    }
                } catch (Throwable t) {
                    migrationComplete = false;
                    FileLog.e(t);
                }
            }
            if (migrationComplete) {
                preferences.edit().putBoolean("telegyou_background_migrated_v1", true).apply();
            }
        }
'''
    if s.count(anchor) != 1:
        raise SystemExit("reliability: startPushService migration anchor not found")
    s = s.replace(anchor, migration, 1)
    old_start = '''                applicationContext.startService(new Intent(applicationContext, NotificationsService.class));'''
    new_start = '''                Intent serviceIntent = new Intent(applicationContext, NotificationsService.class);
                if (Build.VERSION.SDK_INT >= 26) {
                    // mod/042 installs the foreground implementation before this module.
                    applicationContext.startForegroundService(serviceIntent);
                } else {
                    applicationContext.startService(serviceIntent);
                }'''
    # Accept either pre-042 source or the foreground-service version installed by mod/042.
    if old_start in s:
        s = s.replace(old_start, new_start, 1)
    elif "startForegroundService(tgySvc)" not in s:
        raise SystemExit("reliability: NotificationsService start anchor not found")
    p.write_text(s, encoding="utf-8")
    print("background migration: applied")
else:
    print("background migration: already applied")

# NotificationsService is process-wide; its UI toggle and displayed state must share
# the global preferences consumed by ApplicationLoader and NotificationsService.
p = Path("TMessagesProj/src/main/java/org/telegram/ui/NotificationsSettingsActivity.java")
if p.exists():
    replace(str(p), '''            } else if (position == notificationsServiceRow) {
                SharedPreferences preferences = MessagesController.getNotificationsSettings(currentAccount);
                enabled = preferences.getBoolean("pushService", getMessagesController().config.keepAliveService.get());''', '''            } else if (position == notificationsServiceRow) {
                SharedPreferences preferences = MessagesController.getGlobalNotificationsSettings();
                enabled = preferences.getBoolean("pushService", getMessagesController().config.keepAliveService.get());''', "global notifications-service toggle")
    replace(str(p), 'preferences.getBoolean("pushService", getMessagesController().config.keepAliveService.get()), true, true);', 'MessagesController.getGlobalNotificationsSettings().getBoolean("pushService", getMessagesController().config.keepAliveService.get()), true, true);', "global notifications-service toggle state")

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

# Pin Android/AppCompat dialog accents to Telegyou violet so Android 12+ dynamic
# Material You colors cannot override the glass/black theme controls.
python3 - <<'PY'
from pathlib import Path
import re
root = Path("TMessagesProj/src/main/res")
styles = list(root.glob("values*/styles.xml"))
names = {"Theme.TMessages", "Theme.TMessages.Dark", "Theme.TMessages.Dialog.Alert",
         "Theme.TMessages.Dark.Dialog.Alert", "Theme.CastDialog", "TransparentDialog"}
items = {
    "android:colorAccent": "#FF9B5CFF",
    "colorAccent": "#FF9B5CFF",
    "android:colorControlActivated": "#FF9B5CFF",
    "colorControlActivated": "#FF9B5CFF",
    "android:colorControlHighlight": "#559B5CFF",
    "colorControlHighlight": "#559B5CFF",
}
for path in styles:
    text = path.read_text(encoding="utf-8")
    def update(match):
        opening, name, body, closing = match.groups()
        if name not in names:
            return match.group(0)
        nonlocal_changed[0] = True
        for attr, value in items.items():
            item = re.compile(r'(<item\s+name="' + re.escape(attr) + r'">).*?(</item>)', re.S)
            if item.search(body):
                body = item.sub(lambda m: m.group(1) + value + m.group(2), body, count=1)
            else:
                body = body.rstrip() + f'\n        <item name="{attr}">{value}</item>\n    '
        return opening + body + closing
    nonlocal_changed = [False]
    text = re.sub(r'(<style\b[^>]*\bname="([^"]+)"[^>]*>)(.*?)(</style>)', update, text, flags=re.S)
    if nonlocal_changed[0] and text != path.read_text(encoding="utf-8"):
        path.write_text(text, encoding="utf-8")
print("native dialog accents pinned to Telegyou violet")
PY

# Private settings links open the requested appearance section in this installed app.
python3 - <<'PY'
from pathlib import Path
manifest = Path("TMessagesProj/src/main/AndroidManifest.xml")
s = manifest.read_text(encoding="utf-8")
if 'android:scheme="telegyou" android:host="settings"' not in s:
    anchor = '''                <data android:scheme="tg" />
            </intent-filter>'''
    if s.count(anchor) != 1:
        raise SystemExit("reliability: cannot add settings-link intent filter")
    s = s.replace(anchor, anchor + '''
            <intent-filter>
                <action android:name="android.intent.action.VIEW" />
                <category android:name="android.intent.category.DEFAULT" />
                <category android:name="android.intent.category.BROWSABLE" />
                <data android:scheme="telegyou" android:host="settings" />
            </intent-filter>''', 1)
    manifest.write_text(s, encoding="utf-8")

launch = Path("TMessagesProj/src/main/java/org/telegram/ui/LaunchActivity.java")
s = launch.read_text(encoding="utf-8")
marker = "// telegyou:settings-links"
if marker not in s:
    anchor = "        boolean pushOpened = false;"
    if s.count(anchor) != 1:
        raise SystemExit("reliability: cannot route settings links")
    route = '''        // telegyou:settings-links
        Uri settingsUri = intent == null ? null : intent.getData();
        if (settingsUri != null && "telegyou".equalsIgnoreCase(settingsUri.getScheme()) && "settings".equalsIgnoreCase(settingsUri.getHost())) {
            String routeName = settingsUri.getPathSegments().isEmpty() ? "snow" : settingsUri.getLastPathSegment();
            org.telegram.ui.ActionBar.BaseFragment linkedPage;
            if ("open".equals(routeName)) {
                linkedPage = TelegyouSettingsLinks.open(settingsUri);
            } else {
                if (!"snow".equals(routeName) && !"garland".equals(routeName) && !"time".equals(routeName)) routeName = "snow";
                linkedPage = new TelegyouDesignFragment(routeName);
            }
            if (linkedPage != null) {
                getActionBarLayout().presentFragment(new INavigationLayout.NavigationParams(linkedPage).setNoAnimation(true));
                return true;
            }
        }
        boolean pushOpened = false;'''
    launch.write_text(s.replace(anchor, route, 1), encoding="utf-8")
PY

# Keep seconds formatting behind one persisted switch and use it for sent/read timestamps.
python3 - <<'PY'
from pathlib import Path
p = Path("TMessagesProj/src/main/java/org/telegram/messenger/LocaleController.java")
s = p.read_text(encoding="utf-8")
for method, next_method in (("public static String formatSeenDate", "public static String formatPmSeenDate"),
                            ("public static String formatPmSeenDate", "public static String formatPmEditedDate")):
    start = s.find(method)
    end = s.find(next_method, start + len(method))
    if start < 0 or end < 0:
        raise SystemExit("reliability: seen-time formatter anchors changed")
    block = s[start:end].replace("getInstance().getFormatterDay().format(new Date(date))", "TelegyouTimeFormat.format(date)")
    s = s[:start] + block + s[end:]
p.write_text(s, encoding="utf-8")
cell = Path("TMessagesProj/src/main/java/org/telegram/ui/Cells/ChatMessageCell.java")
s = cell.read_text(encoding="utf-8")
old = "return LocaleController.getInstance().getFormatterDay().format((long) (message.messageOwner.date) * 1000);"
new = "return org.telegram.messenger.TelegyouTimeFormat.format((long) message.messageOwner.date * 1000);"
if old in s:
    s = s.replace(old, new, 1)
cell.write_text(s, encoding="utf-8")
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

# Record the active and most-recent chat so custom garlands can be screen-pinned or chat-anchored.
python3 - <<'PY'
from pathlib import Path
p = Path("TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java")
s = p.read_text(encoding="utf-8")
if "telegyou:custom-garland-chat-resume" not in s:
    old = "        super.onResume();\n        checkShowBlur(false);"
    new = "        super.onResume();\n        org.telegram.ui.TelegyouGarland.setActiveChat(dialog_id); // telegyou:custom-garland-chat-resume\n        checkShowBlur(false);"
    if s.count(old) != 1: raise SystemExit("reliability: chat resume anchor changed")
    s = s.replace(old, new, 1)
if "telegyou:custom-garland-chat-pause" not in s:
    old = "        super.onPause();\n        scrolling = false;"
    new = "        super.onPause();\n        org.telegram.ui.TelegyouGarland.setActiveChat(0); // telegyou:custom-garland-chat-pause\n        scrolling = false;"
    if s.count(old) != 1: raise SystemExit("reliability: chat pause anchor changed")
    s = s.replace(old, new, 1)
p.write_text(s, encoding="utf-8")
PY

# Add a tiny settled snow cap to visible chat rows; it follows recycling/scrolling and stays non-interactive.
python3 - <<'PY'
from pathlib import Path
p = Path("TMessagesProj/src/main/java/org/telegram/ui/DialogsActivity.java")
s = p.read_text(encoding="utf-8")
anchor = "            poller.checkList( this);"
replacement = "            org.telegram.ui.TelegyouSnow.drawChatListSnow(canvas, this);\n" + anchor
if "drawChatListSnow(canvas, this)" not in s:
    if s.count(anchor) != 1:
        raise SystemExit("reliability: DialogsActivity snow overlay anchor changed")
    p.write_text(s.replace(anchor, replacement, 1), encoding="utf-8")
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
