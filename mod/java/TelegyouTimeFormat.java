package org.telegram.messenger;

import android.content.Context;
import android.text.format.DateFormat;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Optional seconds in message and read-receipt clocks. */
public final class TelegyouTimeFormat {
    private static volatile SimpleDateFormat formatter;
    private static volatile String formatterKey;

    private TelegyouTimeFormat() { }

    public static boolean secondsEnabled() {
        try {
            return ApplicationLoader.applicationContext.getSharedPreferences("telegyou_display", Context.MODE_PRIVATE)
                    .getBoolean("show_seconds", false);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void setSecondsEnabled(boolean enabled) {
        try {
            ApplicationLoader.applicationContext.getSharedPreferences("telegyou_display", Context.MODE_PRIVATE)
                    .edit().putBoolean("show_seconds", enabled).apply();
        } catch (Throwable ignored) { }
        formatter = null;
        formatterKey = null;
    }

    public static String format(long millis) {
        if (!secondsEnabled()) {
            return LocaleController.getInstance().getFormatterDay().format(new Date(millis));
        }
        try {
            LocaleController.LocaleInfo localeInfo = LocaleController.getInstance().getCurrentLocaleInfo();
            Locale locale = localeInfo == null || localeInfo.shortName == null
                    ? Locale.getDefault() : Locale.forLanguageTag(localeInfo.shortName.replace('_', '-'));
            boolean is24 = DateFormat.is24HourFormat(ApplicationLoader.applicationContext);
            String key = locale.toLanguageTag() + ":" + is24;
            SimpleDateFormat current = formatter;
            if (current == null || !key.equals(formatterKey)) {
                String skeleton = is24 ? "HHmmss" : "hmmss";
                current = new SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale);
                formatterKey = key;
                formatter = current;
            }
            return current.format(new Date(millis));
        } catch (Throwable ignored) {
            return LocaleController.getInstance().getFormatterDay().format(new Date(millis));
        }
    }
}
