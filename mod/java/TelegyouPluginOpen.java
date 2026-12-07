package org.telegram.messenger;

import android.app.Activity;

import java.io.File;

/**
 * Telegyou: нажатие на файл плагина (.plugin, .py, .elyx, .eaf) в чате — предложить установку.
 * Плагины — разработка команды exteraGram (exteraSquad). Работают в версии «Telegyou + плагины».
 */
public class TelegyouPluginOpen {

    public static boolean isPlugin(String name) {
        if (name == null) {
            return false;
        }
        String n = name.toLowerCase();
        return n.endsWith(".plugin") || n.endsWith(".elyx") || n.endsWith(".eaf") || n.endsWith(".elyx.zip") || n.endsWith(".eaf.zip");
    }

    /** .py считается плагином, только если внутри есть метаданные плагина (__id__ / BasePlugin). */
    public static boolean isPlugin(File f, String name) {
        if (isPlugin(name)) {
            return true;
        }
        if (f == null || name == null || !name.toLowerCase().endsWith(".py") || f.length() > 8L * 1024 * 1024) {
            return false;
        }
        try {
            java.io.FileInputStream in = new java.io.FileInputStream(f);
            byte[] b = new byte[(int) Math.min(f.length(), 32768)];
            int n = in.read(b);
            in.close();
            String t = n > 0 ? new String(b, 0, n, "UTF-8") : "";
            return t.contains("__id__") || t.contains("BasePlugin");
        } catch (Throwable t) {
            return false;
        }
    }

    /** Подпись для файла в чате: «🧩 Плагин». */
    public static CharSequence label(CharSequence info, android.graphics.Paint.FontMetricsInt fm) {
        return Emoji.replaceEmoji("\uD83E\uDDE9 " + TelegyouLang.t("Плагин") + " \u00b7 " + info, fm, false);
    }

    public static boolean open(Activity a, File f, String name) {
        if (a == null || f == null || !isPlugin(f, name)) {
            return false;
        }
        try {
            Class<?> c = Class.forName("org.telegram.messenger.TelegyouPlugins");
            c.getMethod("offerInstall", Activity.class, File.class, String.class).invoke(null, a, f, name);
            return true;
        } catch (ClassNotFoundException e) {
            try {
                org.telegram.ui.ActionBar.AlertDialog.Builder b = new org.telegram.ui.ActionBar.AlertDialog.Builder(a);
                b.setTitle(TelegyouLang.t("Это плагин exteraGram"));
                b.setMessage(TelegyouLang.t("Плагины работают в версии «Telegyou + плагины». Скачайте её в канале мода @telegyoumod."));
                b.setPositiveButton("OK", null);
                b.show();
                return true;
            } catch (Throwable ignored) {
                return false;
            }
        } catch (Throwable t) {
            FileLog.e(t);
            return false;
        }
    }
}
