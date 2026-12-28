package org.telegram.ui;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;

/** JWT-authenticated calls to the server-authoritative test quest. */
public final class TelegyouTestQuest {
    public interface Callback { void done(JSONObject result, Throwable error); }
    private TelegyouTestQuest() {}

    public static void call(String action, Callback callback) {
        call(action, null, callback);
    }

    public static void call(String action, JSONObject params, Callback callback) {
        execute("/functions/v1/test-quest", action, params, callback);
    }

    static void appearance(JSONObject params, Callback callback) {
        execute("/rest/v1/rpc/appearance_control", null, params, callback);
    }

    // A service outage affects all accounts. Never suppress events, pairing or edits.
    private static volatile long readsPausedUntil;

    private static void execute(String path, String action, JSONObject params, Callback callback) {
        if (android.os.SystemClock.elapsedRealtime() < readsPausedUntil &&
                ("quest_sync".equals(action) || "server_stats".equals(action) || "admin_status".equals(action))) {
            org.telegram.messenger.AndroidUtilities.runOnUIThread(() ->
                    callback.done(null, new java.io.IOException("Service temporarily unavailable")));
            return;
        }
        final String account = TelegyouAccountSession.currentAccountId();
        new Thread(() -> {
            JSONObject result = null;
            Throwable error = null;
            try {
                Context c = ApplicationLoader.applicationContext;
                String token = accessToken(c, account);
                JSONObject body = params == null ? new JSONObject() : new JSONObject(params.toString());
                if (action != null) body.put("action", action);
                String response = read(request(path, "POST", token, body.toString()));
                result = new JSONObject(response);
            } catch (Throwable t) { error = t; }
            final JSONObject answer = result;
            final Throwable failure = error;
            org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
                if (account.equals(TelegyouAccountSession.currentAccountId())) callback.done(answer, failure);
                else callback.done(null, new IllegalStateException("Account changed"));
            });
        }, "telegyou-test-quest").start();
    }

    public static void profileBadge(long telegramUserId, Callback callback) {
        try {
            if (telegramUserId <= 0) {
                callback.done(new JSONObject().put("badge", JSONObject.NULL), null);
                return;
            }
            call("profile_badge", new JSONObject().put("telegram_user_id", telegramUserId), callback);
        } catch (Throwable t) { callback.done(null, t); }
    }

    public static void startTelegramPairing(Callback callback) { pairingRequest("pairing_start", callback); }
    public static void pairingStatus(Callback callback) { pairingRequest("pairing_status", callback); }
    private static void pairingRequest(String action, Callback callback) {
        new Thread(() -> {
            JSONObject result = null; Throwable error = null;
            try {
                Context c = ApplicationLoader.applicationContext;
                String token = TelegyouBannerFragment.pairingAccessToken(c);
                JSONObject body = new JSONObject().put("action", action);
                result = new JSONObject(read(request("/functions/v1/telegram-pairing", "POST", token, body.toString())));
            } catch (Throwable t) { error = t; }
            final JSONObject answer = result; final Throwable failure = error;
            org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> callback.done(answer, failure));
        }, "telegyou-telegram-pairing").start();
    }

    private static String accessToken(Context c) throws Exception {
        return TelegyouBannerFragment.anonymousAccessToken(c);
    }

    private static HttpURLConnection request(String path, String method, String token, String json) throws Exception {
        String base = TelegyouBannerConfig.PROJECT_URL.trim().replaceAll("/+$", "");
        if (!base.startsWith("https://") || TelegyouBannerConfig.PUBLISHABLE_KEY.isEmpty())
            throw new IllegalStateException("Supabase не настроен");
        HttpURLConnection c = (HttpURLConnection) new URL(base + path).openConnection();
        c.setRequestMethod(method);
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(12000);
        c.setReadTimeout(18000);
        c.setRequestProperty("apikey", TelegyouBannerConfig.PUBLISHABLE_KEY);
        if (token != null) c.setRequestProperty("Authorization", "Bearer " + token);
        if (json != null) {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            try (java.io.OutputStream out = c.getOutputStream()) { out.write(json.getBytes("UTF-8")); }
        }
        int code = c.getResponseCode();
        if ("/functions/v1/test-quest".equals(path) && (code == 429 || code >= 500)) {
            readsPausedUntil = android.os.SystemClock.elapsedRealtime() + 300000L
                    + java.util.concurrent.ThreadLocalRandom.current().nextInt(60000);
        }
        if (code < 200 || code >= 300) throw new java.io.IOException("Supabase HTTP " + code + ": " + read(c));
        return c;
    }

    private static String read(HttpURLConnection c) throws Exception {
        InputStream in;
        try { in = c.getInputStream(); }
        catch (java.io.IOException e) { in = c.getErrorStream(); if (in == null) throw e; }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) { out.write(buf, 0, n); if (out.size() > 65536) throw new java.io.IOException("Response too large"); }
        in.close(); c.disconnect();
        return out.toString("UTF-8");
    }
}
