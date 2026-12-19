package org.telegram.messenger;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;

/** Telegyou: баннер своего профиля (копия на телефоне) и отрисовка баннеров. */
public class TelegyouProfileBanner {

    private static Bitmap cache;
    private static boolean loaded;
    private static Boolean hasVideoCache;
    private static long cacheUid = -1;
    private static volatile boolean decodingSelfVideo;
    private static final Paint PAINT = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private static final Paint SHADE = new Paint();
    private static final Rect SRC = new Rect();
    private static final RectF DST = new RectF();

    private static long uid() {
        return UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
    }

    /**
     * Смена аккаунта: сбрасываем кэш, чтобы у каждого аккаунта был свой баннер,
     * и переносим старый глобальный файл (до этой версии) на текущий аккаунт.
     */
    private static synchronized void syncAccount() {
        long u = uid();
        if (u == cacheUid) {
            return;
        }
        cacheUid = u;
        loaded = false;
        cache = null;
        hasVideoCache = null;
        TelegyouBannerVideo.invalidate(TelegyouBannerVideo.SELF_KEY);
        try {
            java.io.File dir = ApplicationLoader.applicationContext.getFilesDir();
            java.io.File legacyJpg = new java.io.File(dir, "telegyou_banner.jpg");
            java.io.File curJpg = new java.io.File(dir, "telegyou_banner_" + u + ".jpg");
            if (legacyJpg.exists() && !curJpg.exists()) {
                legacyJpg.renameTo(curJpg);
            }
            java.io.File legacyMp4 = new java.io.File(dir, "telegyou_banner.mp4");
            java.io.File curMp4 = new java.io.File(dir, "telegyou_banner_" + u + ".mp4");
            if (legacyMp4.exists() && !curMp4.exists()) {
                legacyMp4.renameTo(curMp4);
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private static File file() {
        return new File(ApplicationLoader.applicationContext.getFilesDir(), "telegyou_banner_" + uid() + ".jpg");
    }

    private static File videoFile() {
        return new File(ApplicationLoader.applicationContext.getFilesDir(), "telegyou_banner_" + uid() + ".mp4");
    }

    /** Файл видео-баннера — для загрузки на сервер. null, если видео не выбрано. */
    public static File getVideoFile() {
        syncAccount();
        return hasVideo() ? videoFile() : null;
    }

    public static synchronized boolean hasVideo() {
        syncAccount();
        if (hasVideoCache == null) {
            hasVideoCache = videoFile().exists() && videoFile().length() > 0;
        }
        return hasVideoCache;
    }

    /** Копирует выбранный ролик в баннер и сразу обновляет статичную обложку первым кадром. */
    public static synchronized boolean saveVideo(File src) {
        if (src == null || !src.exists()) {
            return false;
        }
        try {
            File dst = videoFile();
            File tmp = new File(dst.getAbsolutePath() + ".tmp");
            copy(src, tmp);
            if (!tmp.renameTo(dst)) {
                tmp.delete();
                return false;
            }
            hasVideoCache = true;
            TelegyouBannerVideo.invalidate(TelegyouBannerVideo.SELF_KEY);
            Bitmap poster = TelegyouBannerVideo.posterFrame(dst);
            if (poster != null) {
                save(poster);
            }
            return true;
        } catch (Throwable t) {
            FileLog.e(t);
            return false;
        }
    }

    public static synchronized void removeVideo() {
        hasVideoCache = false;
        TelegyouBannerVideo.invalidate(TelegyouBannerVideo.SELF_KEY);
        try {
            videoFile().delete();
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private static void copy(File src, File dst) throws Exception {
        try (FileInputStream in = new FileInputStream(src); FileOutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
        }
    }

    public static synchronized Bitmap get() {
        syncAccount();
        if (!loaded) {
            loaded = true;
            try {
                if (file().exists()) {
                    cache = BitmapFactory.decodeFile(file().getAbsolutePath());
                }
            } catch (Throwable t) {
                FileLog.e(t);
            }
        }
        return cache;
    }

    public static synchronized boolean save(Bitmap b) {
        syncAccount();
        if (b == null) {
            return false;
        }
        try {
            File tmp = new File(file().getAbsolutePath() + ".tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                b.compress(Bitmap.CompressFormat.JPEG, 90, out);
            }
            if (!tmp.renameTo(file())) {
                return false;
            }
            cache = b;
            loaded = true;
            return true;
        } catch (Throwable t) {
            FileLog.e(t);
            return false;
        }
    }

    public static synchronized void remove() {
        syncAccount();
        cache = null;
        loaded = true;
        try {
            file().delete();
        } catch (Throwable t) {
            FileLog.e(t);
        }
        removeVideo();
    }

    /** Рисует баннер в шапке профиля; fade 0..1 — насколько он уже скрыт под медиа. */
    public static void draw(View view, Canvas canvas, int width, int height, float fade) {
        if (hasVideo()) {
            TelegyouBannerVideo.Anim anim = TelegyouBannerVideo.get(TelegyouBannerVideo.SELF_KEY);
            if (anim == null) {
                requestSelfDecode(view);
            } else {
                Bitmap frame = anim.frameFor(System.currentTimeMillis());
                if (frame != null) {
                    drawBitmap(canvas, frame, width, height, fade);
                    if (view != null && fade < 1f) {
                        view.postInvalidateDelayed(anim.frameDelayMs);
                    }
                    return;
                }
            }
            // пока кадры ролика декодируются в фоне — показываем обложку (первый кадр), не пустоту
        }
        drawBitmap(canvas, get(), width, height, fade);
    }

    private static void requestSelfDecode(final View view) {
        if (decodingSelfVideo) {
            return;
        }
        decodingSelfVideo = true;
        final File f = videoFile();
        Utilities.globalQueue.postRunnable(() -> {
            TelegyouBannerVideo.Anim a = TelegyouBannerVideo.decode(f);
            decodingSelfVideo = false;
            if (a != null) {
                TelegyouBannerVideo.put(TelegyouBannerVideo.SELF_KEY, a);
                if (view != null) {
                    AndroidUtilities.runOnUIThread(view::invalidate);
                }
            }
        });
    }

    public static void drawBitmap(Canvas canvas, Bitmap b, int width, int height, float fade) {
        if (b == null || width <= 0 || height <= 0) {
            return;
        }
        int alpha = (int) (255 * Math.max(0f, Math.min(1f, 1f - fade)));
        if (alpha <= 0) {
            return;
        }
        float scale = Math.max(width / (float) b.getWidth(), height / (float) b.getHeight());
        int sw = Math.max(1, Math.min(b.getWidth(), Math.round(width / scale)));
        int sh = Math.max(1, Math.min(b.getHeight(), Math.round(height / scale)));
        int sx = (b.getWidth() - sw) / 2;
        int sy = (b.getHeight() - sh) / 2;
        SRC.set(sx, sy, sx + sw, sy + sh);
        DST.set(0, 0, width, height);
        PAINT.setAlpha(alpha);
        canvas.drawBitmap(b, SRC, DST, PAINT);
        // затемнение, чтобы имя и статус читались на любой картинке
        SHADE.setColor((int) (alpha * 0.34f) << 24);
        canvas.drawRect(DST, SHADE);
    }
}
