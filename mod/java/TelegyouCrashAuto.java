package org.telegram.ui;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.Application;
import android.app.ApplicationExitInfo;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.concurrent.atomic.AtomicBoolean;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;

/** Offers the last unexpected exit once the app is back in the foreground. */
public final class TelegyouCrashAuto {
    private static final String PREFS = "telegyou_crash_auto";
    private static final String SINCE = "enabled_since";
    private static final String HANDLED = "handled_at";
    private static final AtomicBoolean checking = new AtomicBoolean();
    private TelegyouCrashAuto() {}

    public static void activate(Application app) {
        try {
            SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            if (!prefs.contains(SINCE)) {
                long now = System.currentTimeMillis(), since = now;
                try {
                    long updated = app.getPackageManager().getPackageInfo(app.getPackageName(), 0).lastUpdateTime;
                    if (updated > 0 && updated <= now) since = updated;
                } catch (Exception ignored) { }
                prefs.edit().putLong(SINCE, since).commit();
            }
        } catch (RuntimeException ignored) { }
    }

    static boolean eligible(long timestamp, long since, long handled, long now) {
        return since > 0 && timestamp >= since && timestamp > handled && timestamp <= now + 60000;
    }

    private static boolean unexpected(ApplicationExitInfo info) {
        int reason = info.getReason();
        if (reason == ApplicationExitInfo.REASON_CRASH || reason == ApplicationExitInfo.REASON_CRASH_NATIVE) return true;
        return info.getImportance() <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND &&
                (reason == ApplicationExitInfo.REASON_ANR || reason == ApplicationExitInfo.REASON_LOW_MEMORY ||
                 (reason == ApplicationExitInfo.REASON_SIGNALED && info.getStatus() == 9));
    }

    private static boolean active(Activity activity) {
        return activity != null && !activity.isFinishing() && !activity.isDestroyed()
                && LaunchActivity.isResumed && !SharedConfig.isWaitingForPasscodeEnter;
    }

    private static final class Report {
        long timestamp;
        String text;
    }

    private static Report collect(Activity activity) {
        SharedPreferences prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long since = prefs.getLong(SINCE, 0), handled = prefs.getLong(HANDLED, 0);
        long now = System.currentTimeMillis();
        Report found = new Report();
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                ActivityManager manager = (ActivityManager) activity.getSystemService(Context.ACTIVITY_SERVICE);
                if (manager != null) for (ApplicationExitInfo info : manager.getHistoricalProcessExitReasons(null, 0, 20)) {
                    long time = info.getTimestamp();
                    if (!activity.getPackageName().equals(info.getProcessName()) || !unexpected(info)
                            || !eligible(time, since, handled, now) || time <= found.timestamp) continue;
                    String kind = info.getReason() == ApplicationExitInfo.REASON_CRASH_NATIVE ? "Нативный сбой" :
                            info.getReason() == ApplicationExitInfo.REASON_CRASH ? "Сбой Java" :
                            info.getReason() == ApplicationExitInfo.REASON_ANR ? "Приложение не отвечало" :
                            "Процесс неожиданно завершён";
                    StringBuilder body = new StringBuilder(kind).append(" • ").append(new Date(time))
                            .append("\nПричина системы: ").append(info.getReason()).append(" • код: ").append(info.getStatus())
                            .append(" • важность: ").append(info.getImportance());
                    if (info.getPss() > 0) body.append(" • память: ").append(info.getPss()).append(" КиБ");
                    if (info.getReason() == ApplicationExitInfo.REASON_CRASH_NATIVE) body.append(TelegyouCrash.nativeBacktrace(info));
                    found.timestamp = time;
                    found.text = body.toString();
                }
            } catch (RuntimeException ignored) { }
        }
        try {
            File file = new File(activity.getNoBackupFilesDir(), "last-java-failure.txt");
            long time = file.lastModified();
            if (eligible(time, since, handled, now) && time + 10000 >= found.timestamp) {
                try (FileInputStream input = new FileInputStream(file)) {
                    byte[] bytes = new byte[8192];
                    int n = input.read(bytes);
                    String java = n > 0 ? new String(bytes, 0, n, StandardCharsets.UTF_8) : "";
                    if (java.startsWith("Telegyou " + TelegyouRelease.BUILD + " Android ")) {
                        String section = "Java • " + new Date(time) + "\n" + java;
                        if (found.text != null && Math.abs(found.timestamp - time) <= 10000) {
                            found.text += "\n\n" + section;
                            found.timestamp = Math.max(found.timestamp, time);
                        } else if (time > found.timestamp) {
                            found.text = section;
                            found.timestamp = time;
                        }
                    }
                }
            }
        } catch (Exception ignored) { }
        if (found.text == null) return null;
        found.text = TelegyouCrash.deviceHeader() + "\n" + found.text + "\nСеть сейчас: "
                + TelegyouConnectionTrace.network(activity);
        String connection = TelegyouConnectionTrace.report(activity);
        if (!connection.isEmpty()) found.text += "\n\nВход и подключение\n" + connection;
        return found;
    }

    private static boolean copy(Activity activity, String text) {
        try {
            ClipboardManager clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard == null) return false;
            clipboard.setPrimaryClip(ClipData.newPlainText("Telegyou: отчёт о сбое", text));
            return true;
        } catch (RuntimeException ignored) { return false; }
    }

    public static void afterResume(Activity activity) {
        if (!checking.compareAndSet(false, true)) return;
        java.lang.ref.WeakReference<Activity> ref = new java.lang.ref.WeakReference<>(activity);
        AndroidUtilities.runOnUIThread(() -> {
            Activity current = ref.get();
            if (!active(current)) { checking.set(false); return; }
            Utilities.globalQueue.postRunnable(() -> {
                Report report;
                try { report = collect(current); } catch (RuntimeException ignored) { report = null; }
                final Report result = report;
                AndroidUtilities.runOnUIThread(() -> {
                    checking.set(false);
                    Activity a = ref.get();
                    if (result == null || !active(a)) return;
                    SharedPreferences prefs = a.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                    if (!eligible(result.timestamp, prefs.getLong(SINCE, 0), prefs.getLong(HANDLED, 0), System.currentTimeMillis())) return;
                    boolean copied = copy(a, result.text);
                    if (copied) prefs.edit().putLong(HANDLED, result.timestamp).apply();
                    try {
                        new AlertDialog.Builder(a).setTitle("Отчёт о завершении")
                                .setMessage((copied ? "Отчёт скопирован. Его можно отправить разработчику.\n\n" :
                                        "Не удалось автоматически скопировать отчёт.\n\n") + result.text)
                                .setPositiveButton("Закрыть", null)
                                .setNeutralButton("Скопировать", (dialog, which) -> {
                                    if (copy(a, result.text)) prefs.edit().putLong(HANDLED, result.timestamp).apply();
                                }).show();
                    } catch (android.view.WindowManager.BadTokenException ignored) { }
                });
            });
        }, 2500);
    }
}
