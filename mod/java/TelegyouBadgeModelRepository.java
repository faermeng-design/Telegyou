package org.telegram.ui;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.os.Build;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

/**
 * Dedicated disk cache and downloader for interactive 3D GLB badge models.
 * Directory structure: cache/telegyou/badge_models/
 * Guarantees atomic temp-file writes, glTF 2.0 binary header & SHA-256 integrity checks,
 * preservation of prior working versions during updates, LRU size pruning, and non-blocking execution.
 */
public final class TelegyouBadgeModelRepository {
    public static final int ERROR_NONE = 0;
    public static final int ERROR_NO_INTERNET = 1;
    public static final int ERROR_SERVER = 2;
    public static final int ERROR_INVALID_MODEL = 3;

    private static final String USER_AGENT = "Telegyou/1.0 (Android)";
    private static final long MAX_SINGLE_MODEL_BYTES = 20L * 1024L * 1024L;
    private static final long MAX_TOTAL_CACHE_BYTES = 32L * 1024L * 1024L;
    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int READ_TIMEOUT_MS = 25_000;

    private static final ExecutorService IO_EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "telegyou-badge3d-repo");
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });

    private static final Object INFLIGHT_LOCK = new Object();
    private static final Map<String, InflightJob> INFLIGHT = new HashMap<>();

    public interface Callback {
        void onSuccess(File glbFile, boolean fromCache);
        void onError(int errorType, String debugReason);
    }

    public static final class RequestHandle {
        private final AtomicBoolean cancelled = new AtomicBoolean(false);
        private volatile Callback callback;

        RequestHandle(Callback callback) {
            this.callback = callback;
        }

        public void cancel() {
            cancelled.set(true);
            callback = null;
        }

        public boolean isCancelled() {
            return cancelled.get();
        }

        void deliverSuccess(final File file, final boolean fromCache) {
            if (cancelled.get()) return;
            final Callback cb = callback;
            if (cb == null) return;
            AndroidUtilities.runOnUIThread(() -> {
                if (!cancelled.get()) {
                    Callback active = callback;
                    if (active != null) active.onSuccess(file, fromCache);
                }
            });
        }

        void deliverError(final int errorType, final String reason) {
            if (cancelled.get()) return;
            final Callback cb = callback;
            if (cb == null) return;
            AndroidUtilities.runOnUIThread(() -> {
                if (!cancelled.get()) {
                    Callback active = callback;
                    if (active != null) active.onError(errorType, reason);
                }
            });
        }
    }

    private static final class InflightJob {
        final List<RequestHandle> waiters = new ArrayList<>();
        volatile HttpURLConnection connection;
    }

    private TelegyouBadgeModelRepository() {}

    public static File cacheDir(Context context) {
        Context app = context != null && context.getApplicationContext() != null
                ? context.getApplicationContext() : ApplicationLoader.applicationContext;
        File dir = new File(new File(app.getCacheDir(), "telegyou"), "badge_models");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    public static boolean isNetworkAvailable(Context context) {
        try {
            Context app = context != null && context.getApplicationContext() != null
                    ? context.getApplicationContext() : ApplicationLoader.applicationContext;
            if (app == null) return false;
            ConnectivityManager cm = (ConnectivityManager) app.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            if (Build.VERSION.SDK_INT >= 23) {
                Network net = cm.getActiveNetwork();
                if (net == null) return false;
                NetworkCapabilities caps = cm.getNetworkCapabilities(net);
                if (caps == null) return false;
                return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
            } else {
                NetworkInfo info = cm.getActiveNetworkInfo();
                return info != null && info.isConnected();
            }
        } catch (Throwable t) {
            return true;
        }
    }

    /**
     * Lightweight O(1) directory check used before deciding whether an offline tap can open from cache.
     * Full glTF binary & SHA-256 verification still runs asynchronously off the main thread.
     */
    public static boolean hasCandidateCachedFile(Context context, String badgeKey) {
        if (badgeKey == null || badgeKey.isEmpty()) return false;
        try {
            File dir = cacheDir(context);
            String prefix = TelegyouBadgeModelConfig.sanitizeToken(badgeKey) + "_";
            File[] files = dir.listFiles();
            if (files == null) return false;
            for (File f : files) {
                String name = f.getName();
                if (f.isFile() && name.startsWith(prefix) && name.endsWith(".glb") && f.length() >= 28L) {
                    return true;
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    /**
     * Asynchronously validates any locally cached GLB for this badge without performing network I/O.
     */
    public static RequestHandle checkLocalCacheOnly(
            final Context context,
            final TelegyouBadgeModelConfig.Spec spec,
            final Callback callback) {
        final RequestHandle handle = new RequestHandle(callback);
        if (spec == null) {
            handle.deliverError(ERROR_INVALID_MODEL, "missing_spec");
            return handle;
        }
        final Context app = context != null && context.getApplicationContext() != null
                ? context.getApplicationContext() : ApplicationLoader.applicationContext;
        IO_EXEC.execute(() -> {
            if (handle.isCancelled()) return;
            File cached = findValidCachedFile(app, spec, true);
            if (cached != null) {
                cached.setLastModified(System.currentTimeMillis());
                handle.deliverSuccess(cached, true);
            } else {
                handle.deliverError(ERROR_NO_INTERNET, "cache_miss_offline");
            }
        });
        return handle;
    }

    /**
     * Resolves a validated GLB model from local disk cache or downloads it atomically from the server.
     * If a working cached model exists, returns it immediately without blocking on network;
     * if the server specifies a newer version, updates asynchronously in the background while keeping
     * the previous working file until the new download passes integrity checks.
     */
    public static RequestHandle obtainModel(
            final Context context,
            final TelegyouBadgeModelConfig.Spec spec,
            final Callback callback) {
        final RequestHandle handle = new RequestHandle(callback);
        if (spec == null || spec.modelUrl == null || !spec.modelUrl.startsWith("https://")) {
            handle.deliverError(ERROR_INVALID_MODEL, "invalid_spec");
            return handle;
        }
        final Context app = context != null && context.getApplicationContext() != null
                ? context.getApplicationContext() : ApplicationLoader.applicationContext;

        IO_EXEC.execute(() -> {
            if (handle.isCancelled()) return;

            // 1. Check exact version match in cache first.
            File exactCached = findExactValidCachedFile(app, spec);
            if (exactCached != null) {
                exactCached.setLastModified(System.currentTimeMillis());
                handle.deliverSuccess(exactCached, true);
                // Refresh catalog snapshot asynchronously for future version updates.
                TelegyouEdgeClient.ensureBadgesLoaded();
                return;
            }

            // 2. Keep a reference to any older working cached model (do NOT delete it before update succeeds).
            File fallbackWorking = findFallbackValidCachedFile(app, spec.badgeKey);

            if (!isNetworkAvailable(app)) {
                if (fallbackWorking != null) {
                    fallbackWorking.setLastModified(System.currentTimeMillis());
                    handle.deliverSuccess(fallbackWorking, true);
                } else {
                    handle.deliverError(ERROR_NO_INTERNET, "offline_no_cache");
                }
                return;
            }

            // If we already have an older working version on disk, serve it immediately and update in background!
            if (fallbackWorking != null) {
                fallbackWorking.setLastModified(System.currentTimeMillis());
                handle.deliverSuccess(fallbackWorking, true);
                enqueueDownload(app, spec, new RequestHandle(null), fallbackWorking);
                return;
            }

            enqueueDownload(app, spec, handle, null);
        });
        return handle;
    }

    private static void enqueueDownload(
            final Context app,
            final TelegyouBadgeModelConfig.Spec spec,
            final RequestHandle handle,
            final File fallbackOnFailure) {
        final String jobKey = spec.badgeKey + "::" + spec.version + "::" + spec.modelUrl;
        final InflightJob job;
        synchronized (INFLIGHT_LOCK) {
            InflightJob existing = INFLIGHT.get(jobKey);
            if (existing != null) {
                existing.waiters.add(handle);
                return;
            }
            job = new InflightJob();
            job.waiters.add(handle);
            INFLIGHT.put(jobKey, job);
        }

        new Thread(() -> {
            File dir = cacheDir(app);
            String safeKey = TelegyouBadgeModelConfig.sanitizeToken(spec.badgeKey);
            String safeVer = TelegyouBadgeModelConfig.sanitizeToken(spec.version);
            File targetFile = new File(dir, safeKey + "_" + safeVer + ".glb");
            File tempFile = new File(dir, safeKey + "_" + safeVer + "_" + System.nanoTime() + ".glb.part");

            File downloadedFile = null;
            int errType = ERROR_SERVER;
            String errReason = "";
            HttpURLConnection conn = null;

            try {
                boolean allCancelled;
                synchronized (INFLIGHT_LOCK) {
                    allCancelled = areAllWaitersCancelled(job);
                }
                if (allCancelled) {
                    return;
                }

                conn = (HttpURLConnection) new URL(spec.modelUrl).openConnection();
                job.connection = conn;
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
                conn.setReadTimeout(READ_TIMEOUT_MS);
                conn.setUseCaches(true);
                conn.setRequestProperty("User-Agent", USER_AGENT);
                conn.setRequestProperty("Accept", "model/gltf-binary, application/octet-stream;q=0.9, */*;q=0.8");

                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    throw new IOException("HTTP " + code);
                }

                long declaredLen = conn.getContentLengthLong();
                if (declaredLen > MAX_SINGLE_MODEL_BYTES) {
                    throw new IOException("Model exceeds size cap: " + declaredLen);
                }

                String etag = conn.getHeaderField("ETag");
                if (etag == null) etag = "";

                try (InputStream in = conn.getInputStream();
                     FileOutputStream out = new FileOutputStream(tempFile)) {
                    byte[] buf = new byte[16 * 1024];
                    long total = 0L;
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        total += n;
                        if (total > MAX_SINGLE_MODEL_BYTES) {
                            throw new IOException("Model stream exceeded size cap");
                        }
                        out.write(buf, 0, n);
                    }
                    out.flush();
                    try { out.getFD().sync(); } catch (Throwable ignored) {}
                    if (declaredLen > 0 && total != declaredLen) {
                        throw new IOException("Incomplete download " + total + "/" + declaredLen);
                    }
                }

                String computedSha = validateGlbAndComputeSha256(tempFile, spec.sha256);
                if (computedSha == null) {
                    errType = ERROR_SERVER;
                    throw new IOException("Downloaded GLB failed binary or SHA-256 integrity validation");
                }

                synchronized (TelegyouBadgeModelRepository.class) {
                    if (targetFile.exists() && !targetFile.delete()) {
                        File stale = new File(dir, targetFile.getName() + ".old");
                        stale.delete();
                        targetFile.renameTo(stale);
                        stale.delete();
                    }
                    if (!tempFile.renameTo(targetFile)) {
                        copyFile(tempFile, targetFile);
                        tempFile.delete();
                    }
                    targetFile.setLastModified(System.currentTimeMillis());
                    writeMetadata(dir, safeKey, safeVer, targetFile.getName(), computedSha, etag, targetFile.length());
                    cleanupOldVersionsAndEnforceQuota(dir, safeKey, targetFile);
                }

                downloadedFile = targetFile;
            } catch (Throwable t) {
                FileLog.e(t);
                tempFile.delete();
                errReason = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
                if (!isNetworkAvailable(app) || isOfflineException(t, app)) {
                    errType = ERROR_NO_INTERNET;
                } else {
                    errType = ERROR_SERVER;
                }
            } finally {
                if (conn != null) {
                    try { conn.disconnect(); } catch (Throwable ignored) {}
                }
                tempFile.delete();
            }

            List<RequestHandle> waiters;
            synchronized (INFLIGHT_LOCK) {
                INFLIGHT.remove(jobKey);
                waiters = new ArrayList<>(job.waiters);
            }

            if (downloadedFile != null && downloadedFile.isFile()) {
                for (RequestHandle w : waiters) {
                    w.deliverSuccess(downloadedFile, false);
                }
            } else if (fallbackOnFailure != null && fallbackOnFailure.isFile()) {
                for (RequestHandle w : waiters) {
                    w.deliverSuccess(fallbackOnFailure, true);
                }
            } else {
                for (RequestHandle w : waiters) {
                    w.deliverError(errType, errReason);
                }
            }
        }, "telegyou-badge3d-dl").start();
    }

    private static boolean areAllWaitersCancelled(InflightJob job) {
        if (job.waiters.isEmpty()) return false;
        for (RequestHandle h : job.waiters) {
            if (!h.isCancelled()) return false;
        }
        return true;
    }

    private static boolean isOfflineException(Throwable t, Context app) {
        if (!isNetworkAvailable(app)) return true;
        if (t instanceof UnknownHostException || t instanceof NoRouteToHostException) {
            return !isNetworkAvailable(app);
        }
        if (t instanceof ConnectException || t instanceof SocketTimeoutException) {
            return !isNetworkAvailable(app);
        }
        return false;
    }

    private static File findExactValidCachedFile(Context app, TelegyouBadgeModelConfig.Spec spec) {
        File dir = cacheDir(app);
        String safeKey = TelegyouBadgeModelConfig.sanitizeToken(spec.badgeKey);
        String safeVer = TelegyouBadgeModelConfig.sanitizeToken(spec.version);
        File candidate = new File(dir, safeKey + "_" + safeVer + ".glb");
        if (TelegyouPersonalGoal.KEY.equals(spec.badgeKey) && "v1".equals(spec.version)
                && !candidate.isFile()) {
            File tmp = null;
            try {
                tmp = File.createTempFile("million-", ".tmp", dir);
                try (InputStream in = app.getAssets().open("telegyou/badge3d/million_messages_v1.glb");
                     FileOutputStream out = new FileOutputStream(tmp)) {
                    byte[] buffer = new byte[16384];
                    int n;
                    while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
                }
                if (validateGlbAndComputeSha256(tmp, spec.sha256) != null) tmp.renameTo(candidate);
            } catch (IOException ignored) {
                // The standard downloader remains available.
            } finally {
                if (tmp != null) tmp.delete();
            }
        }
        if (!candidate.isFile()) return null;
        String sha = validateGlbAndComputeSha256(candidate, spec.sha256);
        if (sha == null) {
            // Corrupted cached file: remove so it cannot cause WebGL failure or block fresh download.
            candidate.delete();
            return null;
        }
        return candidate;
    }

    private static File findValidCachedFile(Context app, TelegyouBadgeModelConfig.Spec spec, boolean allowOlderVersion) {
        File exact = findExactValidCachedFile(app, spec);
        if (exact != null) return exact;
        return allowOlderVersion ? findFallbackValidCachedFile(app, spec.badgeKey) : null;
    }

    private static File findFallbackValidCachedFile(Context app, String badgeKey) {
        File dir = cacheDir(app);
        String safeKey = TelegyouBadgeModelConfig.sanitizeToken(badgeKey);
        String prefix = safeKey + "_";
        File[] files = dir.listFiles();
        if (files == null || files.length == 0) return null;
        Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        for (File f : files) {
            String name = f.getName();
            if (!f.isFile() || !name.startsWith(prefix) || !name.endsWith(".glb")) continue;
            if (validateGlbAndComputeSha256(f, "") != null) {
                return f;
            } else {
                f.delete();
            }
        }
        return null;
    }

    /**
     * Strictly verifies glTF 2.0 binary container magic ('glTF'), version (2), declared total byte length,
     * JSON chunk header, and optional expected SHA-256 hex digest.
     * Returns lowercase hex SHA-256 on success, or null if truncated/corrupted.
     */
    public static String validateGlbAndComputeSha256(File file, String expectedSha256) {
        if (file == null || !file.isFile()) return null;
        long fileLen = file.length();
        if (fileLen < 28L || fileLen > MAX_SINGLE_MODEL_BYTES) return null;

        try (FileInputStream in = new FileInputStream(file)) {
            byte[] header = new byte[20];
            int read = 0;
            while (read < 20) {
                int r = in.read(header, read, 20 - read);
                if (r < 0) return null;
                read += r;
            }
            // Magic 'glTF' = 0x67, 0x6C, 0x54, 0x46
            if (header[0] != 0x67 || header[1] != 0x6C || header[2] != 0x54 || header[3] != 0x46) {
                return null;
            }
            long version = readUint32LE(header, 4);
            long declaredTotal = readUint32LE(header, 8);
            long chunk0Len = readUint32LE(header, 12);
            long chunk0Type = readUint32LE(header, 16);
            // Version 2, exact length match, non-empty JSON chunk (0x4E4F534A == "JSON")
            if (version != 2L || declaredTotal != fileLen || chunk0Len <= 0L || 20L + chunk0Len > fileLen || chunk0Type != 0x4E4F534AL) {
                return null;
            }

            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(header, 0, 20);
            byte[] buf = new byte[16 * 1024];
            long totalHashed = 20L;
            int n;
            while ((n = in.read(buf)) > 0) {
                md.update(buf, 0, n);
                totalHashed += n;
            }
            if (totalHashed != fileLen) return null;

            byte[] digest = md.digest();
            StringBuilder sb = new StringBuilder(64);
            for (byte b : digest) {
                sb.append(String.format(Locale.US, "%02x", b & 0xFF));
            }
            String actualSha = sb.toString();
            if (expectedSha256 != null && !expectedSha256.isEmpty()
                    && !actualSha.equalsIgnoreCase(expectedSha256.trim())) {
                return null;
            }
            return actualSha;
        } catch (Throwable t) {
            return null;
        }
    }

    private static long readUint32LE(byte[] b, int off) {
        return ((b[off] & 0xFFL))
                | ((b[off + 1] & 0xFFL) << 8)
                | ((b[off + 2] & 0xFFL) << 16)
                | ((b[off + 3] & 0xFFL) << 24);
    }

    private static void writeMetadata(
            File dir, String safeKey, String safeVer, String fileName, String sha256, String etag, long sizeBytes) {
        File metaFile = new File(dir, safeKey + ".meta.json");
        File tempMeta = new File(dir, safeKey + ".meta.json.tmp");
        try {
            JSONObject meta = new JSONObject();
            meta.put("badge_key", safeKey);
            meta.put("version", safeVer);
            meta.put("file_name", fileName);
            meta.put("sha256", sha256);
            meta.put("etag", etag == null ? "" : etag);
            meta.put("size_bytes", sizeBytes);
            meta.put("updated_at", System.currentTimeMillis());
            byte[] bytes = meta.toString().getBytes("UTF-8");
            try (FileOutputStream out = new FileOutputStream(tempMeta)) {
                out.write(bytes);
                out.flush();
            }
            if (metaFile.exists()) metaFile.delete();
            if (!tempMeta.renameTo(metaFile)) {
                tempMeta.delete();
            }
        } catch (Throwable ignored) {
            tempMeta.delete();
        }
    }

    private static void cleanupOldVersionsAndEnforceQuota(File dir, String safeKey, File keepFile) {
        try {
            File[] files = dir.listFiles();
            if (files == null) return;

            long now = System.currentTimeMillis();
            String prefix = safeKey + "_";
            List<File> remainingModels = new ArrayList<>();
            long totalBytes = 0L;

            for (File f : files) {
                if (!f.isFile()) continue;
                String name = f.getName();
                if (name.endsWith(".part") || name.endsWith(".tmp") || name.endsWith(".old")) {
                    if (now - f.lastModified() > 120_000L) {
                        f.delete();
                    }
                    continue;
                }
                if (name.startsWith(prefix) && name.endsWith(".glb") && !f.equals(keepFile)) {
                    f.delete();
                    continue;
                }
                if (name.endsWith(".glb")) {
                    remainingModels.add(f);
                    totalBytes += f.length();
                }
            }

            if (totalBytes > MAX_TOTAL_CACHE_BYTES && remainingModels.size() > 1) {
                remainingModels.sort(Comparator.comparingLong(File::lastModified));
                for (File f : remainingModels) {
                    if (totalBytes <= MAX_TOTAL_CACHE_BYTES) break;
                    if (f.equals(keepFile)) continue;
                    long len = f.length();
                    if (f.delete()) {
                        totalBytes -= len;
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void copyFile(File src, File dst) throws IOException {
        try (FileInputStream in = new FileInputStream(src);
             FileOutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            out.flush();
        }
    }
}
