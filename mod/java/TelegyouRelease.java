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
            .setTitle("Что нового в Telegyou" + " 3.9.4 · " + BUILD)
            .setMessage("Вход. Исправлено продолжение входа после ввода номера. Добавлены обработка ошибок Telegram, защита от запоздавших ответов и тайм-аут запроса кода."
                + "\n\n" + "Плагины. Добавлена совместимость с API exteraGram и Kangel Plugins Manager: каталог, установка, обновление и настройки. Скачанный плагин запускается только после подтверждения."
                + "\n\n" + "Сохранение. Установленные плагины, настройки и состояние включения сохраняются после перезапуска. Отключение движка не удаляет плагины."
                + "\n\n" + "Безопасность. Добавлен безопасный режим после критического сбоя движка и ручной выход из него без удаления плагинов."
                + "\n\n" + "Интерфейс плагинов. Добавлены карточки, иконки из метаданных, анимированные переключатели, подробности, настройки, установка из файла и ссылки, удаление и отправка."
                + "\n\n" + "Баннеры сообщества. Подготовлена загрузка и общий просмотр через Supabase Storage с отдельным подтверждением публикации. Для включения нужен URL проекта и publishable key Supabase.")
            .setPositiveButton("Понятно", null).show();
        a.getSharedPreferences("telegyou_release", 0).edit().putInt("seen", BUILD).apply();
    }
}

