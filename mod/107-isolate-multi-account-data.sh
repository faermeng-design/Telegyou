#!/bin/bash
set -e
python3 - <<'PY'
from pathlib import Path
import sys
sys.path.insert(0, "mod")
from _ascii import install, to_ascii

# One local Supabase session per Telegram account on the same device.
# Recovery build: verify revoked-token handling and explicit re-pairing.
helper = r"""package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;

public final class TelegyouAccountSession {
    private TelegyouAccountSession() {}

    public static String accountId(int account) {
        try {
            long id = org.telegram.messenger.UserConfig.getInstance(account).getClientUserId();
            if (id > 0) return Long.toString(id);
        } catch (Throwable ignored) {}
        return "slot_" + account;
    }

    public static String currentAccountId() {
        return accountId(org.telegram.messenger.UserConfig.selectedAccount);
    }

    public static SharedPreferences sessionPrefs(Context context, String accountId) {
        return context.getSharedPreferences("telegyou_neon_session_" + accountId, Context.MODE_PRIVATE);
    }

    public static SharedPreferences sessionPrefs(Context context) {
        return sessionPrefs(context, currentAccountId());
    }

    public static SharedPreferences legacySessionPrefs(Context context) {
        return context.getSharedPreferences("telegyou_banner_session", Context.MODE_PRIVATE);
    }
}
"""
Path("mod/java/TelegyouAccountSession.java").write_text(helper, encoding="utf-8")
install("TelegyouSessionStore.java", "TMessagesProj/src/main/java/org/telegram/ui/")
install("TelegyouAccountSession.java", "TMessagesProj/src/main/java/org/telegram/ui/")

# Consent and prompt state are private to each Telegram login.
p = Path("TMessagesProj/src/main/java/org/telegram/ui/TelegyouDataConsent.java")
s = p.read_text(encoding="utf-8")
old = '    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }'
new = '''    private static boolean pendingCheckInFlight;
    private static long lastPendingCheckElapsed;
    private static SharedPreferences prefs(Context c) { return prefsForAccount(c, TelegyouAccountSession.currentAccountId()); }
    private static SharedPreferences prefsForAccount(Context c, String accountId) {
        return c.getSharedPreferences(PREFS + "_" + accountId, Context.MODE_PRIVATE);
    }
    public static void markPairedForAccount(Context c, String accountId) {
        prefsForAccount(c, accountId).edit().putBoolean("paired", true).putBoolean("consent", true).putBoolean("prompt_seen", true).apply();
        TelegyouAccountSession.sessionPrefs(c, accountId).edit()
                .remove("requires_pairing")
                .remove("recovery_session_created")
                .remove("pairing_pending")
                .apply();
    }
    public static void maybeConfirmPendingPairing(Context c, Runnable onPaired) {
        if (c == null) return;
        final Context app = c.getApplicationContext() != null ? c.getApplicationContext() : c;
        if (!TelegyouAccountSession.sessionPrefs(app).getBoolean("pairing_pending", false)) return;
        long now = android.os.SystemClock.elapsedRealtime();
        if (pendingCheckInFlight || now - lastPendingCheckElapsed < 3000L) return;
        pendingCheckInFlight = true;
        lastPendingCheckElapsed = now;
        TelegyouTestQuest.pairingStatus((result, error) -> {
            pendingCheckInFlight = false;
            if (error == null && result != null && result.optBoolean("linked", false)) {
                try { org.telegram.messenger.BadgeManager.forceRefresh(); } catch (Throwable ignored) {}
                try { org.telegram.messenger.TelegyouQuests.refreshAsync(null); } catch (Throwable ignored) {}
                if (onPaired != null) onPaired.run();
            }
        });
    }'''
if "prefsForAccount(Context c, String accountId)" not in s:
    if s.count(old) != 1: raise SystemExit("consent preferences anchor missing")
    s = s.replace(old, new, 1)
s = s.replace(
    'prefs(c).edit().putBoolean("paired", true).apply();',
    'markPairedForAccount(c, TelegyouAccountSession.currentAccountId());'
)
first_run_old = '            Activity activity = LaunchActivity.instance;\n            if (activity == null || activity.isFinishing()'
first_run_new = '''            Activity activity = LaunchActivity.instance;
            if (activity != null) maybeConfirmPendingPairing(activity, null);
            if (activity != null && TelegyouAccountSession.sessionPrefs(activity).getBoolean("pairing_pending", false)) return;
            if (activity == null || activity.isFinishing()'''
if "maybeConfirmPendingPairing(activity, null);" not in s:
    if s.count(first_run_old) != 1: raise SystemExit("first-run pending pairing anchor missing")
    s = s.replace(first_run_old, first_run_new, 1)
gate_old = '        list.addView(check, TelegyouUi.matchWrap());\n    }'
gate_new = '        list.addView(check, TelegyouUi.matchWrap());\n        maybeConfirmPendingPairing(c, onPaired);\n    }'
if "maybeConfirmPendingPairing(c, onPaired);" not in s:
    if s.count(gate_old) != 1: raise SystemExit("consent gate pending pairing anchor missing")
    s = s.replace(gate_old, gate_new, 1)
p.write_text(to_ascii(s), encoding="ascii")

# Auto-confirm pending Telegram bot pairing when returning to Telegyou settings.
p_settings = Path("TMessagesProj/src/main/java/org/telegram/ui/TelegyouSettingsFragment.java")
if p_settings.exists():
    ss = p_settings.read_text(encoding="utf-8")
    stats_anchor = '        TelegyouTestQuest.call("server_stats", (result, error) -> {'
    if stats_anchor in ss and "maybeConfirmPendingPairing" not in ss:
        ss = ss.replace(
            stats_anchor,
            '        TelegyouDataConsent.maybeConfirmPendingPairing(c, () -> { if (fragmentView != null) rebuild(); });\n' + stats_anchor,
            1
        )
        p_settings.write_text(to_ascii(ss), encoding="ascii")

p_web = Path("TMessagesProj/src/main/java/org/telegram/ui/TelegyouWebFragment.java")
if p_web.exists():
    ws = p_web.read_text(encoding="utf-8")
    web_stats_anchor = '        public void refreshServerStats() { // telegyou:live-server-stats\n'
    if web_stats_anchor in ws and "maybeConfirmPendingPairing" not in ws:
        ws = ws.replace(
            web_stats_anchor,
            web_stats_anchor + '            org.telegram.ui.TelegyouDataConsent.maybeConfirmPendingPairing(org.telegram.messenger.ApplicationLoader.applicationContext, () -> refreshServerStats());\n',
            1
        )
    web_resume_anchor = '            web.evaluateJavascript("refreshFromNative()", null);\n'
    if web_resume_anchor in ws and 'new Bridge().refreshServerStats();\n        }\n    }' not in ws:
        ws = ws.replace(
            web_resume_anchor,
            web_resume_anchor + '            new Bridge().refreshServerStats();\n',
            1
        )
    p_web.write_text(to_ascii(ws), encoding="ascii")

# Neon sessions are kept separately from the old Supabase sessions.
install("TelegyouTestQuest.java", "TMessagesProj/src/main/java/org/telegram/ui/")

# Banner metadata and bytes use the same account-scoped session as quest and inventory calls.
p = Path("TMessagesProj/src/main/java/org/telegram/ui/TelegyouBannerFragment.java")
s = p.read_text(encoding="utf-8")
for marker in (
    "    private static long authRetryAfter;",
    "    static boolean requiresPairing(Context c) {",
    "    static synchronized String authUser(Context c) throws Exception {",
    "    static String authUser(Context c) throws Exception {",
):
    if marker in s:
        start = s.index(marker)
        break
else:
    raise SystemExit("banner auth section start missing")
end = s.index("    private static void requireConfigured()", start)
s = s[:start] + '''    static String authUser(Context c) throws Exception {
        return authUser(c, TelegyouAccountSession.currentAccountId());
    }

    static String authUser(Context c, String accountId) throws Exception {
        return TelegyouTestQuest.authUser(c, accountId).toString();
    }

    static boolean requiresPairing(Context c) {
        return !TelegyouTestQuest.linked(c, TelegyouAccountSession.currentAccountId());
    }

    static String pairingAccessToken(Context c) throws Exception {
        return TelegyouTestQuest.accessToken(c, TelegyouAccountSession.currentAccountId());
    }

    static String anonymousAccessToken(Context c) throws Exception {
        return anonymousAccessToken(c, TelegyouAccountSession.currentAccountId());
    }

    static String anonymousAccessToken(Context c, String accountId) throws Exception {
        return TelegyouTestQuest.accessToken(c, accountId);
    }

''' + s[end:]
# Capture upload account before background work so switching tabs cannot change the destination profile.
anchor = '    private void upload(Uri uri) {\n'
repl = '    private void upload(Uri uri) {\n        final String accountId = TelegyouAccountSession.accountId(currentAccount);\n'
if anchor not in s: raise SystemExit("banner upload method anchor missing")
s = s.replace(anchor, repl, 1)
s = s.replace("String token = anonymousAccessToken(context);", "String token = anonymousAccessToken(context, accountId);", 1)
s = s.replace('new JSONObject(authUser(context)).optString("id")', 'new JSONObject(authUser(context, accountId)).optString("id")', 1)
p.write_text(to_ascii(s), encoding="ascii")

# Inventory requests stay bound to the fragment's Telegram account, even during a switch.
p = Path("TMessagesProj/src/main/java/org/telegram/ui/TelegyouInventoryFragment.java")
s = p.read_text(encoding="utf-8")
for method, next_method in [("    private void load() {", "    private void addBadge("), ("    private void equip(long badgeId, boolean currentlyEquipped) {", "    @Override\n    public void onFragmentDestroy()")]:
    a = s.index(method)
    b = s.index(next_method, a)
    seg = s[a:b]
    if "final String accountId = TelegyouAccountSession.accountId(currentAccount);" not in seg:
        seg = seg.replace("\n        new Thread(() -> {", "\n        final String accountId = TelegyouAccountSession.accountId(currentAccount);\n        new Thread(() -> {", 1)
    seg = seg.replace("TelegyouBannerFragment.anonymousAccessToken(context)", "TelegyouBannerFragment.anonymousAccessToken(context, accountId)")
    seg = seg.replace("TelegyouBannerFragment.authUser(context)", "TelegyouBannerFragment.authUser(context, accountId)")
    s = s[:a] + seg + s[b:]
p.write_text(s, encoding="utf-8")

# Local quest progress and unread notification state are separated by Telegram account.
p = Path("TMessagesProj/src/main/java/org/telegram/messenger/TelegyouQuests.java")
s = p.read_text(encoding="utf-8")
old = 'return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);'
new = 'return ApplicationLoader.applicationContext.getSharedPreferences(PREFS + "_" + org.telegram.ui.TelegyouAccountSession.currentAccountId(), Context.MODE_PRIVATE);'
if "TelegyouAccountSession.currentAccountId()" not in s:
    if s.count(old) != 1: raise SystemExit("quest preferences anchor missing")
    s = s.replace(old, new, 1)
p.write_text(s, encoding="utf-8")# Keep profile banner files and decode state private to each Telegram account.
p = Path("TMessagesProj/src/main/java/org/telegram/messenger/TelegyouProfileBanner.java")
if p.exists():
    s = p.read_text(encoding="utf-8")
    if "telegyou:banner-per-telegram-account" not in s:
        old_file = 'return new File(ApplicationLoader.applicationContext.getFilesDir(), "telegyou_banner.jpg");'
        old_video = 'return new File(ApplicationLoader.applicationContext.getFilesDir(), "telegyou_banner.mp4");'
        if s.count(old_file) != 1 or s.count(old_video) != 1:
            raise SystemExit("profile banner file path anchors missing")
        helper = """    private static long currentUserId() {
        try { return org.telegram.messenger.UserConfig.getInstance(org.telegram.messenger.UserConfig.selectedAccount).getClientUserId(); }
        catch (Throwable ignored) { return 0; }
    }

    public static synchronized void accountChanged() { // telegyou:banner-per-telegram-account
        cache = null;
        loaded = false;
        hasVideoCache = null;
        resetVideoDecode();
    }

"""
        anchor = "    private static File file() {"
        if s.count(anchor) != 1: raise SystemExit("profile banner file method missing")
        s = s.replace(anchor, helper + anchor, 1)
        s = s.replace(old_file, 'return new File(ApplicationLoader.applicationContext.getFilesDir(), "telegyou_banner_" + currentUserId() + ".jpg");', 1)
        s = s.replace(old_video, 'return new File(ApplicationLoader.applicationContext.getFilesDir(), "telegyou_banner_" + currentUserId() + ".mp4");', 1)
        s = s.replace("TelegyouBannerVideo.invalidate(TelegyouBannerVideo.SELF_KEY);", "TelegyouBannerVideo.invalidate(currentUserId());")
        s = s.replace("TelegyouBannerVideo.get(TelegyouBannerVideo.SELF_KEY)", "TelegyouBannerVideo.get(currentUserId())")
        s = s.replace("TelegyouBannerVideo.put(TelegyouBannerVideo.SELF_KEY, a)", "TelegyouBannerVideo.put(currentUserId(), a)")
        p.write_text(s, encoding="utf-8")

# Re-check consent immediately after switching Telegram accounts.
p = Path("TMessagesProj/src/main/java/org/telegram/ui/LaunchActivity.java")
if p.exists():
    s = p.read_text(encoding="utf-8")
    old = """        switchingAccount = false;
    }

    private void switchToAvailableAccountOrLogout() {"""
    new = """        switchingAccount = false;
        org.telegram.ui.TelegyouDataConsent.maybeShowFirstRun();
        org.telegram.messenger.TelegyouProfileBanner.accountChanged();
    }

    private void switchToAvailableAccountOrLogout() {"""
    if "TelegyouDataConsent.maybeShowFirstRun();" not in s:
        if s.count(old) != 1 and 'checkSimBindRoot();\n        showSimBindSuggest();' in s:
            old = '        switchingAccount = false;\n        checkSimBindRoot();\n        showSimBindSuggest();'
            new = '''        switchingAccount = false;
        org.telegram.ui.TelegyouDataConsent.maybeShowFirstRun();
        org.telegram.messenger.TelegyouProfileBanner.accountChanged();
        checkSimBindRoot();
        showSimBindSuggest();'''
        if s.count(old) != 1: raise SystemExit("account switch completion anchor missing")
        s = s.replace(old, new, 1)
        p.write_text(s, encoding="utf-8")

# Capture the profile owner before decoding video so an in-flight decode cannot cross accounts.
p = Path("TMessagesProj/src/main/java/org/telegram/messenger/TelegyouProfileBanner.java")
if p.exists():
    s = p.read_text(encoding="utf-8")
    if "final long userId = currentUserId();" not in s:
        old = "        final File f = videoFile();"
        if s.count(old) == 1:
            s = s.replace(old, "        final long userId = currentUserId();\n" + old, 1)
    s = s.replace("TelegyouBannerVideo.put(currentUserId(), a)", "TelegyouBannerVideo.put(userId, a)")
    p.write_text(s, encoding="utf-8")

# If an existing account has only a published server copy, keep showing it after local files become account-scoped.
p = Path("TMessagesProj/src/main/java/org/telegram/messenger/TelegyouBannerNet.java")
if p.exists():
    s = p.read_text(encoding="utf-8")
    old = """        if (self) {
            TelegyouProfileBanner.draw(view, canvas, width, height, fade);
            return;
        }"""
    new = """        if (self) {
            if (TelegyouProfileBanner.get() != null) {
                TelegyouProfileBanner.draw(view, canvas, width, height, fade);
                return;
            }
        } // telegyou:self-banner-server-fallback"""
    if "telegyou:self-banner-server-fallback" not in s and "telegyou:server-banner-first-for-self" not in s:
        if s.count(old) != 1: raise SystemExit("self banner draw anchor missing")
        s = s.replace(old, new, 1)
        p.write_text(s, encoding="utf-8")


PY
