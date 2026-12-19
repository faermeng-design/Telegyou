package org.telegram.messenger;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.SQLite.SQLiteCursor;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;

/**
 * Telegyou: архив удалённых сообщений.
 * Копия текста и уже скачанных файлов хранится отдельно от базы Telegram,
 * поэтому не пропадает при очистке кэша или перезагрузке чатов.
 */
public class TelegyouDeletedArchive {

    private static final long MAX_FILE = 100L * 1024 * 1024;
    private static final long MAX_TOTAL = 1536L * 1024 * 1024;
    private static final int MAX_LINES = 5000;
    private static final Object lock = new Object();
    private static java.util.HashSet<String> keys;

    private static String keyOf(JSONObject o) {
        String base = o.optInt("acc") + "_" + o.optLong("dialog") + "_" + o.optInt("mid");
        return o.optInt("edited", 0) != 0 ? base + "_e_" + o.optLong("deleted_at") : base;
    }

    public static File dir() {
        File d = new File(ApplicationLoader.applicationContext.getFilesDir(), "telegyou_deleted");
        if (!d.exists()) {
            d.mkdirs();
        }
        return d;
    }

    private static File file() {
        return new File(dir(), "archive.jsonl");
    }

    private static String mediaKind(TLRPC.Message m) {
        try {
            if (m.media == null || m.media instanceof TLRPC.TL_messageMediaEmpty) {
                return "";
            }
            if (m.media instanceof TLRPC.TL_messageMediaPhoto) {
                return "photo";
            }
            if (MessageObject.isRoundVideoMessage(m)) {
                return "round";
            }
            if (MessageObject.isVoiceMessage(m)) {
                return "voice";
            }
            if (MessageObject.isStickerMessage(m)) {
                return "sticker";
            }
            if (MessageObject.isGifMessage(m)) {
                return "gif";
            }
            if (MessageObject.isVideoMessage(m)) {
                return "video";
            }
            if (MessageObject.isMusicMessage(m)) {
                return "music";
            }
            if (m.media instanceof TLRPC.TL_messageMediaDocument) {
                return "file";
            }
            return "other";
        } catch (Throwable t) {
            return "other";
        }
    }

    public static String nameOf(int account, long id) {
        try {
            MessagesController mc = MessagesController.getInstance(account);
            if (id > 0) {
                TLRPC.User u = mc.getUser(id);
                return u == null ? "" : UserObject.getUserName(u);
            } else if (id < 0) {
                TLRPC.Chat c = mc.getChat(-id);
                return c == null ? "" : c.title;
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    /** Вызывается из обработки удалений (в том числе в фоне и из push). */
    public static void save(final int account, final long channelId, ArrayList<Integer> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        final ArrayList<Integer> list = new ArrayList<>(ids);
        final MessagesStorage storage = MessagesStorage.getInstance(account);
        storage.getStorageQueue().postRunnable(() -> {
            final ArrayList<JSONObject> rows = new ArrayList<>();
            final ArrayList<File> sources = new ArrayList<>();
            long self = UserConfig.getInstance(account).clientUserId;
            for (Integer mid : list) {
                if (mid == null) {
                    continue;
                }
                SQLiteCursor cursor = null;
                try {
                    if (channelId != 0) {
                        cursor = storage.getDatabase().queryFinalized("SELECT data, uid FROM messages_v2 WHERE uid = " + (-channelId) + " AND mid = " + mid);
                    } else {
                        cursor = storage.getDatabase().queryFinalized("SELECT data, uid FROM messages_v2 WHERE mid = " + mid);
                    }
                    while (cursor.next()) {
                        NativeByteBuffer data = cursor.byteBufferValue(0);
                        if (data == null) {
                            continue;
                        }
                        TLRPC.Message m = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false);
                        if (m != null) {
                            m.readAttachPath(data, self);
                        }
                        data.reuse();
                        if (m == null) {
                            continue;
                        }
                        if (channelId == 0 && m.peer_id != null && m.peer_id.channel_id != 0) {
                            continue;
                        }
                        long dialog = cursor.longValue(1);
                        long from = MessageObject.getFromChatId(m);
                        JSONObject o = new JSONObject();
                        o.put("acc", account);
                        o.put("dialog", dialog);
                        o.put("kind", kindOf(account, dialog, m));
                        o.put("mid", m.id);
                        o.put("from", from);
                        o.put("from_name", nameOf(account, from));
                        try {
                            TLRPC.User me = MessagesController.getInstance(account).getUser(UserConfig.getInstance(account).clientUserId);
                            o.put("acc_name", me == null ? String.valueOf(account) : UserObject.getUserName(me));
                        } catch (Throwable e2) {
                            o.put("acc_name", String.valueOf(account));
                        }
                        o.put("chat_name", nameOf(account, dialog));
                        o.put("date", m.date);
                        o.put("deleted_at", System.currentTimeMillis() / 1000L);
                        o.put("text", m.message == null ? "" : m.message);
                        o.put("media", mediaKind(m));
                        File src = null;
                        try {
                            if (m.media != null) {
                                src = FileLoader.getInstance(account).getPathToMessage(m);
                                if (src == null || !src.exists() || src.length() == 0) {
                                    src = m.attachPath != null && m.attachPath.length() > 0 ? new File(m.attachPath) : null;
                                }
                                if (src != null && (!src.exists() || src.length() == 0 || src.length() > MAX_FILE)) {
                                    src = null;
                                }
                            }
                        } catch (Throwable ignored) {
                            src = null;
                        }
                        rows.add(o);
                        sources.add(src);
                        break;
                    }
                } catch (Throwable t) {
                    FileLog.e(t);
                } finally {
                    if (cursor != null) {
                        cursor.dispose();
                    }
                }
            }
            if (!rows.isEmpty()) {
                Utilities.globalQueue.postRunnable(() -> write(rows, sources));
            }
        });
    }

    /** Вызывается при изменении сообщения (в том числе в фоне). */
    public static void saveEdited(final int account, final TLRPC.Message m, final String oldText) {
        if (m == null || m.out) {
            return;
        }
        final String newText = m.message == null ? "" : m.message;
        final String prevText = oldText == null ? "" : oldText;
        if (newText.equals(prevText)) {
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            try {
                long dialog = MessageObject.getDialogId(m);
                long from = MessageObject.getFromChatId(m);
                EditHistory.record(dialog, m.id, prevText, m.date, newText, m.edit_date != 0 ? m.edit_date : (int) (System.currentTimeMillis() / 1000L));
                JSONObject o = new JSONObject();
                o.put("acc", account);
                o.put("dialog", dialog);
                o.put("kind", kindOf(account, dialog, m));
                o.put("mid", m.id);
                o.put("from", from);
                o.put("from_name", nameOf(account, from));
                try {
                    TLRPC.User me = MessagesController.getInstance(account).getUser(UserConfig.getInstance(account).clientUserId);
                    o.put("acc_name", me == null ? String.valueOf(account) : UserObject.getUserName(me));
                } catch (Throwable e2) {
                    o.put("acc_name", String.valueOf(account));
                }
                o.put("chat_name", nameOf(account, dialog));
                o.put("date", m.date);
                o.put("deleted_at", m.edit_date != 0 ? m.edit_date : System.currentTimeMillis() / 1000L);
                o.put("edited", 1);
                o.put("text", TelegyouLang.t("Было") + ": " + prevText + "\n" + TelegyouLang.t("Стало") + ": " + newText);
                o.put("media", mediaKind(m));
                ArrayList<JSONObject> rows = new ArrayList<>(1);
                rows.add(o);
                ArrayList<File> sources = new ArrayList<>(1);
                sources.add(null);
                write(rows, sources);
            } catch (Throwable t) {
                FileLog.e(t);
            }
        });
    }

    // ----- детальные настройки: что сохранять / о чём уведомлять / чаты-исключения -----
    public static final int KIND_PRIVATE = 0, KIND_GROUP = 1, KIND_CHANNEL = 2;
    public static volatile int configVersion = 1;

    private static android.content.SharedPreferences sp() {
        return ApplicationLoader.applicationContext.getSharedPreferences("telegyou_theme", android.content.Context.MODE_PRIVATE);
    }

    private static String kindKey(String what, boolean edit, int kind) {
        return what + (edit ? "_e_" : "_d_") + kind;
    }

    public static int kindOf(int account, long dialog) {
        return kindOf(account, dialog, null);
    }

    public static int kindOf(int account, long dialog, TLRPC.Message m) {
        try {
            if (dialog > 0 || DialogObject.isEncryptedDialog(dialog)) {
                return KIND_PRIVATE;
            }
            TLRPC.Chat c = MessagesController.getInstance(account).getChat(-dialog);
            if (c == null && android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) {
                try {
                    c = MessagesStorage.getInstance(account).getChatSync(-dialog);
                } catch (Throwable ignored) {
                }
            }
            if (c != null) {
                return (ChatObject.isChannel(c) && !c.megagroup) ? KIND_CHANNEL : KIND_GROUP;
            }
            if (m != null && m.post) {
                return KIND_CHANNEL;
            }
            return KIND_GROUP;
        } catch (Throwable t) {
            return KIND_PRIVATE;
        }
    }

    public static boolean saveOn(boolean edit, int kind) {
        try {
            return sp().getBoolean(kindKey("arch_save", edit, kind), true);
        } catch (Throwable t) {
            return true;
        }
    }

    public static void setSaveOn(boolean edit, int kind, boolean on) {
        try {
            sp().edit().putBoolean(kindKey("arch_save", edit, kind), on).apply();
            configVersion++;
        } catch (Throwable ignored) {
        }
    }

    public static boolean notifyOn(boolean edit, int kind) {
        try {
            return sp().getBoolean(kindKey("arch_notify", edit, kind), true);
        } catch (Throwable t) {
            return true;
        }
    }

    public static void setNotifyOn(boolean edit, int kind, boolean on) {
        try {
            sp().edit().putBoolean(kindKey("arch_notify", edit, kind), on).apply();
            configVersion++;
        } catch (Throwable ignored) {
        }
    }

    /** Чат, из которого всегда приходят уведомления (даже при выключенной функции). */
    public static boolean chatForced(long dialog) {
        try {
            return sp().getStringSet("arch_forced", new java.util.HashSet<String>()).contains(String.valueOf(dialog));
        } catch (Throwable t) {
            return false;
        }
    }

    public static void setChatForced(long dialog, boolean on) {
        setChatForced(UserConfig.selectedAccount, dialog, on);
    }

    public static void setChatForced(int account, long dialog, boolean on) {
        try {
            android.content.SharedPreferences p = sp();
            java.util.HashSet<String> set = new java.util.HashSet<>(p.getStringSet("arch_forced", new java.util.HashSet<String>()));
            android.content.SharedPreferences.Editor ed = p.edit();
            String nameKey = "arch_forced_name_" + dialog;
            if (on) {
                set.add(String.valueOf(dialog));
                String title = nameOf(account, dialog);
                if (title != null && !title.isEmpty()) {
                    ed.putString(nameKey, title);
                }
            } else {
                set.remove(String.valueOf(dialog));
                ed.remove(nameKey);
            }
            ed.putStringSet("arch_forced", set).apply();
            configVersion++;
        } catch (Throwable ignored) {
        }
    }

    public static ArrayList<Long> forcedChats() {
        ArrayList<Long> out = new ArrayList<>();
        try {
            for (String x : sp().getStringSet("arch_forced", new java.util.HashSet<String>())) {
                try {
                    out.add(Long.parseLong(x));
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    public static boolean toggleChatForced(long dialog) {
        return toggleChatForced(UserConfig.selectedAccount, dialog);
    }

    public static boolean toggleChatForced(int account, long dialog) {
        boolean now = !chatForced(dialog);
        setChatForced(account, dialog, now);
        return now;
    }

    public static String forcedChatTitle(int account, long dialog) {
        try {
            String n = nameOf(account, dialog);
            String nameKey = "arch_forced_name_" + dialog;
            if (n != null && !n.isEmpty()) {
                if (sp().getString(nameKey, "").isEmpty()) {
                    sp().edit().putString(nameKey, n).apply();
                }
                return n;
            }
            String cached = sp().getString(nameKey, "");
            if (cached != null && !cached.isEmpty()) {
                return cached;
            }
        } catch (Throwable ignored) {
        }
        return "ID " + dialog;
    }

    public static JSONObject settingsJson(int account) {
        JSONObject o = new JSONObject();
        try {
            o.put("notify", notifyEnabled());
            JSONArray sd = new JSONArray();
            JSONArray se = new JSONArray();
            JSONArray nd = new JSONArray();
            JSONArray ne = new JSONArray();
            for (int k = 0; k < 3; k++) {
                sd.put(saveOn(false, k));
                se.put(saveOn(true, k));
                nd.put(notifyOn(false, k));
                ne.put(notifyOn(true, k));
            }
            o.put("save_d", sd);
            o.put("save_e", se);
            o.put("notify_d", nd);
            o.put("notify_e", ne);
            JSONArray fc = new JSONArray();
            for (Long id : forcedChats()) {
                if (id == null) {
                    continue;
                }
                JSONObject item = new JSONObject();
                item.put("id", String.valueOf(id));
                item.put("title", forcedChatTitle(account, id));
                item.put("kind", kindOf(account, id));
                fc.put(item);
            }
            o.put("forced", fc);
        } catch (Throwable ignored) {
        }
        return o;
    }

    public static boolean notifyEnabled() {
        try {
            return ApplicationLoader.applicationContext
                    .getSharedPreferences("telegyou_theme", android.content.Context.MODE_PRIVATE)
                    .getBoolean("archive_notify", false);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void setNotifyEnabled(boolean on) {
        try {
            ApplicationLoader.applicationContext
                    .getSharedPreferences("telegyou_theme", android.content.Context.MODE_PRIVATE)
                    .edit().putBoolean("archive_notify", on).apply();
            configVersion++;
        } catch (Throwable ignored) {
        }
    }

    private static void notifyEvent(JSONObject o) {
        try {
            android.content.Context ctx = ApplicationLoader.applicationContext;
            if (ctx == null) {
                return;
            }
            android.app.NotificationManager nm = (android.app.NotificationManager) ctx.getSystemService(android.content.Context.NOTIFICATION_SERVICE);
            if (nm == null) {
                return;
            }
            String chId = "telegyou_archive";
            if (android.os.Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(chId) == null) {
                android.app.NotificationChannel ch = new android.app.NotificationChannel(
                        chId, TelegyouLang.t("Архив удалённых и изменений"), android.app.NotificationManager.IMPORTANCE_HIGH);
                nm.createNotificationChannel(ch);
            }
            boolean isEdit = o.optInt("edited", 0) != 0;
            String who = o.optString("from_name");
            if (who.isEmpty()) {
                who = o.optString("chat_name");
            }
            String acc = o.optString("acc_name");
            String title = TelegyouLang.t(isEdit ? "Сообщение изменено" : "Сообщение удалено")
                    + (who.isEmpty() ? "" : " · " + who);
            String body = o.optString("text");
            if (body.isEmpty()) {
                String media = o.optString("media");
                body = media.isEmpty() ? "..." : "[" + media + "]";
            }
            if (!acc.isEmpty()) {
                body = body + "\n" + TelegyouLang.t("Аккаунт") + ": " + acc;
            }
            android.content.Intent intent = new android.content.Intent(ctx, org.telegram.ui.LaunchActivity.class);
            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP);
            int flags = android.os.Build.VERSION.SDK_INT >= 23
                    ? android.app.PendingIntent.FLAG_UPDATE_CURRENT | android.app.PendingIntent.FLAG_IMMUTABLE
                    : android.app.PendingIntent.FLAG_UPDATE_CURRENT;
            android.app.PendingIntent pi = android.app.PendingIntent.getActivity(ctx, 0, intent, flags);
            androidx.core.app.NotificationCompat.Builder b = new androidx.core.app.NotificationCompat.Builder(ctx, chId)
                    .setSmallIcon(R.drawable.notification)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(new androidx.core.app.NotificationCompat.BigTextStyle().bigText(body))
                    .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setContentIntent(pi);
            nm.notify((int) (System.currentTimeMillis() & 0x7FFFFFFF), b.build());
        } catch (Throwable ignored) {
        }
    }

    private static long folderSize(File d) {
        long s = 0;
        File[] fs = d.listFiles();
        if (fs != null) {
            for (File f : fs) {
                s += f.isDirectory() ? folderSize(f) : f.length();
            }
        }
        return s;
    }

    private static void write(ArrayList<JSONObject> rows, ArrayList<File> sources) {
        synchronized (lock) {
            try {
                File media = new File(dir(), "media");
                media.mkdirs();
                long total = -1; // Only scan media if this batch actually copies a file.
                if (keys == null) {
                    keys = new java.util.HashSet<>();
                    for (String l : readLines()) {
                        try {
                            keys.add(keyOf(new JSONObject(l)));
                        } catch (Throwable ignored) {
                        }
                    }
                }
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < rows.size(); i++) {
                    JSONObject o = rows.get(i);
                    if (!keys.add(keyOf(o))) {
                        continue;
                    }
                    boolean evEdit = o.optInt("edited", 0) != 0;
                    int evKind = o.optInt("kind", 0);
                    long evDialog = o.optLong("dialog");
                    boolean forced = chatForced(evDialog);
                    boolean doSave = saveOn(evEdit, evKind);
                    boolean doNotify = forced || (notifyEnabled() && notifyOn(evEdit, evKind));
                    if (!doSave && !doNotify) {
                        continue;
                    }
                    if (!doSave) {
                        notifyEvent(o);
                        continue;
                    }
                    File src = sources.get(i);
                    if (src != null && total < 0) total = folderSize(media);
                    if (src != null && total + src.length() < MAX_TOTAL) {
                        String name = o.optInt("acc") + "_" + o.optLong("dialog") + "_" + o.optInt("mid") + "_" + src.getName().replaceAll("[^A-Za-z0-9._-]", "_");
                        File dst = new File(media, name);
                        if (copy(src, dst)) {
                            o.put("file", dst.getAbsolutePath());
                            total += dst.length();
                        }
                    }
                    sb.append(o.toString()).append('\n');
                    if (doNotify) {
                        notifyEvent(o);
                    }
                }
                if (sb.length() > 0) {
                    FileWriter w = new FileWriter(file(), true);
                    w.write(sb.toString());
                    w.close();
                    trim();
                }
            } catch (Throwable t) {
                FileLog.e(t);
            }
        }
    }

    private static boolean copy(File src, File dst) {
        try (InputStream in = new FileInputStream(src); OutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return true;
        } catch (Throwable t) {
            dst.delete();
            return false;
        }
    }

    private static void trim() {
        ArrayList<String> lines = readLines();
        if (lines.size() <= MAX_LINES) {
            return;
        }
        try {
            FileWriter w = new FileWriter(file(), false);
            for (int i = lines.size() - MAX_LINES; i < lines.size(); i++) {
                w.write(lines.get(i));
                w.write('\n');
            }
            w.close();
        } catch (Throwable ignored) {
        }
    }

    private static ArrayList<String> readLines() {
        ArrayList<String> out = new ArrayList<>();
        File f = file();
        if (!f.exists()) {
            return out;
        }
        try (BufferedReader r = new BufferedReader(new FileReader(f))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (line.length() > 0) {
                    out.add(line);
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** Последние записи, новые сверху. */
    public static ArrayList<JSONObject> latest(int limit) {
        ArrayList<JSONObject> out = new ArrayList<>();
        synchronized (lock) {
            ArrayList<String> lines = readLines();
            for (int i = lines.size() - 1; i >= 0 && out.size() < limit; i--) {
                try {
                    out.add(new JSONObject(lines.get(i)));
                } catch (Throwable ignored) {
                }
            }
        }
        return out;
    }

    // telegyou:096-archive-start
    /** Последние записи указанного диалога, новые сверху. */
    public static ArrayList<JSONObject> latestForDialog(long dialog, int limit) {
        ArrayList<JSONObject> out = new ArrayList<>();
        synchronized (lock) {
            ArrayList<String> lines = readLines();
            for (int i = lines.size() - 1; i >= 0 && out.size() < limit; i--) {
                try {
                    JSONObject o = new JSONObject(lines.get(i));
                    if (o.optLong("dialog") != dialog) {
                        continue;
                    }
                    out.add(o);
                } catch (Throwable ignored) {
                }
            }
        }
        return out;
    }

    /** Удаляет из архива все записи указанного диалога. */
    public static void removeDialog(long dialog) {
        synchronized (lock) {
            try {
                ArrayList<String> lines = readLines();
                StringBuilder sb = new StringBuilder();
                ArrayList<String> dropped = new ArrayList<>();
                int kept = 0;
                for (String l : lines) {
                    try {
                        JSONObject o = new JSONObject(l);
                        if (o.optLong("dialog") == dialog) {
                            String path = o.optString("file");
                            if (path.length() > 0) {
                                dropped.add(path);
                            }
                            continue;
                        }
                    } catch (Throwable ignored) {
                    }
                    sb.append(l).append('\n');
                    kept++;
                }
                if (kept != lines.size()) {
                    FileWriter w = new FileWriter(file(), false);
                    w.write(sb.toString());
                    w.close();
                    keys = null;
                    for (String path : dropped) {
                        try {
                            new File(path).delete();
                        } catch (Throwable ignored) {
                        }
                    }
                }
            } catch (Throwable t) {
                FileLog.e(t);
            }
        }
    }

    // telegyou:096-archive-end

    public static int count() {
        synchronized (lock) {
            return readLines().size();
        }
    }

    public static void clear() {
        synchronized (lock) {
            keys = null;
            file().delete();
            File[] fs = new File(dir(), "media").listFiles();
            if (fs != null) {
                for (File f : fs) {
                    f.delete();
                }
            }
        }
    }
}
