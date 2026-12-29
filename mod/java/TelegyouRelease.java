package org.telegram.ui;

import android.app.Activity;
import org.telegram.ui.ActionBar.AlertDialog;

public final class TelegyouRelease {
    static final int BUILD = 0; // filled by 098-release

    static boolean pending(Activity a) {
        return a != null && !a.isFinishing() && !a.isDestroyed()
                && a.getSharedPreferences("telegyou_release", 0).getInt("seen_411", 0) < BUILD;
    }

    static void show(Activity a) {
        if (a == null || a.isFinishing() || a.isDestroyed() || a.getWindow() == null
                || !a.getWindow().getDecorView().isAttachedToWindow()) return;
        try {
            new AlertDialog.Builder(a)
            .setTitle("Что нового в Telegyou" + " 4.1.1 · " + BUILD)
            .setMessage("Подключение к серверу. Новая плавающая панель ввода кода поверх бота, вставка из буфера обмена, состояние подключения и окно успешной привязки. Панель использует текущую тему и значок Telegyou."
                + "\n\n" + "Отмена подключения. Привязку можно отменить после перехода в бота и во время запроса. Ответ отменённой попытки не устанавливает сессию на устройстве. Ошибка кода остаётся в панели для исправления."
                + "\n\n" + "Предпросмотр трансляции. Новый нативный экран по макету с выбором экрана, фронтальной и основной камеры, сеткой, размытым фоном и масштабом предпросмотра. Разрешение на захват по-прежнему запрашивает Android."
                + "\n\n" + "Демонстрация экрана. Добавлена обработка изменения захватываемой области на новых версиях Android и остановки трансляции системой. При отмене системного разрешения предпросмотр остаётся доступен для повторной попытки."
                + "\n\n" + "Запись Telegyou. Предпросмотр предупреждает о запрете захвата и позволяет явно разрешить запись обычных экранов. Защищённые экраны сохраняют ограничения. Управление звонком остаётся в дизайне мода во время трансляции."
                + "\n\n" + "Сервер. Включена защита от частых одинаковых запросов и временное ограничение по пользователю. Прогресс квестов передаётся пакетами с защитой от повторного начисления.")
            .setNeutralButton("Диагностика", (d,i) -> TelegyouCrash.show(a))
            .setPositiveButton("Понятно", null).show();
        } catch (android.view.WindowManager.BadTokenException closing) { return; }
        a.getSharedPreferences("telegyou_release", 0).edit().putInt("seen_411", BUILD).apply();
    }
}

