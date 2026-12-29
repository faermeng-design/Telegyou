package org.telegram.ui;

import android.app.Activity;
import org.telegram.ui.ActionBar.AlertDialog;

public final class TelegyouRelease {
    static final int BUILD = 0; // filled by 098-release

    static boolean pending(Activity a) {
        return a != null && !a.isFinishing() && !a.isDestroyed()
                && a.getSharedPreferences("telegyou_release", 0).getInt("seen_410", 0) < BUILD;
    }

    static void show(Activity a) {
        if (a == null || a.isFinishing() || a.isDestroyed() || a.getWindow() == null
                || !a.getWindow().getDecorView().isAttachedToWindow()) return;
        try {
            new AlertDialog.Builder(a)
            .setTitle("Что нового в Telegyou" + " 4.1.0 · " + BUILD)
            .setMessage("Чаты. Улучшено восстановление загрузки истории, в том числе в темах групп и при возврате к сохранённой позиции."
                + "\n\n" + "Стабильность. Ускорен запуск службы уведомлений. В разделе «Что нового» доступна диагностика последнего сбоя."
                + "\n\n" + "Снег. Исправлено возобновление эффекта после скрытия окна и возвращения в приложение. Добавлена защита от некорректных настроек скорости и размера."
                + "\n\n" + "Сохранения. Неподтверждённый прогресс квестов сохраняется на устройстве и повторно отправляется без двойного начисления."
                + "\n\n" + "Сервер. Оптимизирован обмен данными и кеширование. Во время сбоев повторные обращения к базе выполняются с паузой, чтобы снизить нагрузку."
                + "\n\n" + "Резервные копии. Настроено автоматическое зашифрованное копирование базы в отдельное хранилище и дополнительное резервирование при приближении к лимитам.")
            .setNeutralButton("Диагностика", (d,i) -> TelegyouCrash.show(a))
            .setPositiveButton("Понятно", null).show();
        } catch (android.view.WindowManager.BadTokenException closing) { return; }
        a.getSharedPreferences("telegyou_release", 0).edit().putInt("seen_410", BUILD).apply();
    }
}

