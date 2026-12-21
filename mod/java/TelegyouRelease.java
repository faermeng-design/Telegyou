package org.telegram.ui;

import android.app.Activity;
import org.telegram.ui.ActionBar.AlertDialog;

public final class TelegyouRelease {
    private static final int BUILD = 0; // filled by 098-release

    static boolean pending(Activity a) {
        return a != null && !a.isFinishing() && !a.isDestroyed()
                && a.getSharedPreferences("telegyou_release", 0).getInt("seen", 0) < BUILD;
    }

    static void show(Activity a) {
        if (a == null || a.isFinishing() || a.isDestroyed()) return;
        new AlertDialog.Builder(a)
            .setTitle("Что нового в Telegyou" + " 3.9.2 · " + BUILD)
            .setMessage("Звонки. Обновлены входящие, аудио- и видеозвонки, кнопки и анимации. Стиль ответа и предпросмотр доступны в настройках мода → Входящие звонки."
                + "\n\n" + "Чаты. Выбранные цвета и фон теперь применяются в переписке. Индивидуальные цвета сообщений имеют приоритет."
                + "\n\n" + "Интерфейс. Обновлены панели навигации и карточки настроек. Добавлены поиск и выбор размера панели. Убрана оранжевая рамка при касании."
                + "\n\n" + "Стрики. Обновлены статистика и восстановление. Цвет самолётика меняется через 10, 20, 50 и 100 дней. Для завершения удерживайте кнопку 5 секунд."
                + "\n\n" + "Профиль. Дата начала переписки перенесена в отдельную карточку."
                + "\n\n" + "Шрифты. Частичная поддержка TTF, OTF и TTC до 32 МБ. Из TTC берётся первый шрифт. Настройки → Telegyou → Стиль и чаты → Шрифт интерфейса → Выбрать шрифт из файлов."
                + "\n\n" + "Плагины. Добавлены карточки, настройки, иконки и безопасный режим. Установленные плагины и их состояние сохраняются после перезапуска. Установка по ссылке требует подтверждения."
                + "\n\n" + "Вход. Исправлена отправка запроса кода подтверждения после ввода номера и обработка ошибок ожидания."
                + "\n\n" + "Добавлены переводы. Сокращены повторные расчёты цветов и обновления кнопок во время звонка.")
            .setPositiveButton("Понятно", null).show();
        a.getSharedPreferences("telegyou_release", 0).edit().putInt("seen", BUILD).apply();
    }
}

warning: in the working copy of 'mod/java/TelegyouRelease.java', LF will be replaced by CRLF the next time Git touches it
