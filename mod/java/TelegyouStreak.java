package org.telegram.messenger;

import org.json.JSONArray;
import org.json.JSONObject;

import android.app.NotificationManager;
import android.content.Context;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Telegyou: система стриков (самолётики вместо огонька).
 * Стрик с человеком активируется после 3 дней общего общения.
 * Если до середины ночи (по среднему времени поясов) никто не написал — стрик обрывается.
 * Хранит статистику чата, поддерживает восстановление и импорт из плагина Streaks.
 */
public class TelegyouStreak {

    private static final String PREFS = "telegyou_streak";
    private static final int ACTIVATE_DAYS = 3;
    private static final int MAX_RECOVER = 3;
    private static final long RECOVER_WINDOW = 8L * 3600 * 1000;

    /** Запись стрика для одного диалога. */
    public static class Entry {
        public long dialogId;
        public int days = 0;
        public long lastDay = 0;
        public long lastMsgTime = 0;
        public long startTime = 0;
        public int recoverUsed = 0;
        public long recoverMonth = 0;
        public long brokenAt = 0;
        public long bestDays = 0;
        public long totalMsgs = 0;
        public long streakMsgs = 0;
        public String name = "";
        public long meDay = 0;
        public long themDay = 0;
        public boolean test = false;
    }

    /** Статистика чата. */
    public static class Stats {
        public int todayMsgs = 0;
        public int weekMsgs = 0;
        public int monthMsgs = 0;
        public long fastestReplyMs = -1;
        public long lastReplyMs = 0;
        public long totalMsgs = 0;
    }

    private static android.content.SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE);
    }

    private static String key(long dialogId) {
        return "streak_" + dialogId;
    }

    private static long today() { return localDay(System.currentTimeMillis()); }
    public static long currentDayKey() { return today(); }
    public static long dayKey(long timestamp) { return localDay(timestamp); }

    private static long localDay(long timestamp) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(timestamp);
        long year = c.get(Calendar.YEAR) - 1L;
        return year * 365L + year / 4L - year / 100L + year / 400L + c.get(Calendar.DAY_OF_YEAR) - 1L;
    }

    private static long month() {
        Calendar c = Calendar.getInstance();
        return c.get(Calendar.YEAR) * 12L + c.get(Calendar.MONTH);
    }

    public static synchronized Entry get(long dialogId) {
        try {
            String raw = prefs().getString(key(dialogId), null);
            if (raw == null) {
                return null;
            }
            JSONObject o = new JSONObject(raw);
            Entry e = new Entry();
            e.dialogId = o.getLong("d");
            e.days = o.optInt("days");
            e.lastDay = o.optLong("lastDay");
            e.lastMsgTime = o.optLong("lastMsg");
            e.startTime = o.optLong("start");
            e.recoverUsed = o.optInt("rec");
            e.recoverMonth = o.optLong("recM");
            e.brokenAt = o.optLong("broken");
            e.bestDays = o.optLong("best");
            e.totalMsgs = o.optLong("total");
            e.streakMsgs = o.optLong("streakMsgs");
            e.name = o.optString("name");
            e.meDay = o.optLong("me");
            e.themDay = o.optLong("them");
            e.test = o.optBoolean("test");
            return e;
        } catch (Throwable t) {
            return null;
        }
    }

    public static synchronized void save(Entry e) {
        try {
            JSONObject o = new JSONObject();
            o.put("d", e.dialogId);
            o.put("days", e.days);
            o.put("lastDay", e.lastDay);
            o.put("lastMsg", e.lastMsgTime);
            o.put("start", e.startTime);
            o.put("rec", e.recoverUsed);
            o.put("recM", e.recoverMonth);
            o.put("broken", e.brokenAt);
            o.put("best", e.bestDays);
            o.put("total", e.totalMsgs);
            o.put("streakMsgs", e.streakMsgs);
            o.put("name", e.name);
            o.put("me", e.meDay);
            o.put("them", e.themDay);
            o.put("test", e.test);
            prefs().edit().putString(key(e.dialogId), o.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    public static synchronized void remove(long dialogId) {
        try {
            prefs().edit().remove(key(dialogId)).apply();
        } catch (Throwable ignored) {
        }
    }

    /** Все активные/последние стрики. */
    public static ArrayList<Entry> all() {
        ArrayList<Entry> out = new ArrayList<>();
        try {
            for (java.util.Map.Entry<String, ?> en : prefs().getAll().entrySet()) {
                if (!en.getKey().startsWith("streak_")) {
                    continue;
                }
                Entry e = get(Long.parseLong(en.getKey().substring(7)));
                if (e != null) {
                    out.add(e);
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /**
     * Обновить стрик при сообщении. День засчитывается, когда за этот день написали ОБА.
     * Дни подряд складываются; пропуск целого дня обрывает стрик (8 часов на восстановление).
     */
    public static synchronized boolean onMessage(long dialogId, String name, boolean fromMe) {
        try {
            long now = System.currentTimeMillis();
            long day = today();
            Entry e = get(dialogId);
            if (e == null) {
                e = new Entry();
                e.dialogId = dialogId;
                e.startTime = now;
            }
            e.lastMsgTime = now;
            if (name != null && name.length() > 0) {
                e.name = name;
            }
            if (e.brokenAt != 0 && now - e.brokenAt > RECOVER_WINDOW) {
                // восстановить уже нельзя: начинаем заново
                e.brokenAt = 0;
                e.days = 0;
                e.test = false;
            }
            if (fromMe) {
                e.meDay = day;
            } else {
                e.themDay = day;
            }
            if (e.brokenAt == 0 && e.meDay == day && e.themDay == day && e.lastDay != day) {
                if (e.days > 0 && e.lastDay == day - 1) {
                    e.days++;
                } else {
                    e.days = 1;
                    e.startTime = now;
                    e.streakMsgs = 1;
                }
                e.lastDay = day;
                if (e.days > e.bestDays) {
                    e.bestDays = e.days;
                }
                clearBadges();
            }
            e.totalMsgs++;
            e.streakMsgs++;
            save(e);
            return e.days >= ACTIVATE_DAYS;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Завершить текущий стрик пользователем, сразу обновив ник и локальную статистику. */
    public static synchronized boolean endByUser(long dialogId) {
        Entry e = get(dialogId);
        if (e == null || e.brokenAt != 0 || e.days < ACTIVATE_DAYS) return false;
        e.brokenAt = System.currentTimeMillis();
        save(e);
        clearBadges();
        notifyBroken(e);
        return true;
    }

    /** Владелец: запустить проверочный стрик на N дней с этим чатом. */
    public static synchronized void adminStart(long dialogId, String name, int days) {
        Entry e = get(dialogId);
        if (e == null) {
            e = new Entry();
            e.dialogId = dialogId;
        }
        long now = System.currentTimeMillis();
        e.name = name == null ? "" : name;
        e.days = Math.max(1, days);
        e.bestDays = Math.max(e.bestDays, e.days);
        e.lastDay = today();
        e.meDay = e.lastDay;
        e.themDay = e.lastDay;
        e.brokenAt = 0;
        e.startTime = now - (e.days - 1) * 86400000L;
        e.lastMsgTime = now;
        e.test = true;
        save(e);
        clearBadges();
    }

    /** Владелец: отменить стрик с этим чатом. */
    public static synchronized void adminCancel(long dialogId) {
        remove(dialogId);
        clearBadges();
    }

    private static final java.util.HashMap<Long, long[]> BADGE_CACHE = new java.util.HashMap<>();

    private static void clearBadges() {
        synchronized (BADGE_CACHE) {
            BADGE_CACHE.clear();
        }
    }

    /** Сколько дней показать у имени в списке чатов (0 — не показывать). Кэш 5 секунд. */
    public static int badgeDays(long dialogId) {
        try {
            if (dialogId <= 0) {
                return 0;
            }
            long now = System.currentTimeMillis();
            synchronized (BADGE_CACHE) {
                long[] c = BADGE_CACHE.get(dialogId);
                if (c != null && now - c[1] < 5000L) {
                    return (int) c[0];
                }
            }
            Entry e = get(dialogId);
            int v = active(e) ? e.days : 0;
            synchronized (BADGE_CACHE) {
                BADGE_CACHE.put(dialogId, new long[]{v, now});
            }
            return v;
        } catch (Throwable t) {
            return 0;
        }
    }

    /** Самолётик и дни стрика у ника; оттенок постепенно меняется с длиной серии. */
    public static CharSequence decorateName(long dialogId, CharSequence name) {
        int d = badgeDays(dialogId);
        if (d <= 0 || name == null) return name;
        android.text.SpannableStringBuilder out = new android.text.SpannableStringBuilder(name);
        int start = out.length();
        out.append(" \u2708\uFE0E").append(String.valueOf(d));
        int color = d < 7 ? 0xFFB8C7D9 : d < 30 ? 0xFF63B3FF : d < 100 ? 0xFFFFC857 : 0xFFFF7B54;
        out.setSpan(new android.text.style.ForegroundColorSpan(color), start, out.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        out.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), start, out.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return out;
    }

    /** Активен ли стрик (>= порог). */
    public static boolean active(Entry e) {
        return e != null && e.days >= ACTIVATE_DAYS && e.brokenAt == 0 && e.lastDay >= today() - 1;
    }

    /** Кэшированная проверка для пилл в списке чатов (онDraw): не парсит JSON каждый раз. */
    private static final java.util.HashMap<Long, Object[]> PILL_CACHE = new java.util.HashMap<>();
    private static final long PILL_TTL = 4000L;
    private static long pillCheckAt = 0L;

    /** Вернуть true, если стрик активен. Результат кэшируется ~4 секунды. */
    public static boolean pillActive(long dialogId) {
        try {
            long now = System.currentTimeMillis();
            if (now - pillCheckAt > PILL_TTL) {
                pillCheckAt = now;
                PILL_CACHE.clear();
            }
            Object[] c = PILL_CACHE.get(dialogId);
            if (c != null && now - (Long) c[1] < PILL_TTL) {
                return (Boolean) c[0];
            }
            boolean v = active(get(dialogId));
            PILL_CACHE.put(dialogId, new Object[]{v, now});
            return v;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Проверка обрыва: если за день не написали до середины ночи. */
    public static synchronized boolean checkBreak(long dialogId) {
        try {
            Entry e = get(dialogId);
            if (e == null || e.days < ACTIVATE_DAYS || e.brokenAt != 0) {
                return false;
            }
            long now = System.currentTimeMillis();
            long day = today();
            // целый день пропущен (вчера не засчитан) — обрыв; дни сохраняются для восстановления
            if (e.lastDay < day - 1) {
                e.brokenAt = now;
                save(e);
                clearBadges();
                notifyBroken(e);
                return true;
            }
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Восстановить стрик, если прошло не больше 8 часов после обрыва. */
    public static synchronized boolean recover(long dialogId) {
        try {
            Entry e = get(dialogId);
            if (e == null || e.brokenAt == 0) {
                return false;
            }
            long now = System.currentTimeMillis();
            if (now - e.brokenAt > RECOVER_WINDOW) {
                return false;
            }
            long m = month();
            if (e.recoverMonth != m) {
                e.recoverMonth = m;
                e.recoverUsed = 0;
            }
            if (e.recoverUsed >= MAX_RECOVER) {
                return false;
            }
            e.recoverUsed++;
            e.brokenAt = 0;
            e.lastDay = today() - 1; // сегодня нужно написать друг другу, чтобы продолжить
            save(e);
            clearBadges();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Восстановлений осталось в этом месяце. */
    public static int recoverLeft(Entry e) {
        if (e == null) {
            return 0;
        }
        try {
            long m = month();
            if (e.recoverMonth != m) {
                return MAX_RECOVER;
            }
            return Math.max(0, MAX_RECOVER - e.recoverUsed);
        } catch (Throwable t) {
            return 0;
        }
    }

    // ---- статистика чата ----

    private static String statKey(long dialogId) {
        return "stats_" + dialogId;
    }

    private static String sentKey(long dialogId) {
        return "sent_" + dialogId;
    }

    /** Время моей последней отправленной сообщения в диалоге. */
    public static long lastSent(long dialogId) {
        try {
            return prefs().getLong(sentKey(dialogId), 0L);
        } catch (Throwable t) {
            return 0L;
        }
    }

    public static synchronized Stats stats(long dialogId) {
        Stats s = new Stats();
        try {
            String raw = prefs().getString(statKey(dialogId), null);
            if (raw == null) {
                return s;
            }
            JSONObject o = new JSONObject(raw);
            s.todayMsgs = o.optInt("today");
            s.weekMsgs = o.optInt("week");
            s.monthMsgs = o.optInt("month");
            s.fastestReplyMs = o.optLong("fast");
            s.lastReplyMs = o.optLong("last");
            s.totalMsgs = o.optLong("total");
        } catch (Throwable ignored) {
        }
        return s;
    }

    /** Запишем день, с которого считаются дневные счётчики (для инкрементного подсчёта). */
    private static final String STAT_DAY_KEY = "statDay_";

    private static long statDay(long dialogId) {
        try {
            return prefs().getLong(STAT_DAY_KEY + dialogId, 0L);
        } catch (Throwable t) {
            return 0L;
        }
    }

    /** Инкрементная запись статистики: +1 к счётчикам, пересчёт истории — только при смене дня. */
    public static synchronized void recordStats(long dialogId, boolean fromMe, long prevTime) {
        try {
            long now = System.currentTimeMillis();
            Stats s = stats(dialogId);
            long day = today();

            if (!fromMe && prevTime > 0) {
                long reply = now - prevTime;
                if (s.fastestReplyMs < 0 || reply < s.fastestReplyMs) {
                    s.fastestReplyMs = reply;
                }
            }
            s.lastReplyMs = now;
            s.totalMsgs++;

            // запомним время моей отправки для расчёта скорости ответа
            if (fromMe) {
                prefs().edit().putLong(sentKey(dialogId), now).apply();
            }

            // Exact local counters; do not derive message totals from the sampled chart history.
            android.content.SharedPreferences p = prefs();
            long weekKey = day - (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - 1);
            long monthKey = month();
            long oldDay = p.getLong(STAT_DAY_KEY + dialogId, Long.MIN_VALUE);
            long oldWeek = p.getLong("statWeek_" + dialogId, Long.MIN_VALUE);
            long oldMonth = p.getLong("statMonth_" + dialogId, Long.MIN_VALUE);
            s.todayMsgs = oldDay == day ? s.todayMsgs + 1 : 1;
            s.weekMsgs = oldWeek == weekKey ? s.weekMsgs + 1 : 1;
            s.monthMsgs = oldMonth == monthKey ? s.monthMsgs + 1 : 1;
            p.edit().putLong(STAT_DAY_KEY + dialogId, day)
                    .putLong("statWeek_" + dialogId, weekKey)
                    .putLong("statMonth_" + dialogId, monthKey).apply();

            JSONObject o = new JSONObject();
            o.put("today", s.todayMsgs);
            o.put("week", s.weekMsgs);
            o.put("month", s.monthMsgs);
            o.put("fast", s.fastestReplyMs);
            o.put("last", s.lastReplyMs);
            o.put("total", s.totalMsgs);
            prefs().edit().putString(statKey(dialogId), o.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    private static JSONArray history(long dialogId) {
        try {
            String raw = prefs().getString("hist_" + dialogId, "[]");
            return new JSONArray(raw);
        } catch (Throwable t) {
            return new JSONArray();
        }
    }

    public static synchronized void recordHistory(long dialogId) {
        try {
            android.content.SharedPreferences p = prefs();
            long day = today();
            String prefix = "histCount_" + dialogId + "_";
            String lastKey = "histDay_" + dialogId;
            long previousDay = p.getLong(lastKey, Long.MIN_VALUE);
            android.content.SharedPreferences.Editor edit = p.edit();
            edit.putInt(prefix + day, p.getInt(prefix + day, 0) + 1).putLong(lastKey, day);
            if (previousDay != day) {
                for (String key : p.getAll().keySet()) {
                    if (key.startsWith(prefix)) {
                        try {
                            long storedDay = Long.parseLong(key.substring(prefix.length()));
                            if (storedDay < day - 90) edit.remove(key);
                        } catch (NumberFormatException ignored) { }
                    }
                }
            }
            edit.apply();
        } catch (Throwable ignored) { }
    }

    /** Exact per-day message totals for the recent chart. */
    public static int[] dailyCounts(long dialogId, int days) {
        int[] result = new int[Math.max(0, days)];
        try {
            long end = today();
            String prefix = "histCount_" + dialogId + "_";
            for (int i = 0; i < result.length; i++) result[i] = prefs().getInt(prefix + (end - (result.length - 1 - i)), 0);
        } catch (Throwable ignored) { }
        return result;
    }

    /** Импорт статистики из плагина Streaks (exteraGram). */
    public static synchronized boolean importFromStreaks(long dialogId, int days, int msgs) {
        try {
            Entry e = get(dialogId);
            if (e == null) {
                e = new Entry();
                e.dialogId = dialogId;
                e.startTime = System.currentTimeMillis();
            }
            e.days = Math.max(e.days, days);
            e.bestDays = Math.max(e.bestDays, days);
            e.totalMsgs += msgs;
            e.lastDay = today();
            e.brokenAt = 0;
            save(e);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Универсальная точка для hook: обновляет стрик + статистику + историю. */
    public static void record(final long dialogId, final String name, final boolean fromMe) {
        // не тормозим поток сети/отправки: вся работа с prefs и JSON — в фоне
        try {
            Utilities.globalQueue.postRunnable(new Runnable() {
                @Override
                public void run() {
                    try {
                        onMessage(dialogId, name, fromMe);
                        recordStats(dialogId, fromMe, fromMe ? 0 : lastSent(dialogId));
                        recordHistory(dialogId);
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    /** Последовательно обновить все стрики: проверить обрыв и отметить, что нужен попуп. */
    public static synchronized void tickAll() {
        try {
            long now = System.currentTimeMillis();
            long deadline = deadlineMs();
            long twoHours = 2L * 3600 * 1000;
            for (Entry e : all()) {
                if (e.days < ACTIVATE_DAYS || e.brokenAt != 0) {
                    continue;
                }
                checkBreak(e.dialogId);
                Entry fresh = get(e.dialogId);
                if (fresh == null || fresh.brokenAt != 0 || fresh.days < ACTIVATE_DAYS) {
                    continue;
                }
                long left = deadline - now;
                if (fresh.lastDay != today() && left < twoHours && left >= 0) {
                    // уже предупреждали? ключ "warn_" + dialogId + "_" + day
                    long day = today();
                    String wk = "warn_" + fresh.dialogId + "_" + day;
                    if (!prefs().getBoolean(wk, false)) {
                        prefs().edit().putBoolean(wk, true).apply();
                        notifyDeadline(fresh, left);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** Локальное уведомление об обрыве с доступом к чату и сохранённой статистике. */
    private static void notifyBroken(Entry e) {
        try {
            Context c = ApplicationLoader.applicationContext;
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            String name = e.name == null || e.name.length() == 0 ? "чатом" : e.name;
            android.app.Notification.Builder b;
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                if (nm.getNotificationChannel("telegyou_streaks") == null)
                    nm.createNotificationChannel(new android.app.NotificationChannel("telegyou_streaks", TelegyouLang.t("Стрики"), NotificationManager.IMPORTANCE_DEFAULT));
                b = new android.app.Notification.Builder(c, "telegyou_streaks");
            } else b = new android.app.Notification.Builder(c);
            android.content.Intent open = new android.content.Intent(c, org.telegram.ui.LaunchActivity.class);
            open.setAction("com.tmessages.openchat.streak." + e.dialogId);
            open.setFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP | android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            if (e.dialogId > 0) open.putExtra("userId", e.dialogId); else open.putExtra("chatId", -e.dialogId);
            open.putExtra("currentAccount", UserConfig.selectedAccount);
            android.app.PendingIntent pi = android.app.PendingIntent.getActivity(c, (int) (e.dialogId ^ (e.dialogId >>> 32)), open,
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT | android.app.PendingIntent.FLAG_IMMUTABLE);
            android.app.Notification n = b.setContentTitle(TelegyouLang.t("Стрик завершён"))
                    .setContentText(name + ": " + e.days + " дн. · " + e.streakMsgs + " сообщений за серию. Статистика сохранена в профиле чата.")
                    .setSmallIcon(android.R.drawable.ic_dialog_info).setContentIntent(pi).setAutoCancel(true).build();
            nm.notify("telegyou_streak_broken_" + e.dialogId, 700002, n);
        } catch (Throwable ignored) { }
    }

    /** Показать уведомление о стрике, который скоро закончится. */
    private static void notifyDeadline(Entry e, long left) {
        try {
            String msg = "Стрик с " + (e.name != null && e.name.length() > 0 ? e.name : "чатом")
                    + " заканчивается через " + formatDuration(left) + ". Не забудь написать до полуночи!";
            NotificationManager nm = (NotificationManager) ApplicationLoader.applicationContext
                    .getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) {
                return;
            }
            android.app.Notification.Builder nb;
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                android.app.NotificationChannel ch = new android.app.NotificationChannel("telegyou_streaks", TelegyouLang.t("Стрики"), NotificationManager.IMPORTANCE_DEFAULT);
                nm.createNotificationChannel(ch);
                nb = new android.app.Notification.Builder(ApplicationLoader.applicationContext, "telegyou_streaks");
            } else {
                nb = new android.app.Notification.Builder(ApplicationLoader.applicationContext);
            }
            android.content.Intent open = new android.content.Intent(ApplicationLoader.applicationContext, org.telegram.ui.LaunchActivity.class);
            open.setAction("com.tmessages.openchat.streak.warn." + e.dialogId);
            open.setFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP | android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            if (e.dialogId > 0) open.putExtra("userId", e.dialogId); else open.putExtra("chatId", -e.dialogId);
            open.putExtra("currentAccount", UserConfig.selectedAccount);
            android.app.PendingIntent pi = android.app.PendingIntent.getActivity(ApplicationLoader.applicationContext,
                    (int) (e.dialogId ^ (e.dialogId >>> 32)), open,
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT | android.app.PendingIntent.FLAG_IMMUTABLE);
            android.app.Notification n = nb
                    .setContentTitle(TelegyouLang.t("Стрик заканчивается"))
                    .setContentText(msg)
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .build();
            nm.notify("telegyou_streak_" + e.dialogId, 700001, n);
        } catch (Throwable ignored) {
        }
    }

    /** Включить/выключить попуп-предупреждения (по умолчанию — включено). */
    public static boolean popupsEnabled() {
        return prefs().getBoolean("streak_popups", true);
    }

    public static void setPopupsEnabled(boolean v) {
        try {
            prefs().edit().putBoolean("streak_popups", v).apply();
        } catch (Throwable ignored) {
        }
    }

    /** Среднее время до конца стрика (по среднему поясу). */
    public static long deadlineMs() {
        try {
            Calendar c = Calendar.getInstance();
            c.set(Calendar.HOUR_OF_DAY, 0);
            c.set(Calendar.MINUTE, 0);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            c.add(Calendar.DAY_OF_YEAR, 1);
            return c.getTimeInMillis();
        } catch (Throwable t) {
            return System.currentTimeMillis() + 86400000L;
        }
    }

    public static String formatDeadline(long ms) {
        try {
            SimpleDateFormat f = new SimpleDateFormat("HH:mm", Locale.getDefault());
            return f.format(new Date(ms));
        } catch (Throwable t) {
            return "";
        }
    }

    public static String formatDuration(long ms) {
        try {
            long h = ms / 3600000L;
            long m = (ms % 3600000L) / 60000L;
            return h + "ч " + m + "м";
        } catch (Throwable t) {
            return "";
        }
    }
}
