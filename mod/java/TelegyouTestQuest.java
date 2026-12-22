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
        new Thread(() -> {
            JSONObject result = null;
            Throwable error = null;
            try {
                Context c = ApplicationLoader.applicationContext;
                String token = accessToken(c);
                JSONObject body = params == null ? new JSONObject() : new JSONObject(params.toString());
                body.put("action", action);
                String response = read(request("/functions/v1/test-quest", "POST", token, body.toString()));
                result = new JSONObject(response);
            } catch (Throwable t) { error = t; }
            final JSONObject answer = result;
            final Throwable failure = error;
            org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> callback.done(answer, failure));
        }, "telegyou-test-quest").start();
    }

    public static void profileBadge(long telegramUserId, Callback callback) {
        try {
            if (!TelegyouDataConsent.isPaired(ApplicationLoader.applicationContext)) {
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
                String token = accessToken(c);
                JSONObject body = new JSONObject().put("action", action);
                result = new JSONObject(read(request("/functions/v1/telegram-pairing", "POST", token, body.toString())));
            } catch (Throwable t) { error = t; }
            final JSONObject answer = result; final Throwable failure = error;
            org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> callback.done(answer, failure));
        }, "telegyou-telegram-pairing").start();
    }

    private static String accessToken(Context c) throws Exception {
        android.content.SharedPreferences p = c.getSharedPreferences("telegyou_banner_session", Context.MODE_PRIVATE);
        String access = p.getString("access", "");
        String refresh = p.getString("refresh", "");
        long expires = p.getLong("expires", 0);
        JSONObject data;
        if (!refresh.isEmpty() && expires > System.currentTimeMillis() + 60000 && !access.isEmpty()) return access;
        if (!refresh.isEmpty()) {
            try {
                data = new JSONObject(read(request("/auth/v1/token?grant_type=refresh_token", "POST", null,
                        new JSONObject().put("refresh_token", refresh).toString())));
            } catch (Throwable expired) {
                throw new IllegalStateException("Не удалось восстановить прежнюю Supabase-сессию. Данные аккаунта сохранены; повтори попытку позже.", expired);
            }
        } else {
            data = new JSONObject(read(request("/auth/v1/signup", "POST", null, "{}")));
        }
        access = data.optString("access_token", "");
        if (access.isEmpty()) throw new IllegalStateException("Не удалось создать Supabase-сессию");
        p.edit().putString("access", access).putString("refresh", data.optString("refresh_token", ""))
                .putLong("expires", System.currentTimeMillis() + data.optLong("expires_in", 3600) * 1000L)
                .putString("user", data.optJSONObject("user") == null ? "{}" : data.optJSONObject("user").toString()).apply();
        return access;
    }

    private static HttpURLConnection request(String path, String method, String token, String json) throws Exception {
        String base = TelegyouBannerConfig.PROJECT_URL.trim().replaceAll("/+$", "");
        if (!base.startsWith("https://") || TelegyouBannerConfig.PUBLISHABLE_KEY.isEmpty())
            throw new IllegalStateException("Supabase не настроен");
        HttpURLConnection c = (HttpURLConnection) new URL(base + path).openConnection();
        c.setRequestMethod(method);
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
