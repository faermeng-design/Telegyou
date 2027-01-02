package org.telegram.ui;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;

/** Telegram-verified calls to the server-authoritative test quest. */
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

    private static final java.util.concurrent.ThreadPoolExecutor REQUESTS =
            new java.util.concurrent.ThreadPoolExecutor(4, 4, 30, java.util.concurrent.TimeUnit.SECONDS,
                    new java.util.concurrent.ArrayBlockingQueue<>(64),
                    r -> new Thread(r, "telegyou-test-quest"));

    static {
        REQUESTS.allowCoreThreadTimeOut(true);
    }

    private static void execute(String path, String action, JSONObject params, Callback callback) {
        if (android.os.SystemClock.elapsedRealtime() < readsPausedUntil &&
                ("quest_sync".equals(action) || "server_stats".equals(action) || "admin_status".equals(action))) {
            org.telegram.messenger.AndroidUtilities.runOnUIThread(() ->
                    callback.done(null, new java.io.IOException("Service temporarily unavailable")));
            return;
        }
        final String account = TelegyouAccountSession.currentAccountId();
        Runnable requestTask = () -> {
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
        };
        try {
            REQUESTS.execute(requestTask);
        } catch (java.util.concurrent.RejectedExecutionException busy) {
            org.telegram.messenger.AndroidUtilities.runOnUIThread(() ->
                    callback.done(null, new java.io.IOException("Request queue busy")));
        }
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

    static final String API="https://br-old-surf-bgsj6xs8-telegyou.compute.c-9.eu-central-1.aws.neon.tech";

    static boolean linked(Context c,String account) {
        android.content.SharedPreferences p=TelegyouAccountSession.sessionPrefs(c,account);
        return !p.getBoolean("requires_pairing",false) && p.getLong("expires",0)>System.currentTimeMillis()
                && TelegyouSessionStore.hasSession(p);
    }

    public static synchronized String accessToken(Context c,String account) throws Exception {
        if (!linked(c,account)) throw new java.io.IOException("Pairing required");
        String token=TelegyouSessionStore.read(TelegyouAccountSession.sessionPrefs(c,account),account).access;
        if (!token.startsWith("tg1_")) throw new java.io.IOException("Invalid session");
        return token;
    }

    static JSONObject authUser(Context c,String account) throws Exception {
        accessToken(c,account);
        return new JSONObject().put("id",account);
    }

    public static void pairingStatus(Callback callback) {
        call("account_identity",(r,e)->{
            if (e==null && r!=null && TelegyouAccountSession.currentAccountId().equals(r.optString("telegram_user_id"))) {
                callback.done(r,null);
            } else callback.done(null,new java.io.IOException("Pairing required"));
        });
    }

    static long loginTimeMillis() {
        long seconds = org.telegram.tgnet.ConnectionsManager.getInstance(org.telegram.messenger.UserConfig.selectedAccount).getCurrentTime();
        return seconds > 0 ? seconds * 1000L : System.currentTimeMillis();
    }

    static String beginLogin(Context c,String account) {
        // An explicit Start gets a full lifetime. Resuming the panel keeps its existing nonce.
        if (!account.equals(TelegyouAccountSession.currentAccountId()) || !account.matches("[1-9][0-9]{0,15}")) {
            throw new IllegalStateException("No active Telegram account");
        }
        String nonce="n1_"+(loginTimeMillis()/1000L)+"_"+java.util.UUID.randomUUID().toString().replace("-","");
        TelegyouAccountSession.sessionPrefs(c,account).edit().putString("challenge",nonce).apply();
        TelegyouConnectionTrace.record(c, "pairing", "bot_open_requested");
        return "https://t.me/TelegyouServerconnectionbot?start="+nonce;
    }

    static boolean validChallenge(String nonce){
        if(nonce==null||!nonce.matches("n1_[0-9]{10}_[a-f0-9]{32}"))return false;
        long age=loginTimeMillis()-Long.parseLong(nonce.split("_")[1])*1000L;
        return age>=-10000 && age<600000L;
    }

    static void cancelLogin(Context c,String account,String challenge) {
        android.content.SharedPreferences p=TelegyouAccountSession.sessionPrefs(c,account);
        if(challenge.equals(p.getString("challenge","")))p.edit().remove("challenge").apply();
    }

    static void redeem(final String account,final String nonce,final String input,final Callback callback) {
        final Context app=ApplicationLoader.applicationContext;
        final android.content.SharedPreferences p=TelegyouAccountSession.sessionPrefs(app,account);
        if (!account.equals(TelegyouAccountSession.currentAccountId()) || !validChallenge(nonce)
                || !nonce.equals(p.getString("challenge",""))) {
            TelegyouConnectionTrace.record(app, "pairing", "challenge_invalid");
            callback.done(null, new java.io.IOException("Pairing cancelled"));
            return;
        }
        new Thread(()->{
            android.content.SharedPreferences.Editor prepared=null;
            Exception reason=null;
            try {
                String code=input.trim().toLowerCase(java.util.Locale.ROOT);
                if(!code.matches("[a-f0-9]{20}")||nonce.isEmpty())throw new java.io.IOException();
                TelegyouConnectionTrace.record(app, "pairing", "request_started");
                String body=new JSONObject().put("uid",account).put("nonce",nonce).put("code",code).toString();
                JSONObject reply=new JSONObject(read(request("/v1/login","POST",null,body)));
                if(!account.equals(reply.getString("uid"))||!reply.getBoolean("linked")
                        ||!reply.getString("access_token").matches("tg1_[a-f0-9]{64}"))throw new java.io.IOException();
                // Preparing an editor performs Android Keystore I/O. Only apply it after
                // cancellation and account checks on the main queue.
                try {
                    prepared=TelegyouSessionStore.write(p,account,reply.getString("access_token"),"neon");
                } catch (Exception storage) {
                    throw new java.io.IOException("Login failed",storage);
                }
            }catch(Exception problem){
                reason=problem;
                String result = problem instanceof LoginHttpError ? ((LoginHttpError) problem).traceReason()
                        : problem instanceof java.net.SocketTimeoutException ? "timeout"
                        : problem instanceof java.net.UnknownHostException ? "dns_failed"
                        : "request_or_storage_failed";
                TelegyouConnectionTrace.record(app, "pairing", result);
            }
            final Exception failure=reason;
            final android.content.SharedPreferences.Editor session=prepared;
            // Commit on the UI queue so cancellation and credential installation cannot race.
            org.telegram.messenger.AndroidUtilities.runOnUIThread(()->{
                if(!account.equals(TelegyouAccountSession.currentAccountId())||!nonce.equals(p.getString("challenge",""))){
                    callback.done(null,new java.io.IOException("Pairing cancelled"));return;
                }
                try {
                    if(session==null){callback.done(null,failure==null?new java.io.IOException():failure);return;}
                    session.putLong("expires",System.currentTimeMillis()+89L*86400000L).remove("challenge")
                        .remove("requires_pairing").apply();
                    TelegyouDataConsent.markPairedForAccount(app,account);
                    TelegyouConnectionTrace.record(app, "pairing", "linked");
                    TelegyouEdgeClient.invalidateAndRefreshBadges();
                    callback.done(new JSONObject().put("linked",true),null);
                }catch(Exception error){callback.done(null,new java.io.IOException("Login failed"));}
            });
        },"telegyou-link").start();
    }

    static final class LoginHttpError extends java.io.IOException {
        final int status;
        final String reason;
        LoginHttpError(int status, String reason) {
            super("Telegyou HTTP " + status);
            this.status = status;
            this.reason = reason;
        }
        String traceReason() { return "http_" + status + (reason.isEmpty() ? "" : "_" + reason); }
    }

    private static String loginErrorReason(HttpURLConnection connection) {
        // Only a small, known server error identifier may enter local diagnostics.
        try {
            InputStream stream = connection.getErrorStream();
            if (stream == null) return "";
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[512];
            int count;
            while (output.size() <= 2048 && (count = stream.read(buffer)) != -1) {
                output.write(buffer, 0, Math.min(count, 2049 - output.size()));
            }
            stream.close();
            String payload = output.toString("UTF-8");
            if (!payload.trim().startsWith("{")) {
                String contentType = connection.getContentType();
                if (contentType != null && contentType.toLowerCase(java.util.Locale.ROOT).contains("text/html")) {
                    return "html_response";
                }
                return "non_json";
            }
            String reason = new JSONObject(payload).optString("error", "");
            return reason.matches("[a-z_]{1,48}") ? reason : "";
        } catch (Exception ignored) {
            return "";
        }
    }

    private static HttpURLConnection request(String path, String method, String token, String json) throws Exception {
        boolean login = "/v1/login".equals(path);
        long started = android.os.SystemClock.elapsedRealtime();
        if (login) TelegyouConnectionTrace.record(ApplicationLoader.applicationContext, "pairing_network",
                TelegyouConnectionTrace.network(ApplicationLoader.applicationContext));
        HttpURLConnection c=(HttpURLConnection)new URL(API+path).openConnection();
        c.setRequestMethod(method);
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(12000);
        c.setReadTimeout(18000);

        if (token != null) c.setRequestProperty("Authorization", "Bearer " + token);
        if (json != null) {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            try (java.io.OutputStream out = c.getOutputStream()) { out.write(json.getBytes("UTF-8")); }
        }
        int code = c.getResponseCode();
        if (login) {
            long duration = android.os.SystemClock.elapsedRealtime() - started;
            TelegyouConnectionTrace.record(ApplicationLoader.applicationContext, "pairing_timing",
                    duration < 1000 ? "under_1s" : duration < 5000 ? "under_5s" : duration < 15000 ? "under_15s" : "over_15s");
            if (code == 403) {
                String server = c.getHeaderField("Server");
                boolean cloudflare = c.getHeaderField("CF-Ray") != null ||
                        (server != null && server.toLowerCase(java.util.Locale.ROOT).contains("cloudflare"));
                TelegyouConnectionTrace.record(ApplicationLoader.applicationContext, "pairing_edge",
                        cloudflare ? "cloudflare_header_present" : "cloudflare_header_absent");
            }
        }
        if ("/functions/v1/test-quest".equals(path) && (code == 429 || code >= 500)) {
            readsPausedUntil = android.os.SystemClock.elapsedRealtime() + 300000L
                    + java.util.concurrent.ThreadLocalRandom.current().nextInt(60000);
        }
        if ("/v1/login".equals(path) && (code < 200 || code >= 300)) {
            String reason = loginErrorReason(c);
            c.disconnect();
            throw new LoginHttpError(code, reason);
        }
        if (code < 200 || code >= 300) throw new java.io.IOException("Telegyou HTTP " + code + ": " + read(c));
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
