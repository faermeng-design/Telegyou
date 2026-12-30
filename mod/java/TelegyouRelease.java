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
            .setMessage("Плагины теперь сразу под Telegyou. Исправили автозапуск и добавили кнопки настроек, журнал и обновление интерфейса. Для Kangel доступны каталог и обновления."
                + "\n\n" + "Плагины. В сборке с плагинами добавили события запросов, ответов и обновлений Telegram, поддержку перехвата Java-методов и новые библиотеки Python."
                + "\n\n" + "Система плагинов основана на exteraGram (exteraSquad). Исходный код и условия GPLv3+ доступны по кнопке exteraGram."
                + "\n\n" + "Подключение к серверу. Поле ввода восстанавливается после пересоздания окна. При повторном открытии бота сохраняется активная попытка входа."
                + "\n\n" + "Кружочки. В меню остались 30 и 60 FPS. Удерживайте кнопку масштаба и ведите пальцем вправо или влево для плавного приближения или отдаления."
                + "\n\n" + "Оформление. Ускорили отрисовку снега, вписали круглый аватар в панель чата и сохранили тёмную тему при переходе на Material 3.")
            .setNegativeButton("exteraGram", (d,i) -> org.telegram.messenger.browser.Browser.openUrl(a, "https://github.com/exteraSquad/exteraGram"))
            .setNeutralButton("Диагностика", (d,i) -> TelegyouCrash.show(a))
            .setPositiveButton("Понятно", null).show();
        } catch (android.view.WindowManager.BadTokenException closing) { return; }
        a.getSharedPreferences("telegyou_release", 0).edit().putInt("seen_500", BUILD).apply();
    }
}

