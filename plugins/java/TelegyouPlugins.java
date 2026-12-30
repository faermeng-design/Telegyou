package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;

/**
 * Telegyou + плагины: управление файлами плагинов.
 * Система плагинов и формат .plugin - функция exteraGram (exteraSquad),
 * github.com/exteraSquad/exteraGram, GPL-3.0.
 */
public class TelegyouPlugins {

    public static final String CREDIT = "Плагины — функция exteraGram (exteraSquad), github.com/exteraSquad/exteraGram";

    public static class Info {
        public String file, id, name, author, version, description, icon, error;
        public boolean enabled;
    }

    private static final ArrayList<Info> list = new ArrayList<>();
    private static volatile boolean loading;
    private static volatile boolean hasActivePlugins;
    private static int pendingReloads;
    private static String engine = "";
    private static String lastError = "";

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("telegyou_plugins", Context.MODE_PRIVATE);
    }

    public static File folder() {
        File f = new File(ApplicationLoader.applicationContext.getFilesDir(), "plugins");
        if (!f.exists()) {
            f.mkdirs();
        }
        return f;
    }

    private static Method bridge(String name, Class<?>... types) throws Exception {
        Class<?> c = Class.forName("org.telegram.messenger.TelegyouPython");
        return c.getMethod(name, types);
    }

    public static synchronized ArrayList<Info> getList() {
        return new ArrayList<>(list);
    }

    public static String engine() {
        return engine;
    }

    public static String lastError() {
        return lastError;
    }

    public static boolean isLoading() {
        return loading;
    }

    /** Общий выключатель всех плагинов. */
    public static boolean masterOn() {
        return prefs().getBoolean("master", false);
    }

    public static void setMaster(boolean on) {
        prefs().edit().putBoolean("master", on).apply();
    }

    /** Показывали ли предупреждение про дизайн. */
    public static boolean warned() {
        return prefs().getBoolean("design_warned", false);
    }

    public static void setWarned() {
        prefs().edit().putBoolean("design_warned", true).apply();
    }

    public static boolean safeMode() {
        return prefs().getBoolean("safe_mode", false);
    }

    public static boolean canRun() {
        return masterOn() && !safeMode();
    }

    public static void setSafeMode(boolean safe) {
        prefs().edit().putBoolean("safe_mode", safe).apply();
        if (!safe) lastError = "";
    }

    /** Запуск при старте приложения: с небольшой задержкой и защитой от цикла крашей. */
    private static boolean started;

    public static synchronized void startAsync() {
        if (started) return;
        started = true;
        try {
            if (prefs().getBoolean("loading_crash_guard", false)) {
                prefs().edit().putBoolean("safe_mode", true).putBoolean("loading_crash_guard", false).commit();
                lastError = "Плагины остановлены после сбоя при прошлом запуске";
            }
            JSONArray saved = new JSONArray(prefs().getString("inventory", "[]"));
            synchronized (TelegyouPlugins.class) {
                list.clear();
                File root = folder().getCanonicalFile();
                String rootPath = root.getPath() + File.separator;
                for (int i = 0; i < saved.length(); i++) {
                    JSONObject o = saved.optJSONObject(i);
                    if (o == null) continue;
                    Info p = new Info();
                    p.file = o.optString("file");
                    if (p.file.isEmpty() || p.file.contains("..")) continue;
                    File stored = new File(root, p.file).getCanonicalFile();
                    if (!stored.getPath().startsWith(rootPath) || !stored.exists()) continue;
                    p.id = o.optString("id");
                    p.name = o.optString("name");
                    p.author = o.optString("author");
                    p.version = o.optString("version");
                    p.description = o.optString("description");
                    p.icon = o.optString("icon");
                    p.error = o.optString("error");
                    p.enabled = false;
                    list.add(p);
                }
                com.exteragram.messenger.plugins.PluginsController.getInstance().refresh();
            }
            String[] files = folder().list();
            if (files == null || files.length == 0 || !canRun()) return;
        } catch (Throwable t) {
            lastError = "Не удалось восстановить список плагинов";
            FileLog.e(t);
            return;
        }
        reloadAsync(null);
    }

    // Serialize lifecycle callbacks with loading and teardown, off the UI thread.
    private static final java.util.concurrent.ExecutorService worker =
            java.util.concurrent.Executors.newSingleThreadExecutor(r -> new Thread(r, "telegyou-plugins"));
    private static volatile String currentEvent;

    public static void probeHook(java.util.function.Consumer<String> callback) {
        worker.execute(() -> {
            String result;
            try {
                if (!canRun()) throw new IllegalStateException("Plugins disabled");
                result = Boolean.TRUE.equals(bridge("probeHook").invoke(null)) ? "" : "Hook/unhook failed";
            } catch (Throwable error) {
                Throwable cause = error.getCause() == null ? error : error.getCause();
                result = cause.toString();
            }
            final String detail = result;
            AndroidUtilities.runOnUIThread(() -> callback.accept(detail));
        });
    }

    public static void onAppEvent(String event) {
        currentEvent = event;
        if (!loading && !hasActivePlugins) return;
        worker.execute(() -> deliverEvent(event));
    }

    private static void deliverEvent(String event) {
        if (event == null || !hasActivePlugins || !canRun()) return;
        try {
            bridge("appEvent", Context.class, String.class)
                    .invoke(null, ApplicationLoader.applicationContext, event);
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    public static synchronized void reloadAsync(final Runnable done) {
        loading = true;
        pendingReloads++;
        worker.execute(() -> {
            try {
                reloadNow();
            } finally {
                synchronized (TelegyouPlugins.class) {
                    loading = --pendingReloads > 0;
                }
                if (!loading) {
                    deliverEvent(currentEvent);
                    AndroidUtilities.runOnUIThread(() -> {
                        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.pluginsUpdated);
                        org.telegram.ui.ActionBar.BaseFragment host = org.telegram.ui.LaunchActivity.getSafeLastFragment();
                        if (host instanceof org.telegram.ui.TelegyouPluginsFragment) {
                            ((org.telegram.ui.TelegyouPluginsFragment) host).refreshPlugins();
                        }
                    });
                }
                if (done != null) AndroidUtilities.runOnUIThread(done);
            }
        });
    }

    private static void reloadNow() {
        ArrayList<Info> out = new ArrayList<>();
        boolean active = false;
        boolean failed = false;
        hasActivePlugins = false;
        final boolean run = canRun();
        try {
            if (run && !prefs().edit().putBoolean("loading_crash_guard", true).commit()) {
                throw new IllegalStateException("Cannot persist plugin recovery marker");
            }
            Context c = ApplicationLoader.applicationContext;
            engine = (String) bridge("engineInfo", Context.class).invoke(null, c);
            String disabled = run ? prefs().getString("disabled", "[]") : "[\"*\"]";
            String json = (String) bridge("loadAll", Context.class, String.class, String.class)
                    .invoke(null, c, folder().getAbsolutePath(), disabled);
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Info p = new Info();
                p.file = o.optString("file");
                p.id = o.optString("id");
                p.name = o.optString("name");
                p.author = o.optString("author");
                p.version = o.optString("version");
                p.description = o.optString("description");
                p.icon = o.optString("icon");
                p.error = o.optString("error");
                p.enabled = o.optBoolean("enabled");
                out.add(p);
                active |= p.enabled;
                failed |= !p.error.isEmpty() && !isDisabled(p.id);
            }
            SharedPreferences.Editor saved = prefs().edit().putString("inventory", json)
                    .putBoolean("loading_crash_guard", false);
            if (run && failed && !active) {
                saved.putBoolean("safe_mode", true);
                lastError = "Плагины остановлены после ошибки загрузки";
            } else if (!safeMode()) {
                lastError = "";
            }
            saved.commit();
        } catch (Throwable t) {
            Throwable r = t.getCause() != null ? t.getCause() : t;
            lastError = r.getClass().getSimpleName() + ": " + r.getMessage();
            FileLog.e(t);
            try {
                prefs().edit().putBoolean("safe_mode", true).putBoolean("loading_crash_guard", false).commit();
            } catch (Throwable ignored) {
            }
            synchronized (TelegyouPlugins.class) {
                for (Info p : list) p.enabled = false;
                hasActivePlugins = false;
                com.exteragram.messenger.plugins.PluginsController.getInstance().refresh();
            }
            return;
        }
        synchronized (TelegyouPlugins.class) {
            list.clear();
            list.addAll(out);
            hasActivePlugins = active;
            com.exteragram.messenger.plugins.PluginsController.getInstance().refresh();
        }
    }

    public static boolean isDisabled(String id) {
        try {
            JSONArray a = new JSONArray(prefs().getString("disabled", "[]"));
            for (int i = 0; i < a.length(); i++) {
                if (id.equals(a.optString(i))) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static void setEnabled(String id, boolean enabled) {
        try {
            JSONArray a = new JSONArray(prefs().getString("disabled", "[]"));
            JSONArray b = new JSONArray();
            for (int i = 0; i < a.length(); i++) {
                if (!id.equals(a.optString(i))) {
                    b.put(a.optString(i));
                }
            }
            if (!enabled) {
                b.put(id);
            }
            prefs().edit().putString("disabled", b.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    public static boolean delete(String file) {
        if (file == null || file.contains("..")) {
            return false;
        }
        if (file.startsWith("ElyxPlugins/") && file.indexOf('/', 12) < 0) {
            return deleteTree(new File(folder(), file));
        }
        if (file.contains("/")) {
            return false;
        }
        return new File(folder(), file).delete();
    }

    private static boolean deleteTree(File f) {
        File[] kids = f.listFiles();
        if (kids != null) {
            for (File k : kids) {
                deleteTree(k);
            }
        }
        return f.delete();
    }

    private static final long MAX_SIZE = 8L * 1024 * 1024;

    static boolean isArchive(String name) {
        String n = name.toLowerCase(java.util.Locale.ROOT);
        return n.endsWith(".elyx") || n.endsWith(".eaf") || n.endsWith(".zip");
    }

    /** Все поддерживаемые виды: .plugin, .py, .elyx, .eaf и zip-архивы с плагинами. */
    public static boolean isSupported(String name) {
        if (name == null) {
            return false;
        }
        String n = name.toLowerCase(java.util.Locale.ROOT);
        return n.endsWith(".plugin") || n.endsWith(".py") || isArchive(n);
    }

    /** Убрать BOM в начале .plugin/.py (exteraGram требует файл без BOM). */
    private static void stripBom(File f) {
        try {
            byte[] head = new byte[3];
            java.io.FileInputStream in = new java.io.FileInputStream(f);
            int n = in.read(head);
            in.close();
            if (n == 3 && (head[0] & 0xFF) == 0xEF && (head[1] & 0xFF) == 0xBB && (head[2] & 0xFF) == 0xBF) {
                byte[] all = new byte[(int) f.length()];
                java.io.DataInputStream d = new java.io.DataInputStream(new java.io.FileInputStream(f));
                d.readFully(all);
                d.close();
                OutputStream o = new FileOutputStream(f);
                o.write(all, 3, all.length - 3);
                o.close();
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean hasEntry(File dir, int depth) {
        if (dir == null || !dir.isDirectory()) {
            return false;
        }
        for (String n : new String[]{"refmap.yaml", "refmap.yml", "refmap.json", "main.py", "main.pyc"}) {
            if (new File(dir, n).exists()) {
                return true;
            }
        }
        File[] kids = dir.listFiles();
        if (depth > 0 && kids != null && kids.length == 1 && kids[0].isDirectory()) {
            return hasEntry(kids[0], depth - 1);
        }
        return false;
    }

    /** Найти файлы .plugin/.py в распакованном zip (до 2 уровней вложенности). */
    private static void collectPlugins(File dir, int depth, ArrayList<File> out) {
        File[] kids = dir.listFiles();
        if (kids == null) {
            return;
        }
        for (File k : kids) {
            String n = k.getName().toLowerCase(java.util.Locale.ROOT);
            if (k.isDirectory()) {
                if (depth > 0 && !n.startsWith("__macosx")) {
                    collectPlugins(k, depth - 1, out);
                }
            } else if (n.endsWith(".plugin") || n.endsWith(".py")) {
                out.add(k);
            }
        }
    }

    /** Распаковка архива .elyx/.eaf в ElyxPlugins/<имя>/ с защитой от выхода за папку. */
    private static boolean unzip(File zip, File dst) {
        long total = 0;
        try {
            String root = dst.getCanonicalPath() + File.separator;
            try (java.util.zip.ZipInputStream z = new java.util.zip.ZipInputStream(new java.io.FileInputStream(zip))) {
                java.util.zip.ZipEntry e;
                byte[] buf = new byte[8192];
                int count = 0;
                while ((e = z.getNextEntry()) != null) {
                    if (++count > 2000) {
                        throw new java.io.IOException("too many files");
                    }
                    File out = new File(dst, e.getName());
                    if (!out.getCanonicalPath().startsWith(root)) {
                        throw new java.io.IOException("bad path " + e.getName());
                    }
                    if (e.isDirectory()) {
                        out.mkdirs();
                        continue;
                    }
                    out.getParentFile().mkdirs();
                    try (OutputStream o = new FileOutputStream(out)) {
                        int n;
                        while ((n = z.read(buf)) > 0) {
                            total += n;
                            if (total > 64L * 1024 * 1024) {
                                throw new java.io.IOException("archive too big");
                            }
                            o.write(buf, 0, n);
                        }
                    }
                }
            }
            return true;
        } catch (Throwable t) {
            FileLog.e(t);
            deleteTree(dst);
            return false;
        }
    }

    /** Копирует выбранный файл в папку плагинов. Возвращает имя файла или null. */
    public static String install(Context c, Uri uri) {
        return install(c, uri, null, "Из файла");
    }

    /** Установка: из выбора файла (uri) или из чата Telegram (file). */
    public static String install(Context c, Uri uri, File file, String source) {
        return install(c, uri, file, source, null);
    }

    /** displayName — настоящее имя файла (в кэше Telegram файл может называться иначе). */
    public static synchronized String install(Context c, Uri uri, File file, String source, String displayName) {
        String name = displayName != null && displayName.length() > 0 ? displayName : (file != null ? file.getName() : null);
        if (uri != null) try {
            Cursor cur = c.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (cur != null) {
                if (cur.moveToFirst()) {
                    name = cur.getString(0);
                }
                cur.close();
            }
        } catch (Throwable ignored) {
        }
        if (name == null && uri != null) {
            name = uri.getLastPathSegment();
        }
        if (name == null) {
            return null;
        }
        name = name.replaceAll("[^A-Za-z0-9._-]", "_");
        // расширение в нижнем регистре: X.PLUGIN -> X.plugin
        int dot = name.indexOf('.');
        if (dot > 0) {
            name = name.substring(0, dot) + name.substring(dot).toLowerCase(java.util.Locale.ROOT);
        }
        if (!isSupported(name)) {
            return null;
        }
        final boolean archive = isArchive(name);
        File target;
        try {
            target = File.createTempFile("incoming-", ".tmp", folder());
        } catch (java.io.IOException e) {
            FileLog.e(e);
            return null;
        }
        try (InputStream in = file != null ? new java.io.FileInputStream(file) : c.getContentResolver().openInputStream(uri);
             OutputStream out = new FileOutputStream(target)) {
            if (in == null) {
                target.delete();
                return null;
            }
            byte[] buf = new byte[8192];
            int n;
            long total = 0;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > MAX_SIZE) {
                    throw new java.io.IOException("too big");
                }
                out.write(buf, 0, n);
            }
            out.close();
            if (archive) {
                String dir = name.replaceAll("(\\.zip)$", "").replaceAll("\\.(elyx|eaf)$", "");
                if (dir.isEmpty() || dir.equals(".") || dir.equals("..")) {
                    throw new java.io.IOException("Invalid bundle name");
                }
                File dst = new File(folder(), "unpack-" + java.util.UUID.randomUUID());
                if (!dst.mkdir()) throw new java.io.IOException("Cannot stage bundle");
                boolean ok = unzip(target, dst);
                target.delete();
                if (!ok) {
                    return null;
                }
                if (hasEntry(dst, 2)) {
                    File bundles = new File(folder(), "ElyxPlugins");
                    bundles.mkdirs();
                    File installed = new File(bundles, dir);
                    File backup = new File(folder(), "backup-" + java.util.UUID.randomUUID());
                    if (installed.exists() && !installed.renameTo(backup)) {
                        deleteTree(dst);
                        return null;
                    }
                    if (!dst.renameTo(installed)) {
                        if (backup.exists() && !backup.renameTo(installed)) {
                            FileLog.e("Failed to restore plugin " + dir);
                        }
                        deleteTree(dst);
                        return null;
                    }
                    deleteTree(backup);
                    remember("ElyxPlugins/" + dir, source);
                    return "ElyxPlugins/" + dir;
                }
                // обычный zip: внутри файлы .plugin/.py — ставим каждый как отдельный плагин
                ArrayList<File> found = new ArrayList<>();
                collectPlugins(dst, 2, found);
                String first = null;
                for (File pf : found) {
                    String pn = pf.getName().replaceAll("[^A-Za-z0-9._-]", "_");
                    File to = new File(folder(), pn);
                    if (pf.renameTo(to)) {
                        stripBom(to);
                        remember(pn, source);
                        if (first == null) {
                            first = pn;
                        }
                    }
                }
                deleteTree(dst);
                return first;
            }
            stripBom(target);
            if (!target.renameTo(new File(folder(), name))) throw new java.io.IOException("Cannot install plugin");
            remember(name, source);
            return name;
        } catch (Throwable t) {
            target.delete();
            FileLog.e(t);
            return null;
        }
    }

    private static void remember(String file, String source) {
        prefs().edit().putString("src_" + file, source).putLong("time_" + file, System.currentTimeMillis()).apply();
    }

    public static String source(String file) {
        return prefs().getString("src_" + file, "");
    }

    public static long installedAt(String file) {
        long t = prefs().getLong("time_" + file, 0);
        if (t == 0) {
            t = new File(folder(), file).lastModified();
        }
        return t;
    }

    private static long sizeOf(File f) {
        if (f.isDirectory()) {
            long n = 0;
            File[] kids = f.listFiles();
            if (kids != null) {
                for (File k : kids) {
                    n += sizeOf(k);
                }
            }
            return n;
        }
        return f.length();
    }

    public static String sizeText(String file) {
        long b = sizeOf(new File(folder(), file));
        if (b < 1024 * 1024) {
            return String.format(java.util.Locale.US, "%.1f KB", b / 1024f);
        }
        return String.format(java.util.Locale.US, "%.2f MB", b / 1048576f);
    }

    public static boolean isPluginName(String name) {
        return isSupported(name);
    }

    /** Установка по ссылке (прямая ссылка на файл, ссылки GitHub /blob/ превращаются в raw). */
    public static void installFromUrl(final Context c, final String link, final Runnable done) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                String result = null;
                String err = null;
                File tmp = null;
                try {
                    String u = link.trim();
                    if (!u.startsWith("http://") && !u.startsWith("https://")) {
                        u = "https://" + u;
                    }
                    java.util.regex.Matcher gm = java.util.regex.Pattern.compile("^https?://github\\.com/([^/]+)/([^/]+)/blob/(.+)$").matcher(u);
                    if (gm.find()) {
                        u = "https://raw.githubusercontent.com/" + gm.group(1) + "/" + gm.group(2) + "/" + gm.group(3);
                    }
                    java.net.HttpURLConnection con = (java.net.HttpURLConnection) new java.net.URL(u).openConnection();
                    con.setConnectTimeout(15000);
                    con.setReadTimeout(20000);
                    con.setInstanceFollowRedirects(true);
                    int code = con.getResponseCode();
                    if (code != 200) {
                        throw new java.io.IOException("HTTP " + code);
                    }
                    String name = null;
                    String cd = con.getHeaderField("Content-Disposition");
                    if (cd != null) {
                        java.util.regex.Matcher m = java.util.regex.Pattern.compile("filename\\*?=(?:UTF-8'')?\"?([^\";]+)").matcher(cd);
                        if (m.find()) {
                            name = java.net.URLDecoder.decode(m.group(1), "UTF-8");
                        }
                    }
                    if (name == null) {
                        String path = con.getURL().getPath();
                        name = path.substring(path.lastIndexOf('/') + 1);
                        name = java.net.URLDecoder.decode(name, "UTF-8");
                    }
                    if (!isSupported(name)) {
                        throw new java.io.IOException(TelegyouLang.t("по ссылке не файл плагина") + " (" + name + ")");
                    }
                    File dir = new File(ApplicationLoader.applicationContext.getCacheDir(), "plugin_dl");
                    dir.mkdirs();
                    tmp = new File(dir, name.replaceAll("[^A-Za-z0-9._-]", "_"));
                    InputStream in = con.getInputStream();
                    OutputStream out = new FileOutputStream(tmp);
                    byte[] buf = new byte[8192];
                    int n;
                    long total = 0;
                    while ((n = in.read(buf)) > 0) {
                        total += n;
                        if (total > MAX_SIZE) {
                            out.close();
                            in.close();
                            throw new java.io.IOException(TelegyouLang.t("файл больше 8 МБ"));
                        }
                        out.write(buf, 0, n);
                    }
                    out.close();
                    in.close();
                    // Keep the download inert until the user confirms installation.
                    File stagedDir = folder();
                    File staged = new File(stagedDir, ".temp_" + tmp.getName());
                    if (staged.exists()) staged.delete();
                    if (!tmp.renameTo(staged)) throw new java.io.IOException("Cannot stage plugin download");
                    result = staged.getName();
                    tmp = null;
                } catch (Throwable t) {
                    err = t.getMessage();
                    FileLog.e(t);
                } finally {
                    if (tmp != null) {
                        tmp.delete();
                    }
                }
                final String fr = result;
                final String fe = err;
                AndroidUtilities.runOnUIThread(new Runnable() {
                    @Override
                    public void run() {
                        if (fr == null) {
                            try { android.widget.Toast.makeText(c, TelegyouLang.t("Ошибка: ") + fe, android.widget.Toast.LENGTH_LONG).show(); } catch (Throwable ignored) {}
                            if (done != null) done.run();
                            return;
                        }
                        final File staged = new File(folder(), fr);
                        org.telegram.ui.ActionBar.AlertDialog.Builder confirm = new org.telegram.ui.ActionBar.AlertDialog.Builder(c);
                        confirm.setTitle(TelegyouLang.t("Подтвердите установку"));
                        confirm.setMessage(staged.getName().replaceFirst("^\\.temp_", "") + "\n\n"
                                + TelegyouLang.t("Плагин получит доступ к данным приложения. Установить и запустить его?"));
                        confirm.setNegativeButton(LocaleController.getString(R.string.Cancel), (d, which) -> {
                            staged.delete();
                            if (done != null) done.run();
                        });
                        confirm.setPositiveButton(TelegyouLang.t("Установить"), (d, which) -> {
                            String displayName = staged.getName().replaceFirst("^\\.temp_", "");
                            String installed = install(c, null, staged, TelegyouLang.t("По ссылке"), displayName);
                            staged.delete();
                            if (installed != null && masterOn()) reloadAsync(done);
                            else if (done != null) done.run();
                        });
                        confirm.show();
                    }
                });
            }
        }, "telegyou-plugin-dl").start();
    }

    /** Нажали на файл плагина в чате: спросить и установить. */
    public static void offerInstall(final android.app.Activity a, final File f, final String name) {
        String meta = "";
        try {
            if (name.toLowerCase().endsWith(".plugin") || name.toLowerCase().endsWith(".py")) {
                String txt = new String(readHead(f), "UTF-8");
                for (String k : new String[]{"__name__", "__version__", "__author__", "__description__"}) {
                    java.util.regex.Matcher m = java.util.regex.Pattern.compile("^" + k + "\\s*=\\s*[\"'](.*?)[\"']", java.util.regex.Pattern.MULTILINE).matcher(txt);
                    if (m.find()) {
                        meta += k.replace("_", "") + ": " + m.group(1) + "\n";
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        org.telegram.ui.ActionBar.AlertDialog.Builder b = new org.telegram.ui.ActionBar.AlertDialog.Builder(a);
        b.setTitle(TelegyouLang.t("Установить плагин?"));
        b.setMessage(name + "\n" + String.format(java.util.Locale.US, "%.1f KB", f.length() / 1024f) + "\n\n" + meta + "\n" + TelegyouLang.t("Плагины — разработка команды exteraGram. Ставьте только плагины от тех, кому доверяете."));
        b.setPositiveButton(TelegyouLang.t(masterOn() ? "Установить" : "Установить и включить"), new org.telegram.ui.ActionBar.AlertDialog.OnButtonClickListener() {
            @Override
            public void onClick(org.telegram.ui.ActionBar.AlertDialog d, int w) {
                String r = install(a, null, f, TelegyouLang.t("Из чата Telegram"), name);
                if (r != null) {
                    if (!masterOn()) {
                        setMaster(true);
                    }
                    reloadAsync(() -> showInstallResult(a, r));
                } else {
                    android.widget.Toast.makeText(a, TelegyouLang.t("Не удалось установить"), android.widget.Toast.LENGTH_LONG).show();
                }
            }
        });
        b.setNegativeButton(TelegyouLang.t("Отмена"), null);
        b.show();
    }

    public static void showInstallResult(Context context, String file) {
        String message = lastError();
        for (Info plugin : getList()) {
            if (!file.equals(plugin.file)) continue;
            if (plugin.enabled && canRun()) message = TelegyouLang.t("Установлен и включён: ") + plugin.name;
            else if (!plugin.error.isEmpty()) message = plugin.error;
            else if (safeMode()) message = "Плагин установлен. Включён безопасный режим.";
            else message = "Плагин установлен, но выключен.";
            break;
        }
        if (message.isEmpty()) message = "Плагин не загружен. Проверьте журнал.";
        android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show();
    }

    private static byte[] readHead(File f) throws Exception {
        java.io.FileInputStream in = new java.io.FileInputStream(f);
        byte[] buf = new byte[(int) Math.min(f.length(), 65536)];
        int n = in.read(buf);
        in.close();
        return n <= 0 ? new byte[0] : java.util.Arrays.copyOf(buf, n);
    }

    /** Поделиться плагином (архивы .elyx упаковываются обратно в zip). */
    public static void share(android.app.Activity a, Info p) {
        try {
            File src = new File(folder(), p.file);
            File dir = new File(a.getFilesDir(), "cache");
            dir.mkdirs();
            File out;
            if (src.isDirectory()) {
                out = new File(dir, src.getName() + ".elyx");
                java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(new FileOutputStream(out));
                zipDir(z, src, "");
                z.close();
            } else {
                out = new File(dir, src.getName());
                InputStream in = new java.io.FileInputStream(src);
                OutputStream o = new FileOutputStream(out);
                byte[] b = new byte[8192];
                int n;
                while ((n = in.read(b)) > 0) {
                    o.write(b, 0, n);
                }
                in.close();
                o.close();
            }
            Uri uri = androidx.core.content.FileProvider.getUriForFile(a, ApplicationLoader.getApplicationId() + ".provider", out);
            android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_SEND);
            i.setType("application/octet-stream");
            i.putExtra(android.content.Intent.EXTRA_STREAM, uri);
            i.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
            a.startActivity(android.content.Intent.createChooser(i, p.name));
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private static void zipDir(java.util.zip.ZipOutputStream z, File dir, String prefix) throws Exception {
        File[] kids = dir.listFiles();
        if (kids == null) {
            return;
        }
        byte[] b = new byte[8192];
        for (File k : kids) {
            if (k.isDirectory()) {
                zipDir(z, k, prefix + k.getName() + "/");
            } else {
                z.putNextEntry(new java.util.zip.ZipEntry(prefix + k.getName()));
                InputStream in = new java.io.FileInputStream(k);
                int n;
                while ((n = in.read(b)) > 0) {
                    z.write(b, 0, n);
                }
                in.close();
                z.closeEntry();
            }
        }
    }

    /** Настройки плагина (create_settings) в виде JSON. */
    public static String settingsJson(String id, String path) {
        try {
            return (String) bridge("settings", Context.class, String.class, String.class).invoke(null, ApplicationLoader.applicationContext, id, path);
        } catch (Throwable t) {
            FileLog.e(t);
            return "[{\"type\":\"text\",\"red\":true,\"text\":" + JSONObject.quote(detail(t)) + "}]";
        }
    }

    private static String detail(Throwable t) {
        Throwable cause = t.getCause() == null ? t : t.getCause();
        return cause.toString();
    }

    public static JSONObject pluginStatus(String id) {
        if (canRun() && !loading && hasActivePlugins) {
            try {
                return new JSONObject((String) bridge("pluginStatus", Context.class, String.class)
                    .invoke(null, ApplicationLoader.applicationContext, id));
            } catch (Throwable failure) { FileLog.e(failure); }
        }
        return new JSONObject();
    }

    public static void managerAction(String id, String action) {
        if (!canRun() || loading || !hasActivePlugins) return;
        try {
            bridge("managerAction", Context.class, String.class, String.class)
                .invoke(null, ApplicationLoader.applicationContext, id, action);
        } catch (Throwable failure) { showFailure(failure); }
    }

    private static void showFailure(Throwable failure) {
        FileLog.e(failure);
        AndroidUtilities.runOnUIThread(() -> android.widget.Toast.makeText(
                ApplicationLoader.applicationContext, detail(failure), android.widget.Toast.LENGTH_LONG).show());
    }

    public static void setSetting(String id, String path, String key, String jsonValue) {
        try {
            bridge("setSetting", Context.class, String.class, String.class, String.class, String.class).invoke(null, ApplicationLoader.applicationContext, id, path, key, jsonValue);
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    public static void clickSetting(String id, String path, int index, android.view.View view, boolean longClick) {
        if (!canRun() || loading) return;
        try {
            bridge("click", Context.class, String.class, String.class, int.class, android.view.View.class, boolean.class)
                .invoke(null, ApplicationLoader.applicationContext, id, path, index, view, longClick);
        } catch (Throwable t) { showFailure(t); }
    }

    public static boolean openCatalogItem(String engine, String id) {
        if (engine == null || !canRun()) return false;
        try {
            return Boolean.TRUE.equals(bridge("openCatalogItem", Context.class, String.class, String.class)
                    .invoke(null, ApplicationLoader.applicationContext, engine, id));
        } catch (Throwable t) {
            FileLog.e(t);
            return false;
        }
    }

    public static String logs() {
        try {
            return (String) bridge("logs", Context.class).invoke(null, ApplicationLoader.applicationContext);
        } catch (Throwable t) {
            return "";
        }
    }

    public static class MenuItem {
        public String pluginId;
        public String itemId;
        public String text;
        public String subtext;
        public String menuType;
        public boolean longClick;
        public int priority;
    }

    private static volatile Method eventBridge;
    private static final ThreadLocal<Boolean> dispatching = new ThreadLocal<>();

    private static volatile boolean networkEvents = true;
    public static void requireNetworkEvents(boolean enabled) { networkEvents = enabled; }

    private static void dispatch(String kind, String name, int account, Object[] pair) {
        if (Boolean.TRUE.equals(dispatching.get())) return;
        dispatching.set(true);
        try {
            Method m = eventBridge;
            if (m == null) eventBridge = m = bridge("event", Context.class, String.class, String.class, int.class, Object[].class);
            m.invoke(null, ApplicationLoader.applicationContext, kind, name, account, pair);
        } catch (Throwable t) {
            FileLog.e(t);
        } finally {
            dispatching.remove();
        }
    }

    public static <T> T event(String kind, String name, int account, T value, Class<T> type) {
        if ((!networkEvents && !"send_message".equals(kind)) || !hasActivePlugins || loading || !canRun() || value == null) return value;
        Object[] pair = {value, null};
        dispatch(kind, name, account, pair);
        return pair[0] == null || type.isInstance(pair[0]) ? type.cast(pair[0]) : value;
    }

    public static Object[] response(String name, int account, org.telegram.tgnet.TLObject value, org.telegram.tgnet.TLRPC.TL_error error) {
        Object[] pair = {value, error};
        if (networkEvents && hasActivePlugins && !loading && canRun()) dispatch("post_request", name, account, pair);
        if ((pair[0] == null || pair[0] instanceof org.telegram.tgnet.TLObject)
                && (pair[1] == null || pair[1] instanceof org.telegram.tgnet.TLRPC.TL_error)
                && (pair[0] != null || pair[1] != null)) return pair;
        return new Object[]{value, error};
    }

    public static ArrayList<MenuItem> getMenuItems(String menuType, java.util.Map<String, Object> data) {
        ArrayList<MenuItem> out = new ArrayList<>();
        if (!canRun()) {
            return out;
        }
        try {
            String raw = (String) bridge("getMenuItems", Context.class, String.class, java.util.Map.class)
                    .invoke(null, ApplicationLoader.applicationContext, menuType, data);
            JSONArray arr = new JSONArray(raw != null ? raw : "[]");
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                MenuItem item = new MenuItem();
                item.pluginId = o.optString("plugin_id", "");
                item.itemId = o.optString("item_id", "");
                item.text = o.optString("text", "");
                item.subtext = o.optString("subtext", "");
                item.menuType = o.optString("menu_type", "");
                item.longClick = o.optBoolean("long_click");
                item.priority = o.optInt("priority", 0);
                if (item.text.length() > 0) {
                    out.add(item);
                }
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
        return out;
    }

    public static String invokeMenuItem(String pluginId, String itemId, java.util.Map<String, Object> data, boolean longClick) {
        try {
            String raw = (String) bridge("invokeMenuItem", Context.class, String.class, String.class, java.util.Map.class, boolean.class)
                    .invoke(null, ApplicationLoader.applicationContext, pluginId, itemId, data, longClick);
            if (raw != null && raw.length() > 0) {
                org.json.JSONObject o = new org.json.JSONObject(raw);
                if (!o.optBoolean("ok", true)) {
                    return o.optString("error", "error");
                }
            }
            return null;
        } catch (Throwable t) {
            FileLog.e(t);
            return t.getMessage();
        }
    }

    /** Добавить пункты меню плагинов (MESSAGE_CONTEXT_MENU) в контекстное меню сообщения. */
    public static void addChatMenuItems(
            final org.telegram.ui.ChatActivity fragment,
            final Context c,
            final org.telegram.ui.ActionBar.ActionBarPopupWindow.ActionBarPopupWindowLayout popupLayout,
            final org.telegram.ui.ActionBar.Theme.ResourcesProvider resourceProvider,
            final MessageObject selectedObject,
            final Runnable closeMenu) {
        if (!hasActivePlugins || !canRun() || c == null || popupLayout == null || selectedObject == null) {
            return;
        }
        try {
            final java.util.HashMap<String, Object> ctx = new java.util.HashMap<>();
            ctx.put("message", selectedObject);
            ctx.put("account", selectedObject.currentAccount);
            ctx.put("context", c);
            ctx.put("fragment", fragment);
            if (fragment.getCurrentUser() != null) {
                ctx.put("user", fragment.getCurrentUser());
                ctx.put("userId", fragment.getCurrentUser().id);
            }
            if (fragment.getCurrentChat() != null) {
                ctx.put("chat", fragment.getCurrentChat());
                ctx.put("chatId", fragment.getCurrentChat().id);
            }
            ctx.put("message_id", selectedObject.getId());
            ctx.put("dialog_id", selectedObject.getDialogId());
            ctx.put("text", selectedObject.messageText != null ? selectedObject.messageText.toString() : "");
            if (selectedObject.messageOwner != null && selectedObject.messageOwner.from_id != null) {
                ctx.put("sender_id", MessageObject.getPeerId(selectedObject.messageOwner.from_id));
            }
            ArrayList<MenuItem> items = getMenuItems("MESSAGE_CONTEXT_MENU", ctx);
            for (int i = 0; i < items.size(); i++) {
                final MenuItem item = items.get(i);
                org.telegram.ui.ActionBar.ActionBarMenuSubItem cell = new org.telegram.ui.ActionBar.ActionBarMenuSubItem(c, i == 0, i == items.size() - 1, resourceProvider);
                cell.setTextAndIcon(item.text, R.drawable.settings_plugins);
                if (item.subtext != null && item.subtext.length() > 0) {
                    cell.setSubtext(item.subtext);
                }
                cell.setOnClickListener(v -> runMenuAction(c, item, ctx, false, closeMenu));
                if (item.longClick) {
                    cell.setOnLongClickListener(v -> {
                        runMenuAction(c, item, ctx, true, closeMenu);
                        return true;
                    });
                }
                popupLayout.addView(cell, org.telegram.ui.Components.LayoutHelper.createLinear(org.telegram.ui.Components.LayoutHelper.MATCH_PARENT, 48));
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private static void runMenuAction(Context context, MenuItem item, java.util.Map<String, Object> data,
                                      boolean longClick, Runnable closeMenu) {
        if (closeMenu != null) closeMenu.run();
        String err = invokeMenuItem(item.pluginId, item.itemId, data, longClick);
        if (err != null && !err.isEmpty()) {
            android.widget.Toast.makeText(context, err, android.widget.Toast.LENGTH_SHORT).show();
        }
    }
    private static java.util.HashMap<String, Object> menuContext(org.telegram.ui.ActionBar.BaseFragment host) {
        java.util.HashMap<String, Object> data = new java.util.HashMap<>();
        data.put("account", host.getCurrentAccount());
        data.put("context", host.getParentActivity());
        data.put("fragment", host);
        return data;
    }

    public static void populateMain(org.telegram.ui.DialogsActivity host, org.telegram.ui.Components.ItemOptions options) {
        if (!hasActivePlugins || loading || !canRun() || host.getParentActivity() == null) return;
        java.util.HashMap<String, Object> data = menuContext(host);
        // Telegram's tabbed layout has no drawer, so both groups live in the main menu.
        for (String type : new String[]{"MAIN_MENU", "DRAWER_MENU"}) {
            for (MenuItem item : getMenuItems(type, data)) {
                options.add(R.drawable.settings_plugins, item.text, item.subtext.isEmpty() ? null : item.subtext,
                    () -> runMenuAction(host.getParentActivity(), item, data, false, null));
            }
        }
    }

    public static void populateActions(org.telegram.ui.ActionBar.BaseFragment host,
            org.telegram.ui.ActionBar.ActionBarMenuItem menu, String type, long dialogId,
            ArrayList<android.view.View> rows) {
        for (android.view.View row : rows) {
            if (row.getParent() instanceof android.view.ViewGroup) {
                ((android.view.ViewGroup) row.getParent()).removeView(row);
            }
        }
        rows.clear();
        Context c = host.getParentActivity();
        if (!hasActivePlugins || loading || !canRun() || c == null) return;
        java.util.HashMap<String, Object> data = menuContext(host);
        data.put("dialog_id", dialogId);
        if (DialogObject.isUserDialog(dialogId)) {
            data.put("userId", dialogId);
            data.put("user", host.getMessagesController().getUser(dialogId));
            data.put("userFull", host.getMessagesController().getUserFull(dialogId));
        } else if (DialogObject.isChatDialog(dialogId)) {
            data.put("chatId", -dialogId);
            data.put("chat", host.getMessagesController().getChat(-dialogId));
            data.put("chatFull", host.getMessagesController().getChatFull(-dialogId));
        }
        data.values().removeAll(java.util.Collections.singleton(null));
        for (MenuItem item : getMenuItems(type, data)) {
            org.telegram.ui.ActionBar.ActionBarMenuSubItem cell =
                new org.telegram.ui.ActionBar.ActionBarMenuSubItem(c, false, false, host.getResourceProvider());
            cell.setTextAndIcon(item.text, R.drawable.settings_plugins);
            if (!item.subtext.isEmpty()) cell.setSubtext(item.subtext);
            cell.setOnClickListener(v -> runMenuAction(c, item, data, false, menu::closeSubMenu));
            if (item.longClick) cell.setOnLongClickListener(v -> {
                runMenuAction(c, item, data, true, menu::closeSubMenu);
                return true;
            });
            menu.addSubItem(cell, android.view.ViewGroup.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(48));
            rows.add(cell);
        }
    }
}
