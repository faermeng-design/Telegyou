package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.ui.ActionBar.Theme;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/** Telegyou: переключение между двумя дизайнами интерфейса. */
public class TelegyouDesignSwitch {

    public static final String EXPRESSIVE = "expressive"; // мой дизайн (M3 Expressive)
    public static final String LOOK = "look";            // дизайн второго разработчика (Black/look)

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("telegyou_theme", Context.MODE_PRIVATE);
    }

    /** Какой дизайн активен: expressive или look. */
    public static String mode() {
        try {
            return prefs().getString("design_mode", EXPRESSIVE);
        } catch (Throwable t) {
            return EXPRESSIVE;
        }
    }

    public static void setMode(String mode) {
        try {
            prefs().edit().putString("design_mode", EXPRESSIVE.equals(mode) ? EXPRESSIVE : LOOK).apply();
        } catch (Throwable ignored) {
        }
        version++;
    }

    public static boolean expressive() {
        return EXPRESSIVE.equals(mode());
    }

    public static boolean look() {
        return LOOK.equals(mode());
    }

    /** Toggle the M3 appearance without replacing a user's unrelated Telegram theme. */
    public static void setM3Enabled(boolean enabled) {
        if (enabled) {
            setMode(EXPRESSIVE);
            TelegyouExpressive.setDesign(true);
            apply();
            return;
        }
        TelegyouExpressive.setDesign(false);
        Theme.ThemeInfo current = Theme.getCurrentTheme();
        if (current != null && current.name != null && current.name.startsWith("Telegyou Expressive")) {
            boolean dark = Theme.isCurrentThemeDark();
            Theme.ThemeInfo nativeTheme = Theme.getTheme(dark ? "Night" : "Blue");
            if (nativeTheme != null) Theme.applyTheme(nativeTheme, true, dark);
        }
    }

    /** Растёт при смене дизайна, чтобы страницы перерисовывались. */
    public static int version = 0;

    /** Применить выбранный дизайн: для look — тему Telegyou Black, для expressive — тему Telegyou Expressive. */
    public static void apply() {
        try {
            if (look()) {
                applyAsset("black.attheme", "telegyou-black-source.attheme", "Telegyou Black");
            } else if (!Theme.isCurrentThemeDark() && Theme.selectedAutoNightType == Theme.AUTO_NIGHT_TYPE_NONE) {
                applyAsset("expressive.attheme", "telegyou-expressive-source.attheme", "Telegyou Expressive");
            }
        } catch (Throwable ignored) {
        }
    }

    private static void applyAsset(String asset, String fileName, String themeName) throws Exception {
        File file = new File(ApplicationLoader.getFilesDirFixed(), fileName);
        try (InputStream in = ApplicationLoader.applicationContext.getAssets().open("telegyou/" + asset);
             FileOutputStream out = new FileOutputStream(file)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
        }
        Theme.ThemeInfo info = Theme.applyThemeFile(file, themeName, null, false);
        if (info != null) {
            ApplicationLoader.applicationContext.getSharedPreferences("themeconfig", Context.MODE_PRIVATE)
                    .edit().putString("lastDayTheme", info.getKey()).apply();
            if (Theme.selectedAutoNightType != Theme.AUTO_NIGHT_TYPE_NONE) Theme.checkAutoNightThemeConditions(true);
        }
    }

    private static final int BLACK_VERSION = 2;

    /** Если стоит старая тема Telegyou Black — один раз заменить её новой (в старой не хватало цветов). */
    public static boolean refreshBlack() {
        try {
            android.content.SharedPreferences p = ApplicationLoader.applicationContext.getSharedPreferences("telegyou_black", Context.MODE_PRIVATE);
            if (p.getInt("version", 0) >= BLACK_VERSION) {
                return false;
            }
            Theme.ThemeInfo cur = Theme.getCurrentTheme();
            if (cur == null || cur.name == null || !cur.name.startsWith("Telegyou Black")) {
                p.edit().putInt("version", BLACK_VERSION).apply();
                return false;
            }
            File file = new File(ApplicationLoader.getFilesDirFixed(), "telegyou-black-source.attheme");
            try (InputStream in = ApplicationLoader.applicationContext.getAssets().open("telegyou/black.attheme");
                 FileOutputStream out = new FileOutputStream(file)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
            }
            if (Theme.applyThemeFile(file, "Telegyou Black", null, false) == null) {
                return false;
            }
            p.edit().putInt("version", BLACK_VERSION).apply();
            return true;
        } catch (Throwable t) {
            org.telegram.messenger.FileLog.e(t);
            return false;
        }
    }
}
