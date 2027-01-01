package org.telegram.ui;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.Application;
import android.app.ApplicationExitInfo;
import android.os.Build;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;

public final class TelegyouCrash {
    private static final String NAME = "last-java-failure.txt";

    private static String nativeBacktrace(ApplicationExitInfo info) {
        if (info.getReason() != ApplicationExitInfo.REASON_CRASH_NATIVE) return "";
        try (InputStream stream = info.getTraceInputStream()) {
            if (stream == null) return "";
            BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            StringBuilder frames = new StringBuilder();
            String line;
            int bytes = 0, count = 0;
            boolean backtrace = false;
            while ((line = reader.readLine()) != null && bytes < 65536 && count < 12) {
                bytes += line.length() + 1;
                String trimmed = line.trim();
                if (trimmed.equals("backtrace:")) { backtrace = true; continue; }
                if (backtrace && trimmed.matches("#[0-9]{2} .*")) {
                    frames.append("\n").append(trimmed.length() > 240 ? trimmed.substring(0, 240) : trimmed);
                    count++;
                } else if (backtrace && count > 0 && !trimmed.isEmpty()) {
                    break;
                }
            }
            return frames.toString();
        } catch (Exception ignored) {
            return "";
        }
    }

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
                    if (cause instanceof ClassCastException || cause instanceof IncompatibleClassChangeError) {
                        String detail = cause.getMessage();
                        if (detail != null && detail.matches("[A-Za-z0-9_.$/ ;<>:-]{1,180}")) {
                            report.append(detail).append('\n');
                        }
                    }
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

    private static String reasonName(int reason) {
        switch (reason) {
            case ApplicationExitInfo.REASON_ANR: return "ANR";
            case ApplicationExitInfo.REASON_CRASH: return "Java crash";
            case ApplicationExitInfo.REASON_CRASH_NATIVE: return "Native crash";
            case ApplicationExitInfo.REASON_LOW_MEMORY: return "Low memory";
            case ApplicationExitInfo.REASON_SIGNALED: return "Signal";
            default: return null;
        }
    }

    static void show(Activity a) {
        Utilities.globalQueue.postRunnable(() -> {
            StringBuilder report = new StringBuilder("Telegyou ").append(TelegyouRelease.BUILD)
                    .append(" • Android ").append(Build.VERSION.RELEASE).append(" • ").append(Build.MODEL)
                    .append(org.telegram.messenger.TelegyouPluginOpen.available() ? " • plugins" : " • standard");
            if (Build.VERSION.SDK_INT >= 30) {
                try {
                    ActivityManager am = (ActivityManager) a.getSystemService(Activity.ACTIVITY_SERVICE);
                    int shown = 0;
                    for (ApplicationExitInfo info : am.getHistoricalProcessExitReasons(null, 0, 12)) {
                        if (!a.getPackageName().equals(info.getProcessName())) continue;
                        String reason = reasonName(info.getReason());
                        if (reason == null) continue;
                        report.append("\n").append(new java.util.Date(info.getTimestamp()))
                                .append(" • ").append(reason).append(" status=").append(info.getStatus());
                        if (info.getPss() > 0) report.append(" PSS=").append(info.getPss()).append(" KiB");
                        if (info.getReason() == ApplicationExitInfo.REASON_CRASH_NATIVE) {
                            report.append(nativeBacktrace(info));
                        }
                        if (++shown == 3) break;
                    }
                } catch (RuntimeException ignored) {}
            }
            try {
                File file = new File(a.getNoBackupFilesDir(), NAME);
                try (FileInputStream in = new FileInputStream(file)) {
                    byte[] data = new byte[4096];
                    int count = in.read(data);
                    if (count > 0) {
                        String javaReport = new String(data, 0, count, StandardCharsets.UTF_8);
                        // A previous installation may leave this file behind. Do not
                        // present an old Java stack as the cause of a new native exit.
                        if (javaReport.startsWith("Telegyou " + TelegyouRelease.BUILD + " Android ")) {
                            report.append("\n\nJava • ").append(new java.util.Date(file.lastModified()))
                                    .append('\n').append(javaReport);
                        }
                    }
                }
            } catch (Exception ignored) {}
            String connection = TelegyouConnectionTrace.report(a);
            if (!connection.isEmpty()) report.append("\n\nВход и подключение\n").append(connection);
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
