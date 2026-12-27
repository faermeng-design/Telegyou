package org.telegram.ui;

import android.app.Activity;
import org.telegram.ui.ActionBar.AlertDialog;

public final class TelegyouRelease {
    private static final int BUILD = 0; // filled by 098-release

    static boolean pending(Activity a) {
        return a != null && !a.isFinishing() && !a.isDestroyed()
                && a.getSharedPreferences("telegyou_release", 0).getInt("seen_401_settings", 0) < BUILD;
    }

    static void show(Activity a) {
        if (a == null || a.isFinishing() || a.isDestroyed() || a.getWindow() == null
                || !a.getWindow().getDecorView().isAttachedToWindow()) return;
        try {
            new AlertDialog.Builder(a)
            .setTitle("Что нового в Telegyou" + " 4.0.1 · " + BUILD)
            .setMessage("Чаты и каналы. Исправили контраст сообщений и ссылок в цветных темах."
                + "\n\n" + "Настройки. Исправили наложение аватара и текста при переходе между вкладками."
                + "\n\n" + "Снег. В разделе «Дизайн → Эффекты» можно выбрать 30, 60, 90, 120 или 144 FPS. Частота зависит от экрана и режима энергосбережения."
                + "\n\n" + "Запуск. Добавили проверку сохранённых настроек оформления при обновлении приложения.")
            .setPositiveButton("Понятно", null).show();
        } catch (android.view.WindowManager.BadTokenException closing) { return; }
        a.getSharedPreferences("telegyou_release", 0).edit().putInt("seen_401_settings", BUILD).apply();
    }
}

