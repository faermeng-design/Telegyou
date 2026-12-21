package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;

/** Local options for the profile date line. */
public final class TelegyouDateDisplay {
    private static final String PREFS = "telegyou_profile_dates";
    private static final String CHANNELS = "show_channels";
    private static final String GROUPS = "show_groups";
    private static final String PRIVATE = "show_private";

    private TelegyouDateDisplay() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static volatile boolean cLoaded;
    private static volatile boolean cChannels = true;
    private static volatile boolean cGroups = true;
    private static volatile boolean cPrivate = true;

    private static void ensureCache() {
        if (cLoaded || ApplicationLoader.applicationContext == null) {
            return;
        }
        try {
            SharedPreferences p = prefs();
            cChannels = p.getBoolean(CHANNELS, true);
            cGroups = p.getBoolean(GROUPS, true);
            cPrivate = p.getBoolean(PRIVATE, true);
            cLoaded = true;
        } catch (Throwable ignored) {
        }
    }

    public static boolean showChannels() {
        ensureCache();
        return cChannels;
    }

    public static boolean showGroups() {
        ensureCache();
        return cGroups;
    }

    public static boolean showPrivate() {
        ensureCache();
        return cPrivate;
    }

    public static void setShowChannels(boolean value) {
        ensureCache();
        cChannels = value;
        try { prefs().edit().putBoolean(CHANNELS, value).apply(); } catch (Throwable ignored) { }
    }

    public static void setShowGroups(boolean value) {
        ensureCache();
        cGroups = value;
        try { prefs().edit().putBoolean(GROUPS, value).apply(); } catch (Throwable ignored) { }
    }

    public static void setShowPrivate(boolean value) {
        ensureCache();
        cPrivate = value;
        try { prefs().edit().putBoolean(PRIVATE, value).apply(); } catch (Throwable ignored) { }
    }
}
