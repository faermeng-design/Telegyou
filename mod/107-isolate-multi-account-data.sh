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
        return context.getSharedPreferences("telegyou_banner_session_" + accountId, Context.MODE_PRIVATE);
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

# Replace the shared auth session with a Telegram-account session. The legacy session is
# copied only after the authenticated server confirms it is already linked to that same ID.
p = Path("TMessagesProj/src/main/java/org/telegram/ui/TelegyouTestQuest.java")
s = p.read_text(encoding="utf-8")
start = s.index("    private static void pairingRequest(String action, Callback callback) {")
end = s.index("    private static HttpURLConnection request(", start)
replacement = '''    private static void pairingRequest(String action, Callback callback) {
        final String accountId = TelegyouAccountSession.currentAccountId();
        new Thread(() -> {
            JSONObject result = null; Throwable error = null;
            try {
                Context c = ApplicationLoader.applicationContext;
                String token = pairingAccessToken(c, accountId);
                JSONObject body = new JSONObject().put("action", action);
                result = new JSONObject(read(request("/functions/v1/telegram-pairing", "POST", token, body.toString())));
                if ("pairing_start".equals(action) && !result.optString("bot_url", "").isEmpty()) {
                    TelegyouAccountSession.sessionPrefs(c, accountId).edit().putBoolean("pairing_pending", true).apply();
                } else if ("pairing_status".equals(action) && result.optBoolean("linked", false)) {
                    TelegyouDataConsent.markPairedForAccount(c, accountId);
                }
            } catch (Throwable t) { error = t; }
            final JSONObject answer = result; final Throwable failure = error;
            org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> callback.done(answer, failure));
        }, "telegyou-telegram-pairing").start();
    }

    private static String accessToken(Context c) throws Exception {
        return accessToken(c, TelegyouAccountSession.currentAccountId());
    }

    private static final class RetryDelayed extends java.io.IOException {
        RetryDelayed() { super("Authentication retry delayed"); }
    }

    public static synchronized String accessToken(Context c, String accountId) throws Exception {
        android.content.SharedPreferences prefs = TelegyouAccountSession.sessionPrefs(c, accountId);
        try {
            String token = resolveAccessToken(c, accountId, false);
            if (prefs.contains("auth_retry_wall"))
                prefs.edit().remove("auth_retry_wall").remove("auth_failures").apply();
            return token;
        } catch (RetryDelayed delayed) {
            throw delayed;
        } catch (java.io.IOException error) {
            if (!isRevokedSession(error) && !prefs.getBoolean("requires_pairing", false)) {
                int failures = Math.max(0, Math.min(4, prefs.getInt("auth_failures", 0)));
                long delay = Math.min(3600000L, 300000L << failures)
                        + java.util.concurrent.ThreadLocalRandom.current().nextInt(120000);
                prefs.edit().putLong("auth_retry_wall", System.currentTimeMillis() + delay)
                        .putInt("auth_failures", failures + 1).apply();
            }
            throw error;
        }
    }

    private static synchronized String resolveAccessToken(Context c, String accountId, boolean ignoreCooldown) throws Exception {
        android.content.SharedPreferences p = TelegyouAccountSession.sessionPrefs(c, accountId);
        if (p.getBoolean("requires_pairing", false)) {
            throw new java.io.IOException("refresh_token_already_used: pairing required");
        }
        TelegyouSessionStore tokens = TelegyouSessionStore.read(p, accountId);
        String access = tokens.access;
        String refresh = tokens.refresh;
        long expires = p.getLong("expires", 0);
        if (!refresh.isEmpty() && expires > System.currentTimeMillis() + 60000L && !access.isEmpty()) {
            return access;
        }
        long delay = p.getLong("auth_retry_wall", 0L) - System.currentTimeMillis();
        if (!ignoreCooldown && delay > 0 && delay <= 3720000L) {
            throw new RetryDelayed();
        }
        if (refresh.isEmpty() && access.isEmpty()) {
            try {
                if (tryRestoreLegacySession(c, accountId)) {
                    return TelegyouSessionStore.read(p, accountId).access;
                }
            } catch (java.io.IOException e) {
                if (!isRevokedSession(e)) throw e;
                // An unusable legacy token must not block a new account session.
            }
        }
        JSONObject data;
        if (!refresh.isEmpty()) {
            try {
                data = refreshSession(p, accountId, refresh);
                return data.optString("access_token", "");
            } catch (java.io.IOException e) {
                if (isRevokedSession(e)) {
                    p.edit().putBoolean("requires_pairing", true).remove("recovery_session_created").apply();
                }
                throw e;
            }
        } else {
            data = new JSONObject(read(request("/auth/v1/signup", "POST", null, "{}")));
        }
        access = data.optString("access_token", "");
        if (access.isEmpty()) throw new IllegalStateException("Не удалось создать Supabase-сессию");
        JSONObject user = data.optJSONObject("user");
        TelegyouSessionStore.write(p, accountId, access, data.optString("refresh_token", ""))
                .putLong("expires", System.currentTimeMillis() + data.optLong("expires_in", 3600) * 1000L)
                .putString("user", user == null ? p.getString("user", "{}") : user.toString()).apply();
        return access;
    }

    public static synchronized String pairingAccessToken(Context c, String accountId) throws Exception {
        android.content.SharedPreferences recovery = TelegyouAccountSession.sessionPrefs(c, accountId);
        if (recovery.getBoolean("requires_pairing", false) && recovery.getBoolean("recovery_session_created", false)) {
            TelegyouSessionStore tokens;
            try {
                tokens = TelegyouSessionStore.read(recovery, accountId);
            } catch (TelegyouSessionStore.PairingRequired invalid) {
                return createRecoverySession(recovery, accountId);
            }
            String access = tokens.access;
            String refresh = tokens.refresh;
            long expires = recovery.getLong("expires", 0);
            if (!access.isEmpty() && expires > System.currentTimeMillis() + 60000L) {
                return access;
            }
            if (!refresh.isEmpty()) {
                try {
                    JSONObject refreshed = refreshSession(recovery, accountId, refresh);
                    String nextAccess = refreshed.optString("access_token", "");
                    if (!nextAccess.isEmpty()) return nextAccess;
                } catch (java.io.IOException e) {
                    if (!isRevokedSession(e)) throw e;
                }
            }
        }
        try {
            return resolveAccessToken(c, accountId, true);
        } catch (java.io.IOException e) {
            if (!isRevokedSession(e)) throw e;
            return createRecoverySession(recovery, accountId);
        }
    }

    private static String createRecoverySession(android.content.SharedPreferences p, String accountId) throws Exception {
        JSONObject data = new JSONObject(read(request("/auth/v1/signup", "POST", null, "{}")));
        String access = data.optString("access_token", "");
        String refresh = data.optString("refresh_token", "");
        JSONObject user = data.optJSONObject("user");
        if (access.isEmpty() || refresh.isEmpty() || user == null) {
            throw new java.io.IOException("Incomplete recovery session");
        }
        TelegyouSessionStore.write(p, accountId, access, refresh)
            .putLong("expires", System.currentTimeMillis() + data.optLong("expires_in", 3600) * 1000L)
            .putString("user", user.toString())
            .putBoolean("requires_pairing", true)
            .putBoolean("recovery_session_created", true)
            .apply();
        return access;
    }

    public static JSONObject authUser(Context c, String accountId) throws Exception {
        accessToken(c, accountId);
        return new JSONObject(TelegyouAccountSession.sessionPrefs(c, accountId).getString("user", "{}"));
    }

    public static void tryRestoreLegacySession(Context c, String accountId, Callback callback) {
        new Thread(() -> {
            JSONObject result = new JSONObject();
            Throwable failure = null;
            try {
                result.put("restored", tryRestoreLegacySession(c, accountId));
            } catch (Throwable t) {
                failure = t;
            }
            JSONObject answer = result;
            Throwable error = failure;
            org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> callback.done(answer, error));
        }, "telegyou-account-restore").start();
    }

    private static synchronized boolean tryRestoreLegacySession(Context c, String accountId) throws Exception {
        android.content.SharedPreferences legacy = TelegyouAccountSession.legacySessionPrefs(c);
        if (legacy.getBoolean("invalid_refresh", false) || legacy.getBoolean("requires_pairing", false)) return false;
        TelegyouSessionStore tokens = TelegyouSessionStore.read(legacy, "legacy");
        String legacyAccess = tokens.access;
        String legacyRefresh = tokens.refresh;
        if (legacyAccess.isEmpty() && legacyRefresh.isEmpty()) return false;
        long legacyExpires = legacy.getLong("expires", 0);
        if (legacyRefresh.isEmpty()) return false;
        if (legacyExpires <= System.currentTimeMillis() + 60000L || legacyAccess.isEmpty()) {
            JSONObject refreshed;
            try {
                refreshed = refreshSession(legacy, "legacy", legacyRefresh);
            } catch (java.io.IOException e) {
                if (isRevokedSession(e)) {
                    legacy.edit().putBoolean("invalid_refresh", true).putBoolean("requires_pairing", true).apply();
                    return false;
                }
                throw e;
            }
            legacyAccess = refreshed.optString("access_token", "");
            if (legacyAccess.isEmpty()) throw new IllegalStateException("Не удалось проверить прежнюю Supabase-сессию");
        }
        JSONObject identity = new JSONObject(read(request("/functions/v1/test-quest", "POST", legacyAccess,
                new JSONObject().put("action", "account_identity").toString())));
        if (!identity.optBoolean("linked", false)
                || !accountId.equals(identity.optString("telegram_user_id", ""))) return false;
        android.content.SharedPreferences target = TelegyouAccountSession.sessionPrefs(c, accountId);
        TelegyouSessionStore.write(target, accountId, legacyAccess, TelegyouSessionStore.read(legacy, "legacy").refresh)
                .putLong("expires", legacy.getLong("expires", 0))
                .putString("user", legacy.getString("user", "{}")).apply();
        TelegyouDataConsent.markPairedForAccount(c, accountId);
        return true;
    }

    private static boolean isRevokedSession(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof TelegyouSessionStore.PairingRequired) return true;
            String m = t.getMessage();
            if (m != null && (m.contains("refresh_token_already_used")
                    || m.contains("refresh_token_not_found")
                    || (m.contains("Supabase HTTP 400:") && m.contains("Invalid Refresh Token")))) {
                return true;
            }
        }
        return false;
    }

    private static JSONObject refreshSession(android.content.SharedPreferences p, String accountId, String refresh) throws Exception {
        JSONObject data = new JSONObject(read(request("/auth/v1/token?grant_type=refresh_token", "POST", null,
                new JSONObject().put("refresh_token", refresh).toString())));
        String access = data.optString("access_token", "");
        if (access.isEmpty()) throw new IllegalStateException("Не удалось обновить Supabase-сессию");
        JSONObject user = data.optJSONObject("user");
        TelegyouSessionStore.write(p, accountId, access, data.optString("refresh_token", refresh))
                .putLong("expires", System.currentTimeMillis() + data.optLong("expires_in", 3600) * 1000L)
                .putString("user", user == null ? p.getString("user", "{}") : user.toString()).apply();
        return data;
    }

'''
s = s[:start] + replacement + s[end:]
p.write_text(to_ascii(s), encoding="ascii")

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
        return TelegyouAccountSession.sessionPrefs(c).getBoolean("requires_pairing", false);
    }

    static String pairingAccessToken(Context c) throws Exception {
        return TelegyouTestQuest.pairingAccessToken(c, TelegyouAccountSession.currentAccountId());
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
        decodingSelfVideo = false;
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
