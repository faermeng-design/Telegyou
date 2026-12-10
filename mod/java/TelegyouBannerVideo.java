package org.telegram.messenger;

import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.util.LruCache;

import java.io.File;
import java.util.ArrayList;

/**
 * Telegyou: анимированный (видео) баннер профиля.
 * Видео не декодируется через MediaCodec/Surface — чтобы не трогать существующий
 * конвейер отрисовки шапки (Canvas + fade + скролл), ролик один раз разбирается
 * на небольшой набор уменьшенных кадров через MediaMetadataRetriever, а дальше
 * кадры крутятся по кругу тем же способом, что и обычная картинка-баннер
 * (см. TelegyouProfileBanner.drawBitmap).
 */
public class TelegyouBannerVideo {

    /** Длиннее ролики не берём — и чтобы не раздувать сервер, и чтобы не грузить память кадрами. */
    public static final long MAX_DURATION_MS = 6000;
    /** Сырой файл ролика (как есть, без перекодирования) — ограничение на вес загрузки. */
    public static final int MAX_VIDEO_BYTES = 4 * 1024 * 1024;

    private static final int TARGET_FPS = 6;
    private static final int FRAME_INTERVAL_MS = 1000 / TARGET_FPS;
    // Bound the longest edge (not only width), especially for portrait clips.
    private static final int FRAME_MAX_EDGE = 360;
    private static final int MAX_FRAMES = (int) (MAX_DURATION_MS / FRAME_INTERVAL_MS);

    /** Отдельный ключ для баннера собственного профиля (реальные id пользователей Telegram > 0). */
    public static final long SELF_KEY = -1L;

    public static class Anim {
        Bitmap[] frames;
        int frameDelayMs;
        final long startedAt = System.currentTimeMillis();

        public Bitmap frameFor(long now) {
            if (frames == null || frames.length == 0) {
                return null;
            }
            if (frames.length == 1) {
                return frames[0];
            }
            long loop = frames.length * (long) frameDelayMs;
            long elapsed = (now - startedAt) % loop;
            if (elapsed < 0) {
                elapsed += loop;
            }
            int idx = (int) (elapsed / frameDelayMs);
            if (idx < 0 || idx >= frames.length) {
                idx = 0;
            }
            return frames[idx];
        }

        void recycle() {
            if (frames == null) {
                return;
            }
            for (Bitmap b : frames) {
                if (b != null && !b.isRecycled()) {
                    b.recycle();
                }
            }
            frames = null;
        }
    }

    // Cache by actual pixel memory, not entry count: portrait clips can otherwise retain
    // tens of megabytes per profile. 24 MiB keeps a couple of small animations without
    // letting a video cache silently grow to dozens of megabytes.
    private static final LruCache<Long, Anim> CACHE = new LruCache<Long, Anim>(24 * 1024) {
        @Override
        protected int sizeOf(Long key, Anim value) {
            if (value == null || value.frames == null) return 1;
            long bytes = 0;
            for (Bitmap frame : value.frames) {
                if (frame != null && !frame.isRecycled()) bytes += frame.getByteCount();
            }
            return (int) Math.max(1, Math.min(Integer.MAX_VALUE, (bytes + 1023) / 1024));
        }

        @Override
        protected void entryRemoved(boolean evicted, Long key, Anim oldValue, Anim newValue) {
            if (oldValue != null && oldValue != newValue) {
                oldValue.recycle();
            }
        }
    };

    public static Anim get(long key) {
        return CACHE.get(key);
    }

    public static void put(long key, Anim anim) {
        if (anim != null) {
            CACHE.put(key, anim);
        }
    }

    public static void invalidate(long key) {
        CACHE.remove(key);
    }

    /** null — всё ок, иначе текст ошибки для пользователя. */
    public static String validate(File file) {
        if (file == null || !file.exists()) {
            return "Не получилось открыть это видео";
        }
        if (file.length() <= 0) {
            return "Не получилось открыть это видео";
        }
        if (file.length() > MAX_VIDEO_BYTES) {
            return "Видео слишком тяжёлое — выбери покороче или полегче (до " + (MAX_VIDEO_BYTES / 1024 / 1024) + " МБ)";
        }
        MediaMetadataRetriever mmr = new MediaMetadataRetriever();
        try {
            mmr.setDataSource(file.getAbsolutePath());
            String durStr = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            long duration = durStr != null ? Long.parseLong(durStr) : 0;
            if (duration <= 0) {
                return "Не получилось открыть это видео";
            }
            if (duration > MAX_DURATION_MS + 500) {
                return "Видео слишком длинное — нужно короче " + (MAX_DURATION_MS / 1000) + " секунд";
            }
        } catch (Throwable t) {
            FileLog.e(t);
            return "Не получилось открыть это видео";
        } finally {
            try {
                mmr.release();
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    /** Тяжёлая операция — вызывать только с фонового потока. Возвращает null при ошибке. */
    public static Anim decode(File file) {
        if (file == null || !file.exists()) {
            return null;
        }
        MediaMetadataRetriever mmr = new MediaMetadataRetriever();
        try {
            mmr.setDataSource(file.getAbsolutePath());
            String durStr = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            long duration = durStr != null ? Long.parseLong(durStr) : 0;
            if (duration <= 0) {
                return null;
            }
            long useDuration = Math.min(duration, MAX_DURATION_MS);
            int frameCount = Math.max(1, Math.min(MAX_FRAMES, (int) (useDuration / FRAME_INTERVAL_MS)));
            ArrayList<Bitmap> frames = new ArrayList<>(frameCount);
            for (int i = 0; i < frameCount; i++) {
                long t = (long) i * FRAME_INTERVAL_MS;
                Bitmap full;
                try {
                    full = mmr.getFrameAtTime(t * 1000, MediaMetadataRetriever.OPTION_CLOSEST);
                } catch (Throwable t2) {
                    full = null;
                }
                if (full == null) {
                    continue;
                }
                frames.add(downscale(full));
            }
            if (frames.isEmpty()) {
                return null;
            }
            Anim a = new Anim();
            a.frames = frames.toArray(new Bitmap[0]);
            a.frameDelayMs = FRAME_INTERVAL_MS;
            return a;
        } catch (Throwable t) {
            FileLog.e(t);
            return null;
        } finally {
            try {
                mmr.release();
            } catch (Throwable ignored) {
            }
        }
    }

    /** Берёт один (первый) кадр — используется как статичная «обложка» баннера. */
    public static Bitmap posterFrame(File file) {
        if (file == null || !file.exists()) {
            return null;
        }
        MediaMetadataRetriever mmr = new MediaMetadataRetriever();
        try {
            mmr.setDataSource(file.getAbsolutePath());
            Bitmap b = mmr.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            return b != null ? downscale(b) : null;
        } catch (Throwable t) {
            FileLog.e(t);
            return null;
        } finally {
            try {
                mmr.release();
            } catch (Throwable ignored) {
            }
        }
    }

    private static Bitmap downscale(Bitmap full) {
        int longest = Math.max(full.getWidth(), full.getHeight());
        if (longest <= FRAME_MAX_EDGE) {
            return full;
        }
        float scale = FRAME_MAX_EDGE / (float) longest;
        int w = Math.max(1, Math.round(full.getWidth() * scale));
        int h = Math.max(1, Math.round(full.getHeight() * scale));
        Bitmap small = Bitmap.createScaledBitmap(full, w, h, true);
        if (small != full) {
            full.recycle();
        }
        return small;
    }
}
