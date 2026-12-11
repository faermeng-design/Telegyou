package org.telegram.messenger;

import org.json.JSONObject;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.os.Build;
import android.content.Context;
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
        String event = o.optString("event", "deleted");
        if (event.length() == 0) event = "deleted";
        String key = o.optInt("acc") + "_" + o.optLong("dialog") + "_" + o.optInt("mid") + "_" + event;
        if ("edited".equals(event)) {
            key += "_" + o.optInt("date") + "_" + Integer.toHexString(o.optString("new_text").hashCode());
        }
        return key;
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

    private static android.content.SharedPreferences archiveSettings() {
        return ApplicationLoader.applicationContext.getSharedPreferences("telegyou_archive", Context.MODE_PRIVATE);
    }

    /** Archive event alerts are on by default; users can turn them off in the archive page. */
    public static boolean notificationsEnabled() {
        return archiveSettings().getBoolean("archive_event_notifications", true);
    }

    public static void setNotificationsEnabled(boolean enabled) {
        archiveSettings().edit().putBoolean("archive_event_notifications", enabled).apply();
    }

    /** Human-readable account label, distinguishing accounts by both profile name and phone. */
    public static String accountDisplayName(int account) {
        try {
            UserConfig config = UserConfig.getInstance(account);
            TLRPC.User me = config.getCurrentUser();
            String name = me == null ? "" : UserObject.getUserName(me);
            String phone = config.getClientPhone();
            if (phone != null && phone.length() > 0) {
                String formatted = org.telegram.PhoneFormat.PhoneFormat.getInstance().format("+" + phone);
                return name.length() > 0 ? name + " · " + formatted : formatted;
            }
            if (name.length() > 0) return name;
        } catch (Throwable t) {
            FileLog.e(t);
        }
        return "Аккаунт " + (account + 1);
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

    private static String nameOf(int account, long id) {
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
                        o.put("mid", m.id);
                        o.put("from", from);
                        o.put("from_name", nameOf(account, from));
                        o.put("chat_name", nameOf(account, dialog));
                        o.put("acc_name", accountDisplayName(account));
                        o.put("date", m.date);
                        o.put("deleted_at", System.currentTimeMillis() / 1000L);
                        o.put("event", "deleted");
                        o.put("edited", 0);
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

    /** Save the previous version when MessagesController detects an edit. */
    public static void saveEdit(int account, long dialogId, int messageId, String oldText, String newText, int changedAt) {
        try {
            JSONObject o = new JSONObject();
            o.put("acc", account);
            o.put("dialog", dialogId);
            o.put("mid", messageId);
            o.put("from", 0);
            o.put("from_name", nameOf(account, dialogId));
            o.put("chat_name", nameOf(account, dialogId));
            o.put("acc_name", accountDisplayName(account));
            o.put("date", changedAt);
            o.put("deleted_at", System.currentTimeMillis() / 1000L);
            o.put("event", "edited");
            o.put("edited", 1);
            o.put("text", oldText == null ? "" : oldText);
            o.put("new_text", newText == null ? "" : newText);
            ArrayList<JSONObject> rows = new ArrayList<>();
            ArrayList<File> files = new ArrayList<>();
            rows.add(o); files.add(null);
            Utilities.globalQueue.postRunnable(() -> write(rows, files));
        } catch (Throwable t) {
            FileLog.e(t);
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
                long total = folderSize(media);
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
                ArrayList<JSONObject> newlyArchived = new ArrayList<>();
                for (int i = 0; i < rows.size(); i++) {
                    JSONObject o = rows.get(i);
                    if (!keys.add(keyOf(o))) {
                        continue;
                    }
                    File src = sources.get(i);
                    if (src != null && total + src.length() < MAX_TOTAL) {
                        String name = o.optInt("acc") + "_" + o.optLong("dialog") + "_" + o.optInt("mid") + "_" + src.getName().replaceAll("[^A-Za-z0-9._-]", "_");
                        File dst = new File(media, name);
                        if (copy(src, dst)) {
                            o.put("file", dst.getAbsolutePath());
                            total += dst.length();
                        }
                    }
                    sb.append(o.toString()).append('\n');
                    newlyArchived.add(o);
                }
                FileWriter w = new FileWriter(file(), true);
                w.write(sb.toString());
                w.close();
                trim();
                for (JSONObject archived : newlyArchived) notifyArchived(archived);
            } catch (Throwable t) {
                FileLog.e(t);
            }
        }
    }

    private static void notifyArchived(JSONObject item) {
        if (!notificationsEnabled()) return;
        try {
            Context context = ApplicationLoader.applicationContext;
            NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager == null) return;
            String channel = "telegyou_archive_events";
            if (Build.VERSION.SDK_INT >= 26) {
                manager.createNotificationChannel(new NotificationChannel(channel, "Telegyou · архив", NotificationManager.IMPORTANCE_DEFAULT));
            }
            boolean edited = "edited".equals(item.optString("event"));
            String title = edited ? "Сообщение изменено" : "Сообщение удалено";
            String chat = item.optString("chat_name");
            String body = chat.length() > 0 ? chat + " · добавлено в архив" : "Копия сохранена в архиве Telegyou";
            Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(context, channel) : new Notification.Builder(context);
            builder.setSmallIcon(R.drawable.notification).setContentTitle(TelegyouLang.t(title))
                    .setContentText(TelegyouLang.t(body)).setAutoCancel(true).setWhen(System.currentTimeMillis());
            manager.notify((int) (System.currentTimeMillis() & 0x7fffffff), builder.build());
        } catch (Throwable t) {
            FileLog.e(t);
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
