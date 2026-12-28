package org.telegram.ui;

import android.app.Activity;
import org.telegram.ui.ActionBar.AlertDialog;

public final class TelegyouRelease {
    private static final int BUILD = 0; // filled by 098-release

    static boolean pending(Activity a) {
        return a != null && !a.isFinishing() && !a.isDestroyed()
                && a.getSharedPreferences("telegyou_release", 0).getInt("seen_402_settings", 0) < BUILD;
    }

    static void show(Activity a) {
        if (a == null || a.isFinishing() || a.isDestroyed() || a.getWindow() == null
                || !a.getWindow().getDecorView().isAttachedToWindow()) return;
        try {
            new AlertDialog.Builder(a)
            .setTitle("Что нового в Telegyou" + " 4.0.2 · " + BUILD)
            .setMessage("Инвентарь и квесты используют цвета темы. Во вкладке «Ник» можно подобрать цвет или примерить дизайн вместе с бейджем."
                + "\n\n" + "Редактор профиля теперь открывается из верхней части инвентаря. Перетаскивайте элементы прямо на баннере и меняйте их размер."
                + "\n\n" + "Нажмите ✓ для сохранения или ✕ для отмены и подтвердите выбор.")
            .setPositiveButton("Понятно", null).show();
        } catch (android.view.WindowManager.BadTokenException closing) { return; }
        a.getSharedPreferences("telegyou_release", 0).edit().putInt("seen_402_settings", BUILD).apply();
    }
}

