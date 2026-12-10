#!/bin/bash
python3 - <<'PY'
import re, os

def to_ascii(t):
    out = []
    for ch in t:
        o = ord(ch)
        if o < 128:
            out.append(ch)
        elif o < 0x10000:
            out.append("\\u%04x" % o)
        else:
            o -= 0x10000
            out.append("\\u%04x\\u%04x" % (0xD800 + (o >> 10), 0xDC00 + (o & 0x3FF)))
    return "".join(out)

BASE = "TMessagesProj/src/main/java/org/telegram/messenger/"

# 1) NotificationsService целиком: служба переднего плана + питомец
p = BASE + "NotificationsService.java"
cur = open(p, encoding="utf-8").read()
if "telegyou_pet" in cur:
    print("zz-zzzzpet: NotificationsService уже с питомцем")
else:
    java = r'''package org.telegram.messenger;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import androidx.core.app.NotificationCompat;

import java.util.Calendar;

public class NotificationsService extends Service {

    private static final String CHANNEL = "telegyou_pet";
    private static final int NOTIF_ID = 7791;
    private static final String ACT_PET = "telegyou.PET";
    private static final String ACT_TOGGLE = "telegyou.PET_TOGGLE";

    private final Handler tickHandler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            goForeground();
            tickHandler.postDelayed(this, 30 * 60 * 1000L);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        ApplicationLoader.postInitApplication();
        tickHandler.postDelayed(tick, 30 * 60 * 1000L);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        try {
            if (intent != null && intent.getAction() != null) {
                handleAction(intent.getAction());
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
        goForeground();
        return START_STICKY;
    }

    public void onTimeout(int startId) {
        try {
            stopForeground(true);
        } catch (Throwable ignore) {
        }
        stopSelf();
    }

    public void onTimeout(int startId, int fgsType) {
        onTimeout(startId);
    }

    private void handleAction(String a) {
        SharedPreferences sp = getSharedPreferences("telegyou_pet", MODE_PRIVATE);
        if (ACT_PET.equals(a)) {
            long now = System.currentTimeMillis();
            long last = sp.getLong("last", 0);
            int combo = sp.getInt("combo", 0);
            if (last != 0 && now - last < 3 * 60 * 1000L) {
                combo++;
            } else {
                combo = 1;
            }
            sp.edit().putLong("last", now).putInt("combo", combo).apply();
        } else if (ACT_TOGGLE.equals(a)) {
            sp.edit().putBoolean("enabled", !sp.getBoolean("enabled", true)).apply();
        }
    }

    private String[] mood() {
        SharedPreferences sp = getSharedPreferences("telegyou_pet", MODE_PRIVATE);
        long last = sp.getLong("last", 0);
        int combo = sp.getInt("combo", 0);
        long min = (System.currentTimeMillis() - last) / 60000L;
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (last != 0 && min < 3 && combo >= 5) {
            return new String[]{"(^3^) <3", "Обожает тебя"};
        }
        if (last != 0 && min < 3 && combo >= 3) {
            return new String[]{"(^w^)", "Мурлычет"};
        }
        if (last != 0 && min < 20) {
            return new String[]{"(^o^)", "Счастлив"};
        }
        if (hour >= 23 || hour < 7) {
            return new String[]{"(-.-) zZ", "Спит"};
        }
        if (last == 0 || min < 180) {
            return new String[]{"(^_^)", "Всё хорошо"};
        }
        if (min < 480) {
            return new String[]{"(-_-)", "Скучает"};
        }
        if (min < 1440) {
            return new String[]{"(o_O)", "Ждёт, когда его погладят"};
        }
        return new String[]{"(T_T)", "Грустит без тебя"};
    }

    private PendingIntent actionIntent(String action, int code) {
        Intent i = new Intent(this, NotificationsService.class);
        i.setAction(action);
        return PendingIntent.getService(this, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private Notification buildNotification() {
        SharedPreferences sp = getSharedPreferences("telegyou_pet", MODE_PRIVATE);
        boolean pet = sp.getBoolean("enabled", true);
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null && nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel c = new NotificationChannel(CHANNEL, "Telegyou", NotificationManager.IMPORTANCE_LOW);
            c.setShowBadge(false);
            nm.createNotificationChannel(c);
        }
        Intent open = new Intent(this, org.telegram.ui.LaunchActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent openPi = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder b = new NotificationCompat.Builder(this, CHANNEL);
        b.setSmallIcon(android.R.drawable.stat_notify_chat);
        b.setOngoing(true);
        b.setOnlyAlertOnce(true);
        b.setShowWhen(false);
        b.setPriority(NotificationCompat.PRIORITY_LOW);
        b.setContentIntent(openPi);
        if (pet) {
            String[] m = mood();
            b.setContentTitle(m[0] + "  Питомец");
            b.setContentText(m[1]);
            b.addAction(0, "Погладить", actionIntent(ACT_PET, 1));
            b.addAction(0, "Выключить питомца", actionIntent(ACT_TOGGLE, 2));
        } else {
            b.setContentTitle("Telegyou");
            b.setContentText("Работает в фоне");
            b.addAction(0, "Включить питомца", actionIntent(ACT_TOGGLE, 2));
        }
        return b.build();
    }

    private void goForeground() {
        try {
            Notification n = buildNotification();
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            } else {
                startForeground(NOTIF_ID, n);
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    public void onDestroy() {
        super.onDestroy();
        tickHandler.removeCallbacks(tick);
        SharedPreferences preferences = MessagesController.getGlobalNotificationsSettings();
        if (preferences.getBoolean("pushService", true)) {
            Intent intent = new Intent("org.telegram.start");
            intent.setPackage(getPackageName());
            sendBroadcast(intent);
        }
    }
}
'''
    open(p, "w", encoding="utf-8").write(to_ascii(java))
    print("zz-zzzzpet: NotificationsService с питомцем записан")

# 2) ApplicationLoader: служба включена по умолчанию + перезапуск при выходе на передний план
p = BASE + "ApplicationLoader.java"
s = open(p, encoding="utf-8").read()
changed = False
s2, n = re.subn(r'(enabled\s*=\s*)[^;]*getBoolean\("keepAliveService",\s*false\)', r'\1false', s, count=1)
if n:
    s = s2
    changed = True
    print("zz-zzzzpet: сохраняется штатное выключенное значение по умолчанию")
else:
    print("WARNING zz-zzzzpet: keepAliveService в ApplicationLoader не найден (или уже исправлен)")
if re.search(r'wasInBackground\) \{\s*ensureCurrentNetworkGet\(true\);\s*ApplicationLoader\.startPushService\(\);', s):
    print("zz-zzzzpet: перезапуск службы уже подключён")
else:
    s2, n = re.subn(r'(wasInBackground\) \{\s*ensureCurrentNetworkGet\(true\);)', r'\1\n                    ApplicationLoader.startPushService();', s, count=1)
    if n:
        s = s2
        changed = True
        print("zz-zzzzpet: перезапуск службы при выходе на передний план подключён")
    else:
        print("WARNING zz-zzzzpet: место для перезапуска службы не найдено")
if changed:
    open(p, "w", encoding="utf-8").write(s)

# 3) MessagesController: переключатель в настройках по умолчанию включён
p = BASE + "MessagesController.java"
s = open(p, encoding="utf-8").read()
old = 'keepAliveService = mainPreferences.getBoolean("keepAliveService", false);'
new = 'keepAliveService = mainPreferences.getBoolean("keepAliveService", false);'
if new in s:
    print("zz-zzzzpet: MessagesController уже исправлен")
elif old in s:
    open(p, "w", encoding="utf-8").write(s.replace(old, new, 1))
    print("zz-zzzzpet: сохранено штатное выключенное значение переключателя по умолчанию")
else:
    # Telegram 13.3+: настройка переехала в AppGlobalConfig
    p = p.replace("MessagesController.java", "AppGlobalConfig.java")
    try:
        s = open(p, encoding="utf-8").read()
    except OSError:
        s = ""
    a = '.storageKey("keepAliveService").build(registry)'
    b = '.storageKey("keepAliveService").defaultValue(false).build(registry)'
    if b in s:
        print("zz-zzzzpet: AppGlobalConfig уже исправлен")
    elif a in s:
        open(p, "w", encoding="utf-8").write(s.replace(a, b, 1))
        print("zz-zzzzpet: AppGlobalConfig keepAliveService default=false")
    else:
        print("WARNING zz-zzzzpet: место в MessagesController/AppGlobalConfig не найдено")
PY
