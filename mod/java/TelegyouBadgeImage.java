package org.telegram.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.widget.ImageView;
import android.util.LruCache;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import org.telegram.messenger.SvgHelper;
import org.telegram.messenger.TelegyouSvg;

/** Small memory and disk cache for public badge and banner thumbnails (supports PNG/JPEG/WebP/SVG with alpha). */
public final class TelegyouBadgeImage {
    private static final LruCache<String, Bitmap> MEMORY = new LruCache<String, Bitmap>(8 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) { return Math.max(1, value.getByteCount() / 1024); }
    };
    private static final HashMap<String, ArrayList<WeakReference<ImageView>>> LOADING = new HashMap<>();
    private TelegyouBadgeImage() {}

    public static int bundled(String key) {
        if (key == null) return 0;
        switch (key) {
            case "developer": return org.telegram.messenger.R.drawable.telegyou_badge_developer;
            case "owner": return org.telegram.messenger.R.drawable.telegyou_badge_owner;
            case "tester": return org.telegram.messenger.R.drawable.telegyou_badge_tester;
            case "iconartist": return org.telegram.messenger.R.drawable.telegyou_badge_iconartist;
            case "iconartist2": return org.telegram.messenger.R.drawable.telegyou_badge_iconartist2;
            case "official": return org.telegram.messenger.R.drawable.telegyou_badge_mainchannel;
            case TelegyouPersonalGoal.KEY: return org.telegram.messenger.R.drawable.telegyou_million_messages;
            default: return 0;
        }
    }

    public static void load(Context context, String key, String url, ImageView target, int maxPixels) {
        if (context == null || target == null) return;
        target.setTag(null);
        int local = bundled(key);
        if (local != 0) target.setImageResource(local);
        if (TelegyouPersonalGoal.KEY.equals(key) || url == null || !url.startsWith("https://")) return;
        final String resolvedUrl = TelegyouEdgeClient.rewriteAssetUrl(url);
        final String cacheKey = "art2:" + key + ":" + resolvedUrl + ":" + Math.max(96, maxPixels);
        target.setTag(cacheKey);
        File file = cacheFile(context, cacheKey);
        Bitmap bitmap = MEMORY.get(cacheKey);
        if ((bitmap == null || bitmap.isRecycled()) && file.exists()) {
            bitmap = decode(file, maxPixels);
            if (bitmap != null) MEMORY.put(cacheKey, bitmap);
        }
        if (bitmap != null && !bitmap.isRecycled()) {
            target.setImageBitmap(bitmap);
            long age = System.currentTimeMillis() - file.lastModified();
            if (age >= 0 && age < 3600000L) return;
        }
        synchronized (LOADING) {
            ArrayList<WeakReference<ImageView>> waiting = LOADING.get(cacheKey);
            if (waiting != null) {
                waiting.add(new WeakReference<>(target));
                return;
            }
            waiting = new ArrayList<>();
            waiting.add(new WeakReference<>(target));
            LOADING.put(cacheKey, waiting);
        }
        final int targetPixels = Math.max(96, maxPixels);
        new Thread(() -> {
            HttpURLConnection connection = null;
            Bitmap loaded = null;
            File temp = new File(file.getAbsolutePath() + ".tmp");
            try {
                connection = (HttpURLConnection) new URL(resolvedUrl).openConnection();
                connection.setConnectTimeout(8000);
                connection.setReadTimeout(12000);
                connection.setUseCaches(false);
                connection.setRequestProperty("User-Agent", "Telegyou/1.0 (Android)");
                connection.setRequestProperty("Accept", "image/*");
                int code = connection.getResponseCode();
                if (code < 200 || code >= 300) throw new java.io.IOException("Badge image HTTP " + code);
                try (InputStream in = connection.getInputStream(); FileOutputStream out = new FileOutputStream(temp)) {
                    byte[] buffer = new byte[8192];
                    int count, total = 0;
                    while ((count = in.read(buffer)) > 0) {
                        total += count;
                        if (total > 8 * 1024 * 1024) throw new java.io.IOException("Badge image too large");
                        out.write(buffer, 0, count);
                    }
                    out.flush();
                }
                loaded = decode(temp, targetPixels);
                if (loaded == null) throw new java.io.IOException("Invalid image");
                if (!temp.renameTo(file)) {
                    temp.delete();
                    throw new java.io.IOException("Unable to cache image");
                }
                MEMORY.put(cacheKey, loaded);
            } catch (Throwable ignored) {
                temp.delete();
            } finally {
                if (connection != null) connection.disconnect();

            }
            final Bitmap result = loaded;
            org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
                ArrayList<WeakReference<ImageView>> waiting;
                synchronized (LOADING) { waiting = LOADING.remove(cacheKey); }
                if (result == null || waiting == null) return;
                for (WeakReference<ImageView> ref : waiting) {
                    ImageView view = ref.get();
                    if (view != null && cacheKey.equals(view.getTag())) view.setImageBitmap(result);
                }
            });
        }, "telegyou-image-cache").start();
    }

    private static File cacheFile(Context context, String key) {
        File dir = new File(context.getCacheDir(), "telegyou_public_images");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, Integer.toHexString(key.hashCode()) + ".img");
    }

    private static Bitmap decode(File file, int maxPixels) {
        try {
            byte[] head = new byte[1024];
            int readBytes;
            try (FileInputStream fin = new FileInputStream(file)) {
                readBytes = fin.read(head);
            }
            if (readBytes > 0) {
                String header = new String(head, 0, readBytes, "UTF-8");
                if (header.contains("<svg") || header.contains("<?xml")) {
                    int px = Math.min(256, Math.max(96, maxPixels));
                    Bitmap svgBmp = null;
                    try { svgBmp = TelegyouSvg.render(file, px); } catch (Throwable ignored) {}
                    if (svgBmp == null) {
                        try { svgBmp = SvgHelper.getBitmap(file, px, px, false); } catch (Throwable ignored) {}
                    }
                    if (svgBmp != null) return svgBmp;
                }
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), options);
            if (options.outWidth <= 0 || options.outHeight <= 0) return null;
            int sample = 1;
            int max = Math.max(options.outWidth, options.outHeight);
            while (max / sample > maxPixels) sample *= 2;
            options.inJustDecodeBounds = false;
            options.inSampleSize = sample;
            options.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
