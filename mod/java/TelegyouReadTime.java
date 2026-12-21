package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.drawable.Drawable;
import android.view.View;

import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

import java.util.HashMap;
import java.util.HashSet;

/** Telegyou: учёт времени прочтения исходящих сообщений и затемнение галочек прочтения. */
public class TelegyouReadTime {

    private static final HashMap<String, Integer> MEM = new HashMap<>();
    private static final HashSet<String> IN_FLIGHT = new HashSet<>();
    private static final ColorMatrixColorFilter DARK_READ_FILTER;

    static {
        ColorMatrix cm = new ColorMatrix();
        cm.setScale(0.50f, 0.50f, 0.50f, 1.0f);
        DARK_READ_FILTER = new ColorMatrixColorFilter(cm);
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("telegyou_readtime", Context.MODE_PRIVATE);
    }

    public static void applyDarkFilter(Drawable d) {
        if (d != null) {
            d.setColorFilter(DARK_READ_FILTER);
        }
    }

    public static void clearFilter(Drawable d) {
        if (d != null) {
            d.clearColorFilter();
        }
    }

    public static void recordOutboxRead(int account, long dialogId, int maxId, int readAtSec) {
        if (dialogId == 0 || maxId <= 0) {
            return;
        }
        try {
            int now = readAtSec > 0 ? readAtSec : ConnectionsManager.getInstance(account).getCurrentTime();
            SharedPreferences p = prefs();
            String prefix = account + "_" + dialogId;
            int prevMax = p.getInt("max_" + prefix, 0);
            if (maxId > prevMax) {
                p.edit()
                        .putInt("prev_" + prefix, prevMax)
                        .putInt("max_" + prefix, maxId)
                        .putInt("at_" + prefix, now)
                        .apply();
            }
        } catch (Throwable ignored) {
        }
    }

    public static int get(int account, MessageObject msg) {
        if (msg == null || msg.messageOwner == null || !msg.isOutOwner() || msg.isUnread()) {
            return 0;
        }
        long dialogId = msg.getDialogId();
        if (dialogId <= 0 || msg.getId() <= 0) {
            return 0;
        }
        String key = account + "_" + dialogId + "_" + msg.getId();
        Integer cached = MEM.get(key);
        if (cached != null) {
            return cached > 0 ? cached : 0;
        }
        try {
            SharedPreferences p = prefs();
            int saved = p.getInt("m_" + key, 0);
            if (saved > 0) {
                MEM.put(key, saved);
                return saved;
            }
            String prefix = account + "_" + dialogId;
            int maxId = p.getInt("max_" + prefix, 0);
            int at = p.getInt("at_" + prefix, 0);
            // A read-max update timestamps only its exact max id. Earlier messages in the same
            // batch may have been read earlier; don't copy the later timestamp onto them.
            if (at > 0 && msg.getId() == maxId && at >= msg.messageOwner.date) {
                p.edit().putInt("m_" + key, at).apply();
                MEM.put(key, at);
                return at;
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    public static void prefetch(final int account, final MessageObject msg, final Runnable onReady) {
        if (msg == null || msg.messageOwner == null || !msg.isOutOwner() || msg.isUnread()) {
            return;
        }
        final long dialogId = msg.getDialogId();
        if (dialogId <= 0 || msg.getId() <= 0) {
            return;
        }
        if (get(account, msg) > 0) {
            return;
        }
        final String key = account + "_" + dialogId + "_" + msg.getId();
        if (MEM.containsKey(key) || !IN_FLIGHT.add(key)) {
            return;
        }
        try {
            int now = ConnectionsManager.getInstance(account).getCurrentTime();
            if (now - msg.messageOwner.date > 7 * 86400) {
                IN_FLIGHT.remove(key);
                MEM.put(key, -1);
                return;
            }
            TLRPC.InputPeer peer = MessagesController.getInstance(account).getInputPeer(dialogId);
            if (peer == null) {
                IN_FLIGHT.remove(key);
                return;
            }
            TLRPC.TL_messages_getOutboxReadDate req = new TLRPC.TL_messages_getOutboxReadDate();
            req.peer = peer;
            req.msg_id = msg.getId();
            ConnectionsManager.getInstance(account).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
                IN_FLIGHT.remove(key);
                if (res instanceof TLRPC.TL_outboxReadDate) {
                    int date = ((TLRPC.TL_outboxReadDate) res).date;
                    if (date > 0) {
                        MEM.put(key, date);
                        prefs().edit().putInt("m_" + key, date).apply();
                        if (onReady != null) {
                            onReady.run();
                        }
                        return;
                    }
                }
                MEM.put(key, -1);
            }));
        } catch (Throwable t) {
            IN_FLIGHT.remove(key);
        }
    }

    public static String formatSuffix(int readAtSec) {
        if (readAtSec <= 0) {
            return "";
        }
        try {
            String time;
            if (TelegyouTheme.showSeconds()) {
                time = new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(new java.util.Date((long) readAtSec * 1000L));
            } else {
                time = LocaleController.getInstance().getFormatterDay().format((long) readAtSec * 1000L);
            }
            return " · " + time;
        } catch (Throwable t) {
            return "";
        }
    }
}
