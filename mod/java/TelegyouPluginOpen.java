package org.telegram.messenger;

import android.app.Activity;

import java.io.File;

/**
 * Telegyou: нажатие на файл плагина (.plugin, .py, .elyx, .eaf) в чате — предложить установку.
 * Плагины — разработка команды exteraGram (exteraSquad). Работают в версии «Telegyou + плагины».
 */
public class TelegyouPluginOpen {
    private static volatile Boolean engineAvailable;
    public static boolean available() {
        Boolean result=engineAvailable;
        if(result==null) {
            try {
                // Check the build without initializing Python, native hooks or the plugin worker.
                Class.forName("org.telegram.messenger.TelegyouPlugins",false,TelegyouPluginOpen.class.getClassLoader());
                result=true;
            } catch (ClassNotFoundException | LinkageError missing) { result=false; }
            engineAvailable=result;
        }
        return result;
    }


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
        String title=TelegyouLang.t("Плагин").toUpperCase(java.util.Locale.getDefault());
        android.text.SpannableStringBuilder tag=new android.text.SpannableStringBuilder(title+"  ·  "+info);
        tag.setSpan(new android.text.style.ReplacementSpan(){
            @Override public int getSize(android.graphics.Paint paint,CharSequence text,int start,int end,android.graphics.Paint.FontMetricsInt metrics){
                android.graphics.Paint bold=new android.graphics.Paint(paint);
                bold.setFakeBoldText(true);
                return (int)Math.ceil(bold.measureText(title))+AndroidUtilities.dp(14);
            }
            @Override public void draw(android.graphics.Canvas c,CharSequence text,int start,int end,float x,int top,int y,int bottom,android.graphics.Paint paint){
                android.graphics.Paint p=new android.graphics.Paint(paint);
                p.setColor(0xffeaddff);
                float radius=AndroidUtilities.dp(7);
                c.drawRoundRect(x,top,x+getSize(paint,text,start,end,null),bottom,radius,radius,p);
                p.setColor(0xff381e72);p.setFakeBoldText(true);
                c.drawText(title,x+AndroidUtilities.dp(7),y,p);
            }
        },0,title.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return tag;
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
