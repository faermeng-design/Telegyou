package org.telegram.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

/** Community banner gallery backed by Supabase Storage and RLS-protected metadata. */
public final class TelegyouBannerFragment extends BaseFragment {
    private static final int PICK_IMAGE = 7314;
    private static final int MAX_BYTES = 3 * 1024 * 1024;
    private LinearLayout content;
    private TextView status;
    private boolean destroyed;

    @Override
    public View createView(Context context) {
        actionBar.setTitle("Баннеры сообщества");
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(18), AndroidUtilities.dp(16), AndroidUtilities.dp(28));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        TextView intro = text(context, "Общие баннеры Telegyou\nВыбери изображение, чтобы предложить его всем пользователям мода.", 15, Theme.key_windowBackgroundWhiteBlackText);
        intro.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(16));
        content.addView(intro, matchWrap());
        TextView upload = text(context, "＋  Предложить баннер", 16, Theme.key_featuredStickers_buttonText);
        upload.setGravity(Gravity.CENTER);
        upload.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(20), Theme.getColor(Theme.key_featuredStickers_addButton))); 
        upload.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(16));
        upload.setOnClickListener(v -> pickImage());
        content.addView(upload, matchWrap());
        status = text(context, "Загружаю общие баннеры…", 14, Theme.key_windowBackgroundWhiteGrayText);
        status.setPadding(AndroidUtilities.dp(4), AndroidUtilities.dp(14), AndroidUtilities.dp(4), AndroidUtilities.dp(8));
        content.addView(status, matchWrap());
        fragmentView = scroll;
        loadBanners();
        return scroll;
    }

    private static LinearLayout.LayoutParams matchWrap() { return new LinearLayout.LayoutParams(-1, -2); }

    private static TextView text(Context c, String value, int size, int colorKey) {
        TextView v = new TextView(c);
        v.setText(value);
        v.setTextSize(size);
        v.setTextColor(Theme.getColor(colorKey));
        return v;
    }

    private void pickImage() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("image/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(intent, PICK_IMAGE);
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        if (requestCode != PICK_IMAGE || resultCode != Activity.RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (getParentActivity() != null) {
            new org.telegram.ui.ActionBar.AlertDialog.Builder(getParentActivity())
                    .setTitle("Опубликовать баннер?")
                    .setMessage("Для публикации нужна привязка к Telegyou. Изображение будет видно другим пользователям. Не загружай личные данные.")
                    .setNegativeButton("Отмена", null)
                    .setPositiveButton("Опубликовать", (d, w) -> upload(uri))
                    .show();
        }
    }

    private void loadBanners() {
        new Thread(() -> {
            try {
                requireConfigured();
                HttpURLConnection connection = request("/rest/v1/community_banners?select=banner_path,created_at&order=created_at.desc&limit=30", "GET", null, null, null);
                JSONArray rows = new JSONArray(read(connection));
                AndroidUtilities.runOnUIThread(() -> {
                    if (destroyed || content == null) return;
                    if (status != null) status.setText(rows.length() == 0 ? "Пока баннеров нет. Предложи первый." : "Последние предложения сообщества");
                    if (content.getChildCount() > 3) content.removeViews(3, content.getChildCount() - 3);
                    for (int i = 0; i < rows.length(); i++) addBanner(rows.optJSONObject(i));
                });
            } catch (Throwable t) {
                FileLog.e(t);
                AndroidUtilities.runOnUIThread(() -> { if (status != null && !destroyed) status.setText("Не удалось загрузить баннеры. Проверь подключение Supabase."); });
            }
        }, "telegyou-banner-list").start();
    }

    private void addBanner(JSONObject row) {
        if (row == null || content == null) return;
        String path = row.optString("banner_path", "");
        if (path.isEmpty()) return;
        String url = baseUrl() + "/storage/v1/object/public/" + TelegyouBannerConfig.BUCKET + "/" + Uri.encode(path, "/");
        ImageView image = new ImageView(getParentActivity());
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setClipToOutline(true);
        image.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(20), TelegyouPalette.surface()));
        LinearLayout.LayoutParams lp = matchWrap();
        lp.height = AndroidUtilities.dp(190);
        lp.topMargin = AndroidUtilities.dp(12);
        content.addView(image, lp);
        TelegyouBadgeImage.load(getParentActivity(), path, url, image, 1200);
    }

    private void upload(Uri uri) {
        if (status != null) status.setText("Подготавливаю изображение…");
        new Thread(() -> {
            try {
                requireConfigured();
                Context context = ApplicationLoader.applicationContext;
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                try (InputStream in = context.getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(in, null, bounds); }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0 || bounds.outWidth > 20000 || bounds.outHeight > 20000)
                    throw new IllegalArgumentException("Неподдерживаемый размер изображения");
                BitmapFactory.Options options = new BitmapFactory.Options();
                int largest = Math.max(bounds.outWidth, bounds.outHeight);
                options.inSampleSize = 1;
                while (largest / options.inSampleSize > 2400) options.inSampleSize *= 2;
                Bitmap bitmap;
                try (InputStream in = context.getContentResolver().openInputStream(uri)) { bitmap = BitmapFactory.decodeStream(in, null, options); }
                if (bitmap == null) throw new IllegalArgumentException("Не удалось прочитать изображение");
                int width = bitmap.getWidth(), height = bitmap.getHeight();
                float scale = Math.min(1f, 1600f / Math.max(width, height));
                if (scale < 1f) bitmap = Bitmap.createScaledBitmap(bitmap, Math.round(width * scale), Math.round(height * scale), true);
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                bitmap.compress(Bitmap.CompressFormat.JPEG, 84, out);
                byte[] bytes = out.toByteArray();
                if (bytes.length > MAX_BYTES) throw new IllegalArgumentException("Изображение должно быть не больше 3 МБ");
                String token = TelegyouDataConsent.verifiedBannerToken(context, accountId);
                String userId = new JSONObject(authUser(context)).optString("id");
                if (userId.isEmpty()) throw new IllegalStateException("Не удалось создать анонимный профиль");
                String path = userId + "/" + UUID.randomUUID().toString() + ".jpg";
                read(request("/storage/v1/object/" + TelegyouBannerConfig.BUCKET + "/" + Uri.encode(path, "/"), "POST", token, "image/jpeg", bytes));
                JSONObject row = new JSONObject().put("user_id", userId).put("banner_path", path);
                request("/rest/v1/community_banners", "POST", token, "application/json", row.toString().getBytes("UTF-8"));
                AndroidUtilities.runOnUIThread(() -> { if (!destroyed && status != null) { status.setText("Баннер опубликован для сообщества."); loadBanners(); } });
            } catch (Throwable t) {
                FileLog.e(t);
                AndroidUtilities.runOnUIThread(() -> { if (!destroyed && status != null) status.setText("Не удалось опубликовать: " + (t.getMessage() == null ? "ошибка сети" : t.getMessage())); });
            }
        }, "telegyou-banner-upload").start();
    }

    private static long authRetryAfter;
    static boolean requiresPairing(Context c) {
        return c.getSharedPreferences("telegyou_banner_session", Context.MODE_PRIVATE).getBoolean("requires_pairing", false);
    }

    static synchronized String authUser(Context c) throws Exception {
        android.content.SharedPreferences p = c.getSharedPreferences("telegyou_banner_session", Context.MODE_PRIVATE);
        String refresh = p.getString("refresh", "");
        String access = p.getString("access", "");
        long expires = p.getLong("expires", 0);
        JSONObject data;
        if (!refresh.isEmpty() && expires > System.currentTimeMillis() + 60000 && !access.isEmpty()) return p.getString("user", "{}");
        if (android.os.SystemClock.elapsedRealtime() < authRetryAfter) throw new java.io.IOException("Supabase authentication retry delayed");
        if (!refresh.isEmpty()) {
            try {
                data = new JSONObject(read(request("/auth/v1/token?grant_type=refresh_token", "POST", null, "application/json", new JSONObject().put("refresh_token", refresh).toString().getBytes("UTF-8"))));
            } catch (Throwable refreshError) {
                String detail = refreshError.getMessage();
                if (detail != null && detail.contains("Supabase HTTP 400:") &&
                        (detail.contains("refresh_token_already_used") || detail.contains("refresh_token_not_found"))) {
                    p.edit().putBoolean("requires_pairing", true).apply();
                }
                authRetryAfter = android.os.SystemClock.elapsedRealtime() + 60000L;
                throw new java.io.IOException("Не удалось восстановить Supabase-сессию. Повтори попытку при стабильном подключении.", refreshError);
            }
        } else {
            data = new JSONObject(read(request("/auth/v1/signup", "POST", null, "application/json", "{}".getBytes("UTF-8"))));
        }
        if (data.optString("access_token", "").isEmpty() || data.optString("refresh_token", "").isEmpty()) throw new java.io.IOException("Incomplete Supabase session");
        authRetryAfter = 0;
        p.edit().remove("requires_pairing").putString("access", data.optString("access_token"))
                .putString("refresh", data.optString("refresh_token"))
                .putLong("expires", System.currentTimeMillis() + data.optLong("expires_in", 3600) * 1000L)
                .putString("user", (data.optJSONObject("user") == null ? new JSONObject() : data.optJSONObject("user")).toString()).apply();
        JSONObject user = data.optJSONObject("user");
        return (user == null ? new JSONObject() : user).toString();
    }

    // Only an explicit pairing request may replace a permanently revoked session.
    static synchronized String pairingAccessToken(Context c) throws Exception {
        // A user-initiated retry must be able to inspect the actual refresh error.
        authRetryAfter = 0;
        try {
            return anonymousAccessToken(c);
        } catch (java.io.IOException failure) {
            Throwable cause = failure;
            boolean revoked = false;
            while (cause != null) {
                String message = cause.getMessage();
                if (message != null && message.contains("Supabase HTTP 400:") &&
                        (message.contains("refresh_token_already_used") || message.contains("refresh_token_not_found"))) {
                    revoked = true;
                    break;
                }
                cause = cause.getCause();
            }
            if (!revoked) throw failure;
            JSONObject data = new JSONObject(read(request("/auth/v1/signup", "POST", null, "application/json", "{}".getBytes("UTF-8"))));
            String access = data.optString("access_token", "");
            String refresh = data.optString("refresh_token", "");
            if (access.isEmpty() || refresh.isEmpty() || data.optJSONObject("user") == null)
                throw new java.io.IOException("Incomplete Supabase recovery session");
            c.getSharedPreferences("telegyou_banner_session", Context.MODE_PRIVATE).edit()
                    .remove("requires_pairing").putString("access", access).putString("refresh", refresh)
                    .putLong("expires", System.currentTimeMillis() + data.optLong("expires_in", 3600) * 1000L)
                    .putString("user", data.getJSONObject("user").toString()).apply();
            authRetryAfter = 0;
            return access;
        }
    }

    static synchronized String anonymousAccessToken(Context c) throws Exception {
        authUser(c);
        return c.getSharedPreferences("telegyou_banner_session", Context.MODE_PRIVATE).getString("access", "");
    }

    private static void requireConfigured() {
        if (TelegyouBannerConfig.PROJECT_URL.isEmpty() || TelegyouBannerConfig.PUBLISHABLE_KEY.isEmpty())
            throw new IllegalStateException("Supabase ещё не настроен: добавь URL проекта и publishable key в TelegyouBannerConfig.java");
        if (!baseUrl().startsWith("https://")) throw new IllegalStateException("Для Supabase требуется HTTPS URL");
    }

    private static String baseUrl() { return TelegyouBannerConfig.PROJECT_URL.trim().replaceAll("/+$", ""); }

    static final class ServiceError extends java.io.IOException {
        final int status;
        ServiceError(int status) {
            super("Telegyou HTTP " + status);
            this.status = status;
        }
    }

    static HttpURLConnection request(String path, String method, String token, String contentType, byte[] body) throws Exception {
        boolean neon=token!=null && token.startsWith("tg1_") || path.equals("/rest/v1/rpc/profile_badge_pins");
        HttpURLConnection connection = (HttpURLConnection) new URL((neon?TelegyouTestQuest.API:baseUrl()) + path).openConnection();
        connection.setRequestMethod(method);
        connection.setConnectTimeout(12000);
        connection.setReadTimeout(18000);
        connection.setInstanceFollowRedirects(false);
        if (!neon) connection.setRequestProperty("apikey", TelegyouBannerConfig.PUBLISHABLE_KEY);
        if (token != null) connection.setRequestProperty("Authorization", "Bearer " + token);
        if (contentType != null) connection.setRequestProperty("Content-Type", contentType);
        if ("POST".equals(method) && path.startsWith("/rest/v1/profiles")) connection.setRequestProperty("Prefer", "resolution=merge-duplicates,return=minimal");
        if (body != null) {
            connection.setDoOutput(true);
            try (java.io.OutputStream out = connection.getOutputStream()) { out.write(body); }
        }
        int code = connection.getResponseCode();
        if (code < 200 || code >= 300) {
            if (neon) {
                connection.disconnect();
                throw new ServiceError(code);
            }
            String message = read(connection);
            connection.disconnect();
            throw new java.io.IOException("Supabase HTTP " + code + ": " + message);
        }
        return connection;
    }

    static String read(HttpURLConnection connection) throws Exception {
        InputStream in;
        try { in = connection.getInputStream(); }
        catch (java.io.IOException e) { in = connection.getErrorStream(); if (in == null) throw e; }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) >= 0) { out.write(buffer, 0, n); if (out.size() > 1024 * 1024) throw new java.io.IOException("Supabase response too large"); }
        in.close();
        connection.disconnect();
        return out.toString("UTF-8");
    }

    @Override
    public void onFragmentDestroy() {
        destroyed = true;
        super.onFragmentDestroy();
    }
}

