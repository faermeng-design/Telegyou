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
            .setMessage("Каталог плагинов запоминает репозитории. «Пульс ввода» можно установить прямо из каталога."
                + "\n\n" + "Открывайте бота через инвентарь или квесты в профиле. После входа прогресс приветственного квеста синхронизируется с сервером."
                + "\n\n" + "Для чатов со звуком и без него можно выбрать разные цвета счётчиков. В Material 3 доступны свои обои."
                + "\n\n" + "При ответе на удалённый текст в черновик вставляется цитата. Проверка обновлений запускается вручную."
                + "\n\n" + "Система плагинов основана на exteraGram (exteraSquad). Исходный код и условия GPLv3+ доступны по кнопке exteraGram.")
            .setNegativeButton("exteraGram", (d,i) -> org.telegram.messenger.browser.Browser.openUrl(a, "https://github.com/exteraSquad/exteraGram"))
            .setNeutralButton("Диагностика", (d,i) -> TelegyouCrash.show(a))
            .setPositiveButton("Понятно", null).show();
        } catch (android.view.WindowManager.BadTokenException closing) { return; }
        a.getSharedPreferences("telegyou_release", 0).edit().putInt("seen_500", BUILD).apply();
    }
}

