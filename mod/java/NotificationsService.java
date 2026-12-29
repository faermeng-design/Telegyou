package org.telegram.messenger;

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

/** Telegyou: постоянное уведомление с питомцем (telegyou_pet_v2 + background fixes). */
public class NotificationsService extends Service {

    private static final String CHANNEL = "telegyou_pet";
    private static final int NOTIF_ID = 7791;
    public static final String ACT_PET = "telegyou.PET";
    public static final String ACT_FEED = "telegyou.FEED";
    public static final String ACT_REFRESH = "telegyou.REFRESH";
    private static final String ACT_REPOST = "telegyou.REPOST";
    public static final String DEFAULT_NAME = "Пипа";

    private long lastStreakCheck;

    public static void ensurePetEnabled(Context c) {
        if (c == null) {
            return;
        }
        try {
            SharedPreferences sp = prefs(c);
            if (!sp.getBoolean("pet_auto_v2", false)) {
                SharedPreferences global = MessagesController.getGlobalNotificationsSettings();
                if (!global.contains("pushService")) {
                    boolean enabled = MessagesController.getMainSettings(UserConfig.selectedAccount)
                            .getBoolean("keepAliveService", true);
                    global.edit().putBoolean("pushService", enabled).apply();
                }
                sp.edit().putBoolean("pet_auto_v2", true).apply();
            }
        } catch (Throwable ignore) {
        }
    }

    private final Handler tickHandler = new Handler(Looper.getMainLooper());
    private boolean foregroundStartFailed;
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!isEnabled()) {
                try {
                    stopForeground(true);
                } catch (Throwable ignore) {
                }
                stopSelf();
                return;
            }
            if (!goForeground()) {
                foregroundStartFailed = true;
                stopSelf();
                return;
            }
            TelegyouNetworkRecovery.heartbeat();
            long now = android.os.SystemClock.elapsedRealtime();
            if (lastStreakCheck == 0 || now - lastStreakCheck >= 15 * 60_000L) {
                lastStreakCheck = now;
                Utilities.globalQueue.postRunnable(TelegyouStreak::tickAll); // telegyou:streaktick
            }
            tickHandler.postDelayed(this, 45 * 1000L);
        }
    };

    public static boolean isEnabled() {
        try {
            ensurePetEnabled(ApplicationLoader.applicationContext);
            SharedPreferences prefs = MessagesController.getGlobalNotificationsSettings();
            if (prefs.contains("pushService")) {
                return prefs.getBoolean("pushService", true);
            }
            return MessagesController.getMainSettings(UserConfig.selectedAccount).getBoolean("keepAliveService", true);
        } catch (Throwable t) {
            return true;
        }
    }

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("telegyou_pet", Context.MODE_PRIVATE);
    }

    public static String petName(Context c) {
        String n = prefs(c).getString("name", DEFAULT_NAME);
        return n == null || n.trim().length() == 0 ? DEFAULT_NAME : n.trim();
    }

    public static void setPetName(Context c, String name) {
        if (name != null && name.trim().length() > 24) {
            name = name.trim().substring(0, 24);
        }
        prefs(c).edit().putString("name", name == null ? DEFAULT_NAME : name.trim()).apply();
        send(c, ACT_REFRESH);
    }

    public static void send(Context c, String action) {
        if (c == null) {
            return;
        }
        try {
            Intent i = new Intent(c, NotificationsService.class);
            i.setAction(action);
            if (Build.VERSION.SDK_INT >= 26) {
                c.startForegroundService(i);
            } else {
                c.startService(i);
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        // Meet the Android foreground deadline before loading accounts or translations.
        if (Build.VERSION.SDK_INT >= 26 && !promote(true)) {
            foregroundStartFailed = true;
            stopSelf();
            return;
        }
        ApplicationLoader.postInitApplication();
        SharedPreferences sp = prefs(this);
        if (sp.getLong("born", 0) == 0) {
            sp.edit().putLong("born", System.currentTimeMillis()).putLong("last_feed", System.currentTimeMillis()).apply();
        }
        tickHandler.postDelayed(tick, 45 * 1000L);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (foregroundStartFailed) {
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        ensurePetEnabled(this);
        if (!isEnabled()) {
            // Службу запустили через startForegroundService: Android требует startForeground(),
            // иначе приложение падает (ForegroundServiceDidNotStartInTimeException). Показываем и сразу убираем.
            goForeground();
            try {
                stopForeground(true);
            } catch (Throwable ignore) {
            }
            stopSelf();
            return START_NOT_STICKY;
        }
        try {
            if (intent != null && intent.getAction() != null) {
                handleAction(this, intent.getAction());
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
        if (!goForeground()) {
            foregroundStartFailed = true;
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        TelegyouNetworkRecovery.serviceStarted();
        return START_STICKY;
    }

    public void onTimeout(int startId) {
        foregroundStartFailed = true; // Avoid an immediate restart after Android 15 timeout.
        try {
            stopForeground(true);
        } catch (Throwable ignore) {
        }
        stopSelf();
    }

    public void onTimeout(int startId, int fgsType) {
        onTimeout(startId);
    }

    private static void handleAction(Context c, String a) {
        SharedPreferences sp = prefs(c);
        long now = System.currentTimeMillis();
        if (ACT_PET.equals(a)) {
            long last = sp.getLong("last", 0);
            int combo = sp.getInt("combo", 0);
            combo = (last != 0 && now - last < 3 * 60 * 1000L) ? combo + 1 : 1;
            sp.edit().putLong("last", now).putInt("combo", combo).putString("act", "pet").putLong("act_time", now)
                    .putInt("pets_total", sp.getInt("pets_total", 0) + 1).apply();
        } else if (ACT_FEED.equals(a)) {
            long last = sp.getLong("last_feed", 0);
            int combo = sp.getInt("feed_combo", 0);
            combo = (last != 0 && now - last < 10 * 60 * 1000L) ? combo + 1 : 1;
            sp.edit().putLong("last_feed", now).putInt("feed_combo", combo).putString("act", "feed").putLong("act_time", now)
                    .putInt("feeds_total", sp.getInt("feeds_total", 0) + 1).apply();
        }
    }

    // ---------- характер ----------
    public static final String[] CHARACTERS = {"Добряк", "Соня", "Озорник", "Ворчун", "Обжора", "Скромник"};
    public static final String[] CHARACTER_INFO = {
            "Всегда рад тебе и редко грустит",
            "Любит поспать: рано засыпает, поздно встаёт и дремлет днём",
            "Непоседа: хочет играть и шалит",
            "Ворчит, но на самом деле тебя любит",
            "Постоянно думает о еде",
            "Стесняется, но очень ценит внимание"
    };
    private static final String[][] CHAR_IDLE = {
            {"Улыбается тебе", "Обнимашки?", "Сегодня отличный день!"},
            {"Дремлет на солнышке", "Зевает и потягивается", "Ищет, где бы прилечь"},
            {"Прыгает по экрану!", "Что-то задумал…", "Догони меня!"},
            {"Хмм. Ну, привет", "Опять ты? Ладно, сиди", "Ворчит себе под нос"},
            {"Мечтает о пирожке", "А что у нас на обед?", "Чем это пахнет?"},
            {"Тихонько выглядывает", "Краснеет от смущения", "Рад, что ты здесь"}
    };

    public static int character(Context c) {
        int v = prefs(c).getInt("character", 0);
        return v < 0 || v >= CHARACTERS.length ? 0 : v;
    }

    public static void setCharacter(Context c, int v) {
        prefs(c).edit().putInt("character", v).apply();
        send(c, ACT_REFRESH);
    }

    /** Настроение с учётом характера и времени суток: вечером сонный, ночью спит. */
    public static String[] mood(Context c) {
        SharedPreferences sp = prefs(c);
        int ch = character(c);
        long now = System.currentTimeMillis();
        long actMin = (now - sp.getLong("act_time", 0)) / 60000L;
        long feedMin = (now - sp.getLong("last_feed", now)) / 60000L;
        Calendar cal = Calendar.getInstance();
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        int min = cal.get(Calendar.MINUTE);
        boolean active = actMin < 3;
        int sleepFrom = ch == 1 ? 22 : ch == 2 ? 24 : 23;
        int wakeAt = ch == 1 ? 9 : ch == 2 ? 7 : 7;
        boolean asleep = hour >= sleepFrom || hour < wakeAt;
        boolean sleepy = !asleep && (hour >= sleepFrom - 2 || (ch == 1 && hour >= 14 && hour < 15));
        if (!active) {
            if (asleep) {
                String[] t = {"Сладко спит", "Крепко спит и видит сны", "Спит, но дёргает лапкой — снится игра", "Спит и ворчит во сне", "Спит, и ему снится торт", "Спит, свернувшись клубочком"};
                return new String[]{(min % 2 == 0) ? "(-.-) zZ" : "(-_-) zzZ", t[ch]};
            }
            if (sleepy) {
                String[] t = {"Сонный, скоро спать", "Глаза слипаются…", "Не хочет спать, но зевает", "Сонный и ещё более ворчливый", "Перед сном перекусить бы", "Тихонько зевает"};
                return new String[]{"(￣o￣) .zZ", t[ch]};
            }
            if (ch == 4 && feedMin > 3 * 60) {
                return new String[]{"(°ロ°)", "Требует еды! Срочно!"};
            }
        }
        String[] m = moodBase(c);
        if (!active && ("Всё хорошо".equals(m[1]) || "Скучает".equals(m[1]) || "Хочет поиграть".equals(m[1]) || "Думает о чём-то важном".equals(m[1]))) {
            String[] idle = CHAR_IDLE[ch];
            return new String[]{m[0], idle[(hour + cal.get(Calendar.DAY_OF_YEAR)) % idle.length]};
        }
        if (active && ch == 3 && "pet".equals(sp.getString("act", ""))) {
            return new String[]{"(¬_¬)", "Ну ладно… можно ещё погладить"};
        }
        if (active && ch == 5 && "pet".equals(sp.getString("act", ""))) {
            return new String[]{"(⁄ ⁄>⁄ ▽ ⁄<⁄ ⁄)", "Смущённо мурлычет"};
        }
        return m;
    }

    /** Базовое настроение: {рожица, текст}. */
    public static String[] moodBase(Context c) {
        SharedPreferences sp = prefs(c);
        long now = System.currentTimeMillis();
        long lastPet = sp.getLong("last", 0);
        int combo = sp.getInt("combo", 0);
        long lastFeed = sp.getLong("last_feed", now);
        int feedCombo = sp.getInt("feed_combo", 0);
        String act = sp.getString("act", "");
        long actMin = (now - sp.getLong("act_time", 0)) / 60000L;
        long petMin = lastPet == 0 ? Long.MAX_VALUE : (now - lastPet) / 60000L;
        long feedMin = (now - lastFeed) / 60000L;
        Calendar cal = Calendar.getInstance();
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        int day = cal.get(Calendar.DAY_OF_YEAR);
        boolean night = hour >= 23 || hour < 7;
        // Telegyou pet dialogue: rotate by time bucket, avoiding extra timers or work.
        String[] lines;
        if ("feed".equals(act) && actMin < 3) {
            if (feedCombo >= 4) lines = new String[]{"Уже не лезет", "Хватит пожалуйста", "Я уже наелся", "Не корми меня пока что"};
            else lines = new String[]{"О спасибо!", "После плотного обеда по закону Архимеда... Не важно"};
            return new String[]{"(^～^)", lines[(int) (now / 60000L % lines.length)]};
        }
        if ("pet".equals(act) && actMin < 3) {
            lines = new String[]{"О пасиба!", "Давай еще", "Хочу еще"};
            return new String[]{"(^o^)", lines[(int) (now / 60000L % lines.length)]};
        }
        if (feedMin > 3 * 60) {
            lines = new String[]{"Хочу кушать", "Накорми меня", "Я сегодня не кушал", "Я бы сейчас поел", "Ты покушал? А я нет!"};
            return new String[]{"(°ロ°)", lines[(int) (now / 60000L % lines.length)]};
        }
        if (hour >= 18 && hour < 23) {
            String[] q = {"Хочу спать", "я сонный, не мешай мне!", "Завтра будет отличный день", "Скоро спать", "На всякий случай, спокойной ночи!"};
            return new String[]{"(￣o￣) .zZ", q[(hour - 18 + day) % q.length]};
        }
        if (hour >= 7 && hour < 11) {
            String[] q = {"Доброе утро!", "Надеюсь тебе спалось хорошо!", "Еще 5 минут!", "Думаю кто то тебе написал", "Опять вставать."};
            return new String[]{"(o^▽^o)", q[(hour - 7 + day) % q.length]};
        }
        if (hour >= 11 && hour < 18) {
            String[] q = {"Сегодня хороший день!", "Я по какал", "О на небе солнце", "Не покидай меня на долго", "Думаю не плохо было бы отдохнуть"};
            return new String[]{"(^_^)", q[(hour - 11 + day) % q.length]};
        }
        if (night) {
            String[] q = {"Чего не спишь?", "Не спишь тогда и я не буду!", "Красивая луна", "Жизнь хороша", "Думаю пора спать"};
            return new String[]{"(-.-) zZ", q[(hour + day) % q.length]};
        }
        if (night && actMin < 2) {
            if ("feed".equals(act)) {
                return new String[]{"(o_o)", "Ночной перекус. Тсс!"};
            }
            if ("pet".equals(act)) {
                return new String[]{"(=_=)", "Сонно ворчит: дай поспать"};
            }
        }
        if ("feed".equals(act) && actMin < 3) {
            if (feedCombo >= 4) {
                return new String[]{"(>_<)", "Больше не лезет!"};
            }
            if (feedCombo >= 2) {
                return new String[]{"(*^ω^*)", "Добавка — это счастье"};
            }
            return new String[]{"(^～^)", "Ням-ням, спасибо!"};
        }
        if ("pet".equals(act) && actMin < 3) {
            if (combo >= 8) {
                return new String[]{"(♥ω♥)", "Тает от нежности"};
            }
            if (combo >= 5) {
                return new String[]{"(^3^) <3", "Обожает тебя"};
            }
            if (combo >= 3) {
                return new String[]{"(^w^)", "Мурлычет"};
            }
            return new String[]{"(^o^)", "Счастье!"};
        }
        if (petMin < 20) {
            return new String[]{"(^‿^)", "Довольно улыбается"};
        }
        if (night) {
            return new String[]{"(-.-) zZ", "Спит"};
        }
        if (feedMin > 12 * 60) {
            return new String[]{"(;_;)", "Очень хочет есть"};
        }
        if (feedMin > 6 * 60) {
            return new String[]{"(._.)", "Урчит животик. Покорми?"};
        }
        if (hour >= 7 && hour < 10 && petMin > 60) {
            return new String[]{"(o^▽^o)", "Доброе утро!"};
        }
        if (petMin > 24 * 60) {
            return new String[]{"(T_T)", "Грустит без тебя"};
        }
        if (petMin > 8 * 60) {
            return new String[]{"(o_O)", "Ждёт, когда погладят"};
        }
        if ((hour + day) % 6 == 0) {
            return new String[]{"(=^･ω･^=)", "Хочет поиграть"};
        }
        if ((hour + day) % 7 == 0) {
            return new String[]{"(・_・?)", "Думает о чём-то важном"};
        }
        if (hour >= 20) {
            return new String[]{"(￣o￣) .zZ", "Зевает, скоро спать"};
        }
        if (petMin > 3 * 60) {
            return new String[]{"(-_-)", "Скучает"};
        }
        return new String[]{"(^_^)", "Всё хорошо"};
    }

    private PendingIntent actionIntent(String action, int code) {
        Intent i = new Intent(this, NotificationsService.class);
        i.setAction(action);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        if (Build.VERSION.SDK_INT >= 26) {
            return PendingIntent.getForegroundService(this, code, i, flags);
        }
        return PendingIntent.getService(this, code, i, flags);
    }

    private Notification buildNotification(boolean starting) {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null && nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Telegyou", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            ch.setSound(null, null);
            ch.enableVibration(false);
            nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(this, org.telegram.ui.LaunchActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent openPi = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder b = new NotificationCompat.Builder(this, CHANNEL);
        int telegyouIcon = getResources().getIdentifier("telegyou_notify", "drawable", getPackageName());
        b.setSmallIcon(telegyouIcon != 0 ? telegyouIcon : R.drawable.notification);
        b.setOngoing(true);
        b.setAutoCancel(false);
        b.setOnlyAlertOnce(true);
        b.setSilent(true);
        b.setShowWhen(false);
        b.setPriority(NotificationCompat.PRIORITY_LOW);
        b.setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE);
        b.setContentIntent(openPi);
        if (starting) return b.setContentTitle("Telegyou").build();
        String[] m = mood(this);
        m[1] = TelegyouLang.t(m[1]);
        b.setDeleteIntent(actionIntent(ACT_REPOST, 3));
        b.setContentTitle(m[0] + "  " + petName(this));
        b.setContentText(m[1]);
        b.addAction(0, TelegyouLang.t("Погладить"), actionIntent(ACT_PET, 1));
        b.addAction(0, TelegyouLang.t("Покормить"), actionIntent(ACT_FEED, 2));
        Notification n = b.build();
        n.flags |= Notification.FLAG_ONGOING_EVENT | Notification.FLAG_NO_CLEAR;
        return n;
    }

    private boolean goForeground() {
        return promote(false);
    }

    private boolean promote(boolean starting) {
        try {
            Notification n = buildNotification(starting);
            if (Build.VERSION.SDK_INT >= 34) {
                try {
                    startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING);
                } catch (Throwable fallback) {
                    FileLog.e(fallback);
                    startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
                }
            } else if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            } else {
                startForeground(NOTIF_ID, n);
            }
            return true;
        } catch (Throwable t) {
            FileLog.e(t);
            return false;
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        tickHandler.removeCallbacks(tick);
        TelegyouNetworkRecovery.serviceStopped();
        if (isEnabled() && !foregroundStartFailed) {
            Intent intent = new Intent("org.telegram.start");
            intent.setPackage(getPackageName());
            sendBroadcast(intent);
        }
    }
}
