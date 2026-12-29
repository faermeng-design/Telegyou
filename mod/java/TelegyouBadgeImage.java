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

    private static final java.util.concurrent.ExecutorService IMAGE_IO =
            java.util.concurrent.Executors.newFixedThreadPool(3, r -> new Thread(r, "telegyou-image-cache"));

    public static int bundled(String key) {
        if (key == null) return 0;
        switch (key) {
            case "end_2026": return org.telegram.messenger.R.drawable.telegyou_badge_end_2026;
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

    // Both 512px tiles have 54px of transparent space above and below the glyph.
    static void fitTile(ImageView icon, String key) {
        float scale = "owner".equals(key) || "tester".equals(key) ? 1.2f : 1f;
        icon.setScaleX(scale);
        icon.setScaleY(scale);
    }

    public static boolean preferBundled(String key) {
        return bundled(key)!=0;
    }

    public static void load(Context context, String key, String url, ImageView target, int maxPixels) {
        if (context == null || target == null) return;
        target.setTag(null);
        int local = bundled(key);
        if (local != 0) target.setImageResource(local);
        if (preferBundled(key) || url == null || !url.startsWith("https://")) return;
        final String resolvedUrl = TelegyouEdgeClient.rewriteAssetUrl(url);
        final String cacheKey = "art2:" + key + ":" + resolvedUrl + ":" + Math.max(96, maxPixels);
        target.setTag(cacheKey);
        final Context app = context.getApplicationContext();
        Bitmap bitmap = MEMORY.get(cacheKey);
        if (bitmap != null && !bitmap.isRecycled()) target.setImageBitmap(bitmap);
        synchronized (LOADING) {
            ArrayList<WeakReference<ImageView>> waiting = LOADING.get(cacheKey);
            if (waiting != null) {
                for (int i = waiting.size() - 1; i >= 0; i--) {
                    ImageView view = waiting.get(i).get();
                    if (view == target) return;
                    if (view == null) waiting.remove(i);
                }
                waiting.add(new WeakReference<>(target));
                return;
            }
            waiting = new ArrayList<>();
            waiting.add(new WeakReference<>(target));
            LOADING.put(cacheKey, waiting);
        }
        final int targetPixels = Math.max(96, maxPixels);
        IMAGE_IO.execute(() -> {
            HttpURLConnection connection = null;
            Bitmap loaded = null;
            File temp = null;
            try {
                if (resolvedUrl.contains("/assets/banners/")) {
                    loaded=MEMORY.get(cacheKey);
                    if(loaded!=null&&!loaded.isRecycled())return;
                    StringBuilder name=new StringBuilder();
                    for(byte b:java.security.MessageDigest.getInstance("SHA-256").digest(key.getBytes("UTF-8")))
                        name.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
                    try(InputStream localArt=app.getAssets().open("telegyou/gallery/"+name+".webp")){
                        loaded=BitmapFactory.decodeStream(localArt);
                        if(loaded!=null){MEMORY.put(cacheKey,loaded);return;}
                    }catch(java.io.IOException missing){ /* Try disk and CDN for other posts. */ }
                }
                File file = cacheFile(app, cacheKey);
                temp = new File(file.getAbsolutePath() + ".tmp");
                loaded = MEMORY.get(cacheKey);
                if (loaded == null || loaded.isRecycled()) {
                    loaded = file.isFile() ? decode(file, targetPixels) : null;
                    if (loaded != null) MEMORY.put(cacheKey, loaded);
                }
                long age = System.currentTimeMillis() - file.lastModified();
                if (loaded != null && age >= 0 && age < 86400000L) return;
                if (TelegyouEdgeClient.quotaPaused() && resolvedUrl.startsWith(TelegyouEdgeClient.edgeBaseUrl()+"/")) return;
                connection = (HttpURLConnection) new URL(resolvedUrl).openConnection();
                connection.setInstanceFollowRedirects(false);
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
                Bitmap fresh = decode(temp, targetPixels);
                if (fresh == null) throw new java.io.IOException("Invalid image");
                loaded = fresh;
                if (!temp.renameTo(file)) {
                    temp.delete();
                    throw new java.io.IOException("Unable to cache image");
                }
                MEMORY.put(cacheKey, loaded);
            } catch (Throwable ignored) {
                if (temp != null) temp.delete();
            } finally {
                if (connection != null) connection.disconnect();

                final Bitmap result = loaded;
                org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
                    ArrayList<WeakReference<ImageView>> waiting;
                    synchronized (LOADING) { waiting = LOADING.remove(cacheKey); }
                    if (waiting == null) return;
                    for (WeakReference<ImageView> ref : waiting) {
                        ImageView view = ref.get();
                        if (view != null && cacheKey.equals(view.getTag())) {
                            if(result!=null)view.setImageBitmap(result);
                            else if(resolvedUrl.contains("/assets/banners/"))view.setVisibility(android.view.View.GONE);
                        }
                    }
                });
            }
        });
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
