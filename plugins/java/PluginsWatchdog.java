/*
 * Adapted for Telegyou from exteraGram's PluginsWatchdog.
 * Copyright @exteraGram, 2022-2026
 * GNU GPL v3 or later with the terms in ADDITIONAL_TERMS.md.
 */
package com.exteragram.messenger.plugins.utils;

import android.os.SystemClock;
import android.widget.Toast;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.NotificationCenter;

public final class PluginsWatchdog {
    private static class Execution {
        final String id;
        final long start = SystemClock.elapsedRealtime();
        final Execution parent;
        volatile boolean warned;

        Execution(String id, Execution parent) {
            this.id = id;
            this.parent = parent;
        }
    }

    private final ConcurrentHashMap<Thread, Execution> active = new ConcurrentHashMap<>();
    private ScheduledThreadPoolExecutor timer;

    public synchronized void start() {
        if (timer != null) return;
        timer = new ScheduledThreadPoolExecutor(1);
        timer.scheduleWithFixedDelay(this::check, 1, 1, TimeUnit.SECONDS);
    }

    public synchronized void stop() {
        if (timer != null) timer.shutdownNow();
        timer = null;
        active.clear();
    }

    public void onPluginExecutionStarted(String id) {
        if (id == null) return;
        Thread thread = Thread.currentThread();
        active.put(thread, new Execution(id, active.get(thread)));
    }

    public void onPluginExecutionFinished(String id) {
        Thread thread = Thread.currentThread();
        Execution event = active.get(thread);
        if (event == null || !event.id.equals(id)) return;
        if (event.parent == null) active.remove(thread, event);
        else active.replace(thread, event, event.parent);
    }

    public boolean isNotResponding(String id) {
        for (Execution event : active.values()) {
            if (event.warned && event.id.equals(id)) return true;
        }
        return false;
    }

    private void check() {
        long now = SystemClock.elapsedRealtime();
        active.forEach((thread, event) -> {
            if (!thread.isAlive()) {
                active.remove(thread, event);
            } else if (!event.warned && now - event.start >= 5000) {
                event.warned = true;
                String message = "Плагин " + event.id + " не отвечает";
                FileLog.w(message);
                AndroidUtilities.runOnUIThread(() -> {
                    if (active.get(thread) == event) {
                        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.pluginIsNotResponding);
                        Toast.makeText(ApplicationLoader.applicationContext, message, Toast.LENGTH_LONG).show();
                    }
                });
            }
        });
    }
}
