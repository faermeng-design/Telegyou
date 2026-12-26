package org.telegram.messenger;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.util.LruCache;
import android.view.View;

import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.util.HashSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Telegyou: баннеры на сервере, чтобы их видели другие пользователи мода. */
public class TelegyouBannerNet {

    private static final String SERVER = "https://telegyou-banners.worcoutapptmwww.workers.dev";
    private static final int MAX_UPLOAD = 380 * 1024;
    private static final int MAX_DOWNLOAD = 600 * 1024;

    private static class Entry {
        Bitmap bitmap;
        boolean hasVideo;
        long until;
    }

    private static final LruCache<Long, Entry> CACHE = new LruCache<>(12);
    private static final HashSet<Long> LOADING = new HashSet<>();
    private static final HashSet<Long> VIDEO_LOADING = new HashSet<>();
    private static final ExecutorService NET = Executors.newFixedThreadPool(4);
    private static final ExecutorService VIDEO_NET = Executors.newFixedThreadPool(2);

    private static android.content.SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("telegyou_banner", 0);
    }

    /** Баннеры других людей видны всем, у кого стоит мод, без возможности выключить. */
    public static boolean showOthers() {
        return true;
    }

    public static void invalidateUser(long userId) {
        CACHE.remove(userId);
        try { posterCacheFile(userId).delete(); } catch (Throwable ignored) {}
        prefs().edit().remove("video_" + userId).apply();
        TelegyouBannerVideo.invalidate(userId);
    }

    public static void preload(final long userId) {
        if (userId <= 0) {
            return;
        }
        Entry e = CACHE.get(userId);
        if (e == null) { e = readCachedEntry(userId); if (e != null) CACHE.put(userId, e); }
        if (e == null || e.until < System.currentTimeMillis()) load(null, userId);
    }

    public static boolean published(int account) {
        return prefs().getBoolean("pub_" + UserConfig.getInstance(account).getClientUserId(), false);
    }

    private static void setPublished(long userId, boolean v) {
        prefs().edit().putBoolean("pub_" + userId, v).apply();
    }

    /** Вызывается из шапки профиля при каждой отрисовке. */
    public static void draw(View view, Canvas canvas, long userId, boolean self, int width, int height, float fade) {
        if (userId <= 0) {
            if (self) TelegyouProfileBanner.draw(view, canvas, width, height, fade);
            return;
        }
        // Prefer the published server banner for the signed-in user as well as other users. // telegyou:server-banner-first-for-self
        Entry e = CACHE.get(userId);
        if (e == null) { e = readCachedEntry(userId); if (e != null) CACHE.put(userId, e); }
        if (e == null || e.until < System.currentTimeMillis()) load(view, userId);
        if (e == null) e = CACHE.get(userId);
        if (e == null && self) {
            TelegyouProfileBanner.draw(view, canvas, width, height, fade);
            return;
        }
        if (e != null && e.hasVideo) {
            TelegyouBannerVideo.Anim anim = TelegyouBannerVideo.get(userId);
            if (anim == null) {
                loadVideo(view, userId);
            } else {
                Bitmap frame = anim.frameFor(System.currentTimeMillis());
                if (frame != null) {
                    TelegyouProfileBanner.drawBitmap(canvas, frame, width, height, fade);
                    if (fade < 1f) {
                        view.postInvalidateDelayed(anim.frameDelayMs);
                    }
                    return;
                }
            }
        }
        if (e != null && e.bitmap != null) {
            TelegyouProfileBanner.drawBitmap(canvas, e.bitmap, width, height, fade);
        } else if (self) {
            TelegyouProfileBanner.draw(view, canvas, width, height, fade);
        }
    }

    private static void load(final View view, final long userId) {
        if (!LOADING.add(userId)) {
            return;
        }
        Entry prior = CACHE.get(userId);
        if (prior == null) { prior = readCachedEntry(userId); if (prior != null) CACHE.put(userId, prior); }
        final Entry old = prior;
        NET.execute(() -> {
            final Entry e = new Entry();
            long ttl = 20 * 1000L;
            HttpURLConnection c = null;
            try {
                c = open("/b/" + userId, "GET");
                c.setUseCaches(false);
                c.setRequestProperty("Cache-Control", "no-cache");
                int code = c.getResponseCode();
                if (code == 200) {
                    byte[] data = read(c.getInputStream(), MAX_DOWNLOAD);
                    e.bitmap = decode(data);
                    e.hasVideo = "1".equals(c.getHeaderField("X-Telegyou-Has-Video"));
                    cachePoster(userId, data, e.hasVideo);
                    ttl = 2 * 60 * 1000L;
                } else if (code == 404) {
                    try { posterCacheFile(userId).delete(); } catch (Throwable ignored) {}
                    prefs().edit().remove("video_" + userId).apply();
                    ttl = 20 * 1000L;
                } else if (old != null) {
                    e.bitmap = old.bitmap;
                    e.hasVideo = old.hasVideo;
                }
            } catch (Throwable t) {
                FileLog.e(t);
                if (old != null) {
                    e.bitmap = old.bitmap;
                    e.hasVideo = old.hasVideo;
                }
            } finally {
                if (c != null) {
                    c.disconnect();
                }
            }
            e.until = System.currentTimeMillis() + ttl;
            AndroidUtilities.runOnUIThread(() -> {
                CACHE.put(userId, e);
                LOADING.remove(userId);
                if (view != null) {
                    view.invalidate();
                }
            });
        });
    }

    private static File posterCacheFile(long userId) {
        File dir = new File(ApplicationLoader.applicationContext.getCacheDir(), "telegyou_banners");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, userId + ".jpg");
    }

    private static Entry readCachedEntry(long userId) {
        File f = posterCacheFile(userId);
        if (!f.exists() || f.length() <= 0 || f.length() > MAX_DOWNLOAD) return null;
        try {
            byte[] data;
            try (java.io.FileInputStream in = new java.io.FileInputStream(f)) { data = read(in, MAX_DOWNLOAD); }
            Bitmap bitmap = decode(data);
            if (bitmap == null) return null;
            Entry e = new Entry(); e.bitmap = bitmap; e.hasVideo = prefs().getBoolean("video_" + userId, false);
            e.until = System.currentTimeMillis() + 20000L;
            return e;
        } catch (Throwable ignored) { return null; }
    }

    private static void cachePoster(long userId, byte[] data, boolean hasVideo) {
        File target = posterCacheFile(userId);
        File temp = new File(target.getAbsolutePath() + ".tmp");
        try (OutputStream out = new java.io.FileOutputStream(temp)) {
            out.write(data); out.flush();
            if (!temp.renameTo(target)) temp.delete();
            prefs().edit().putBoolean("video_" + userId, hasVideo).apply();
        } catch (Throwable ignored) { temp.delete(); }
    }

    private static File videoCacheFile(long userId) {
        File dir = new File(ApplicationLoader.applicationContext.getCacheDir(), "telegyou_banners");
        dir.mkdirs();
        return new File(dir, userId + ".mp4");
    }

    /** Скачивает и разбирает на кадры видео-баннер чужого профиля. */
    private static void loadVideo(final View view, final long userId) {
        if (!VIDEO_LOADING.add(userId)) {
            return;
        }
        VIDEO_NET.execute(() -> {
            HttpURLConnection c = null;
            TelegyouBannerVideo.Anim anim = null;
            try {
                c = open("/bv/" + userId, "GET");
                c.setUseCaches(false);
                c.setRequestProperty("Cache-Control", "no-cache");
                int code = c.getResponseCode();
                if (code == 200) {
                    byte[] data = read(c.getInputStream(), TelegyouBannerVideo.MAX_VIDEO_BYTES + 256 * 1024);
                    File f = videoCacheFile(userId);
                    try (OutputStream out = new java.io.FileOutputStream(f)) {
                        out.write(data);
                    }
                    anim = TelegyouBannerVideo.decode(f);
                }
            } catch (Throwable t) {
                FileLog.e(t);
            } finally {
                if (c != null) {
                    c.disconnect();
                }
            }
            if (anim != null) {
                TelegyouBannerVideo.put(userId, anim);
                AndroidUtilities.runOnUIThread(() -> {
                    VIDEO_LOADING.remove(userId);
                    if (view != null) {
                        view.invalidate();
                    }
                });
            } else {
                AndroidUtilities.runOnUIThread(() -> VIDEO_LOADING.remove(userId));
            }
        });
    }

    private static Bitmap decode(byte[] data) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, o);
        if (o.outWidth <= 0 || o.outHeight <= 0) {
            return null;
        }
        int sample = 1;
        while (o.outWidth / sample > 1200 || o.outHeight / sample > 1200) {
            sample *= 2;
        }
        o.inJustDecodeBounds = false;
        o.inSampleSize = sample;
        return BitmapFactory.decodeByteArray(data, 0, data.length, o);
    }

    private static HttpURLConnection open(String path, String method) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(SERVER + path).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(10000);
        c.setReadTimeout(20000);
        return c;
    }

    private static byte[] read(InputStream in, int max) throws Exception {
        try (InputStream s = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = s.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > max) {
                    throw new IllegalStateException("too big");
                }
            }
            return out.toByteArray();
        }
    }

    /** done получает null при успехе или текст ошибки. Вызывать с UI-потока. */
    public static void publish(int account, Utilities.Callback<String> done) {
        final Bitmap banner = TelegyouProfileBanner.get();
        if (banner == null) {
            done.run("Сначала выбери фото");
            return;
        }
        send(account, banner, done);
    }

    public static void unpublish(int account, Utilities.Callback<String> done) {
        send(account, null, done);
    }

    private static void finish(Utilities.Callback<String> done, String error) {
        AndroidUtilities.runOnUIThread(() -> done.run(error));
    }

    private static void send(final int account, final Bitmap banner, final Utilities.Callback<String> done) {
        final long self = UserConfig.getInstance(account).getClientUserId();
        NET.execute(() -> {
            if (banner != null) {
                try {
                    org.telegram.ui.TelegyouDataConsent.verifiedBannerToken(
                            ApplicationLoader.applicationContext, Long.toString(self));
                } catch (Exception e) {
                    finish(done, "Не удалось подтвердить привязку. Проверь подключение к серверу Telegyou.");
                    return;
                }
            }
            String name = null;
            HttpURLConnection c = null;
            try {
                c = open("/bot", "GET");
                if (c.getResponseCode() == 200) {
                    name = new String(read(c.getInputStream(), 200), "UTF-8").trim().replace("@", "");
                }
            } catch (Throwable t) {
                FileLog.e(t);
                finish(done, "Нет связи с сервером");
                return;
            } finally {
                if (c != null) {
                    c.disconnect();
                }
            }
            if (name == null || !name.matches("[A-Za-z0-9_]{4,32}")) {
                finish(done, "Сервер баннеров ещё не настроен");
                return;
            }
            final String bot = name;
            AndroidUtilities.runOnUIThread(() -> MessagesController.getInstance(account).getUserNameResolver().resolve(bot, peerId -> {
                MessagesController mc = MessagesController.getInstance(account);
                TLRPC.User user = peerId == null || peerId <= 0 ? null : mc.getUser(peerId);
                if (user == null || !user.bot) {
                    done.run("Бот сервера не найден");
                    return;
                }
                TLRPC.TL_messages_requestMainWebView req = new TLRPC.TL_messages_requestMainWebView();
                req.peer = mc.getInputPeer(user.id);
                req.bot = mc.getInputUser(user);
                req.platform = "android";
                ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> {
                    if (!(response instanceof TLRPC.TL_webViewResultUrl)) {
                        FileLog.d("telegyou banner: " + (error == null ? "?" : error.text));
                        finish(done, "Бот сервера ещё не настроен");
                        return;
                    }
                    final String url = ((TLRPC.TL_webViewResultUrl) response).url;
                    NET.execute(() -> upload(self, url, banner, done));
                });
            }));
        });
    }

    private static void upload(long self, String url, Bitmap banner, Utilities.Callback<String> done) {
        HttpURLConnection c = null;
        try {
            int a = url.indexOf("tgWebAppData=");
            if (a < 0) {
                finish(done, "Telegram не выдал подпись");
                return;
            }
            a += "tgWebAppData=".length();
            int b = url.indexOf('&', a);
            String initData = URLDecoder.decode(b < 0 ? url.substring(a) : url.substring(a, b), "UTF-8");
            c = open("/me", banner == null ? "DELETE" : "POST");
            c.setRequestProperty("x-init-data", initData);
            if (banner != null) {
                byte[] data = pack(banner);
                c.setDoOutput(true);
                c.setRequestProperty("content-type", "image/jpeg");
                c.setFixedLengthStreamingMode(data.length);
                try (OutputStream out = c.getOutputStream()) {
                    out.write(data);
                }
            }
            int code = c.getResponseCode();
            if (code == 200) {
                invalidateUser(self);
                setPublished(self, banner != null);
                File video = banner != null ? TelegyouProfileBanner.getVideoFile() : null;
                if (video != null) {
                    uploadVideo(initData, video, done);
                } else {
                    finish(done, null);
                }
            } else if (code == 401 || code == 503) {
                finish(done, "Сервер баннеров ещё не настроен");
            } else {
                finish(done, "Сервер не принял баннер");
            }
        } catch (Throwable t) {
            FileLog.e(t);
            finish(done, "Нет связи с сервером");
        } finally {
            if (c != null) {
                c.disconnect();
            }
        }
    }

    /** Шлётся вторым запросом сразу после успешной загрузки обложки-фото. */
    private static void uploadVideo(String initData, File video, Utilities.Callback<String> done) {
        HttpURLConnection c = null;
        try {
            byte[] data;
            try (java.io.FileInputStream in = new java.io.FileInputStream(video)) {
                data = read(in, TelegyouBannerVideo.MAX_VIDEO_BYTES);
            }
            c = open("/me/video", "POST");
            c.setRequestProperty("x-init-data", initData);
            c.setDoOutput(true);
            c.setRequestProperty("content-type", "video/mp4");
            c.setFixedLengthStreamingMode(data.length);
            try (OutputStream out = c.getOutputStream()) {
                out.write(data);
            }
            int code = c.getResponseCode();
            // фото-обложка к этому моменту уже опубликована успешно — сообщаем об итоге с видео как есть
            finish(done, code == 200 ? null : "Фото опубликовано, но видео сервер не принял");
        } catch (Throwable t) {
            FileLog.e(t);
            finish(done, "Фото опубликовано, но видео не загрузилось");
        } finally {
            if (c != null) {
                c.disconnect();
            }
        }
    }

    /** Уменьшает картинку, пока JPEG не влезет в лимит сервера. */
    private static byte[] pack(Bitmap b) {
        int width = Math.min(1280, b.getWidth());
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
        }
    }
}
