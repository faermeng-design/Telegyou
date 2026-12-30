package org.telegram.ui;

import android.app.Activity;
import org.telegram.ui.ActionBar.AlertDialog;

public final class TelegyouRelease {
    static final int BUILD = 0; // filled by 098-release

    static boolean pending(Activity a) {
        return a != null && !a.isFinishing() && !a.isDestroyed()
                && a.getSharedPreferences("telegyou_release", 0).getInt("seen_501", 0) < BUILD;
    }

    static void show(Activity a) {
        if (a == null || a.isFinishing() || a.isDestroyed() || a.getWindow() == null
                || !a.getWindow().getDecorView().isAttachedToWindow()) return;
        try {
            new AlertDialog.Builder(a)
            .setTitle("Что нового в Telegyou" + " 5.0.1 · " + BUILD)
            .setMessage("Плагины. В разделе плагинов можно проверить, работает ли перехват Java на устройстве. Ускорили повторную установку перехватов."
                + "\n\n" + "Прокси. Исправили ошибки при обновлении списка и автоматическом переключении серверов."
                + "\n\n" + "Снег. Убрали замедление при прокрутке. Отключение сугробов теперь действует и на поле ввода."
                + "\n\n" + "Кружочки. Опустили кнопку FPS и приблизили меню к ней."
                + "\n\n" + "Система плагинов основана на exteraGram (exteraSquad). Исходный код и условия GPLv3+ доступны по кнопке exteraGram.")
            .setNegativeButton("exteraGram", (d,i) -> org.telegram.messenger.browser.Browser.openUrl(a, "https://github.com/exteraSquad/exteraGram"))
            .setNeutralButton("Диагностика", (d,i) -> TelegyouCrash.show(a))
            .setPositiveButton("Понятно", null).show();
        } catch (android.view.WindowManager.BadTokenException closing) { return; }
        a.getSharedPreferences("telegyou_release", 0).edit().putInt("seen_501", BUILD).apply();
    }
}

