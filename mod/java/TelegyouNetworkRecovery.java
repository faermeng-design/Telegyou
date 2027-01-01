package org.telegram.messenger;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import org.telegram.tgnet.ConnectionsManager;

/** One main-thread recovery sequence for all accounts and Android network callbacks. */
public final class TelegyouNetworkRecovery {
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final long[] RETRY_MS = {5000, 15000, 45000};
    private static final long[] lastSync = new long[UserConfig.MAX_ACCOUNT_COUNT];
    private static final long[] owners = new long[UserConfig.MAX_ACCOUNT_COUNT];
    private static final Runnable handover = () -> start(true);
    private static boolean retryScheduled;
    private static final Runnable retry = () -> {
        retryScheduled = false;
        recover(false);
    };
    private static int attempt;
    private static boolean running;
    private static long lastCheck;
    private static boolean wasOffline;
    private static final boolean[] needsSync = new boolean[UserConfig.MAX_ACCOUNT_COUNT];

    public static boolean pushAllowed() {
        return MessagesController.getGlobalNotificationsSettings().getBoolean("pushConnection", true);
    }

    // A Telegram transport can drop with no Android network change (e.g. a
    // stalled proxy). Coalesce repeated state notifications across accounts.
    private static boolean transportPending;
    private static final Runnable transportCheck = () -> {
        transportPending = false;
        if (!ApplicationLoader.mainInterfacePaused || running && NotificationsService.isEnabled()) start(false);
    };

    public static void transportChanged(int state) {
        if (ApplicationLoader.mainInterfacePaused && !(running && NotificationsService.isEnabled()) || transportPending || retryScheduled ||
                state == ConnectionsManager.ConnectionStateConnected ||
                state == ConnectionsManager.ConnectionStateUpdating) return;
        transportPending = true;
        // A stalled Telegram transport can delay notifications even while Android
        // still reports a healthy network. Coalesce state flaps briefly, then wake it.
        main.postDelayed(transportCheck, 1200);
    }

    static void networkChanged() {
        main.removeCallbacks(handover);
        main.postDelayed(handover, 1200);
    }

    static void foreground() {
        main.postDelayed(() -> {
            if (!ApplicationLoader.mainInterfacePaused) start(SystemClock.elapsedRealtime() - lastCheck > 60000);
        }, 500);
    }

    static void serviceStarted() {
        if (running) return;
        running = true;
        start(true);
    }

    static void serviceStopped() {
        running = false;
        main.removeCallbacks(retry);
        retryScheduled = false;
    }

    static void heartbeat() {
        if (SystemClock.elapsedRealtime() - lastCheck >= 40000) start(false);
    }

    private static void start(boolean changed) {
        main.removeCallbacks(transportCheck);
        transportPending = false;
        main.removeCallbacks(retry);
        retryScheduled = false;
        attempt = 0;
        recover(changed);
    }

    private static void recover(boolean changed) {
        boolean background = ApplicationLoader.mainInterfacePaused;
        boolean service = running && NotificationsService.isEnabled();
        if (background && !service) return;
        long now = SystemClock.elapsedRealtime();
        lastCheck = now;
        ApplicationLoader.refreshNetworkSnapshot();
        boolean online = ApplicationLoader.isNetworkOnline();
        changed |= online && wasOffline;
        wasOffline = !online;
        boolean pending = false;
        for (int slot = 0; slot < UserConfig.MAX_ACCOUNT_COUNT; slot++) {
            final int account = slot;
            try {
                UserConfig config = UserConfig.getInstance(account);
                if (!config.isClientActivated()) continue;
                final long user = config.getClientUserId();
                boolean fresh = owners[account] != user;
                if (fresh) {
                    owners[account] = user;
                    lastSync[account] = 0;
                }
                ConnectionsManager cm = ConnectionsManager.getInstance(account);
                int state = cm.getConnectionState();
                boolean stalled = state != ConnectionsManager.ConnectionStateConnected
                        && state != ConnectionsManager.ConnectionStateUpdating;
                boolean periodic = background && now - lastSync[account] >= 15 * 60000L;
                needsSync[account] |= changed || fresh || periodic;
                if (!stalled && !needsSync[account]) continue;
                cm.checkConnection();
                if (!online) {
                    pending |= !background;
                    continue;
                }
                cm.resumeNetworkMaybe();
                if (service && pushAllowed() && (changed || fresh || (stalled && attempt == 0))) {
                    cm.setPushConnectionEnabled(true);
                }
                pending |= stalled;
                if (state == ConnectionsManager.ConnectionStateUpdating) {
                    // Telegram is already fetching the missing updates.
                    needsSync[account] = false;
                    lastSync[account] = now;
                    continue;
                }
                if (fresh || lastSync[account] == 0 || now - lastSync[account] >= 30000) {
                    needsSync[account] = false;
                    lastSync[account] = now;
                    Utilities.stageQueue.postRunnable(() -> {
                        if (UserConfig.getInstance(account).getClientUserId() == user) {
                            MessagesController.getInstance(account).getDifference();
                        }
                    });
                } else {
                    pending = true;
                }
            } catch (RuntimeException error) {
                FileLog.e(error);
            }
        }
        if (pending && (online || !background) && attempt < RETRY_MS.length) {
            retryScheduled = true;
            main.postDelayed(retry, RETRY_MS[attempt++]);
        } else if (pending && !background) {
            retryScheduled = true;
            main.postDelayed(retry, 60000);
        }
    }
}
