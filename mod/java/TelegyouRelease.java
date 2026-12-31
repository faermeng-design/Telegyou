package org.telegram.ui;

import android.app.Activity;
import org.telegram.ui.ActionBar.AlertDialog;

public final class TelegyouRelease {
    static final int BUILD = 0; // filled by 098-release

    static boolean pending(Activity a) {
        return a != null && !a.isFinishing() && !a.isDestroyed()
                && a.getSharedPreferences("telegyou_release", 0).getInt("seen_500", 0) < BUILD;
    }

    static void show(Activity a) {
        if (a == null || a.isFinishing() || a.isDestroyed() || a.getWindow() == null
                || !a.getWindow().getDecorView().isAttachedToWindow()) return;
        try {
            new AlertDialog.Builder(a)
            .setTitle("Что нового в Telegyou" + " 5.0.0 · " + BUILD)
            .setMessage("Плагины. Новое меню Material 3, бирюзовые акценты безопасного режима и журнал с поиском и фильтрами. В каталоге Kangel Plugins-Store доступны группы, сортировка и локальный подбор по задаче. Установка из каталога или файла теперь включает проверку рисков. В обычной версии меню плагинов скрыто."
                + "\n\n" + "Чаты. Фон Material 3 по умолчанию чёрный, доступны свои цвета и обои. Исправлены границы ников и статусов в широкой верхней панели, аватары круглые."
                + "\n\n" + "Профиль. Стрик виден только в чужих профилях и не наследует оформление ника. Исправлен вылет при загрузке подарков."
                + "\n\n" + "Уведомления. Включённая фоновая служба теперь восстанавливает соединение при обрыве транспорта."
                + "\n\n" + "Система плагинов основана на exteraGram (exteraSquad). Исходный код и условия GPLv3+ доступны по кнопке exteraGram.")
            .setNegativeButton("exteraGram", (d,i) -> org.telegram.messenger.browser.Browser.openUrl(a, "https://github.com/exteraSquad/exteraGram"))
            .setNeutralButton("Диагностика", (d,i) -> TelegyouCrash.show(a))
            .setPositiveButton("Понятно", null).show();
        } catch (android.view.WindowManager.BadTokenException closing) { return; }
        a.getSharedPreferences("telegyou_release", 0).edit().putInt("seen_500", BUILD).apply();
    }
}

