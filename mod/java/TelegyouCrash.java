package org.telegram.ui;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.Application;
import android.app.ApplicationExitInfo;
import android.os.Build;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;

public final class TelegyouCrash {
    private static final String NAME = "last-java-failure.txt";

    public static void install(Application app) {
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        if (previous == null) return;
        Thread.setDefaultUncaughtExceptionHandler((thread, failure) -> {
            try {
                StringBuilder report = new StringBuilder("Telegyou ").append(TelegyouRelease.BUILD)
                        .append(" Android ").append(Build.VERSION.SDK_INT).append(" · ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL).append(" · ").append(Build.SUPPORTED_ABIS.length == 0 ? "?" : Build.SUPPORTED_ABIS[0]).append('\n');
                Throwable cause = failure;
                for (int n = 0; n < 3 && cause != null; n++, cause = cause.getCause()) {
                    report.append(cause.getClass().getName()).append('\n');
                    StackTraceElement[] frames = cause.getStackTrace();
                    for (int i = 0; i < Math.min(8, frames.length); i++) {
                        StackTraceElement frame = frames[i];
                        report.append(frame.getClassName()).append('.').append(frame.getMethodName())
                                .append(':').append(frame.getLineNumber()).append('\n');
                    }
                }
                byte[] data = report.toString().getBytes(StandardCharsets.UTF_8);
                try (FileOutputStream out = new FileOutputStream(new File(app.getNoBackupFilesDir(), NAME))) {
                    out.write(data, 0, Math.min(data.length, 4096));
                }
            } catch (Throwable ignored) {
            } finally {
                previous.uncaughtException(thread, failure);
            }
        });
    }

    static void show(Activity a) {
        Utilities.globalQueue.postRunnable(() -> {
            StringBuilder report = new StringBuilder("Telegyou ").append(TelegyouRelease.BUILD)
                    .append(" • Android ").append(Build.VERSION.RELEASE).append(" • ").append(Build.MODEL);
            if (Build.VERSION.SDK_INT >= 30) {
                try {
                    ActivityManager am = (ActivityManager) a.getSystemService(Activity.ACTIVITY_SERVICE);
                    for (ApplicationExitInfo info : am.getHistoricalProcessExitReasons(null, 0, 10)) {
                        if (!a.getPackageName().equals(info.getProcessName())) continue;
                        int reason = info.getReason();
                        if (reason != ApplicationExitInfo.REASON_ANR && reason != ApplicationExitInfo.REASON_CRASH
                                && reason != ApplicationExitInfo.REASON_CRASH_NATIVE && reason != ApplicationExitInfo.REASON_LOW_MEMORY
                                && reason != ApplicationExitInfo.REASON_SIGNALED) continue;
                        report.append("\n").append(new java.util.Date(info.getTimestamp()))
                                .append("\nAndroid exit reason=").append(reason).append(" status=").append(info.getStatus());
                        break;
                    }
                } catch (RuntimeException ignored) {}
            }
            try {
                File file = new File(a.getNoBackupFilesDir(), NAME);
                try (FileInputStream in = new FileInputStream(file)) {
                    byte[] data = new byte[4096];
                    int count = in.read(data);
                    if (count > 0) report.append("\n\nJava • ").append(new java.util.Date(file.lastModified()))
                            .append('\n').append(new String(data, 0, count, StandardCharsets.UTF_8));
                }
            } catch (Exception ignored) {}
            AndroidUtilities.runOnUIThread(() -> {
                if (a.isFinishing() || a.isDestroyed()) return;
                try {
                    new AlertDialog.Builder(a).setTitle("Диагностика").setMessage(report.toString())
                            .setPositiveButton(a.getString(android.R.string.ok), null)
                            .setNeutralButton(a.getString(android.R.string.copy), (d,i) -> AndroidUtilities.addToClipboard(report.toString())).show();
                } catch (android.view.WindowManager.BadTokenException ignored) {}
            });
        });
    }
}
