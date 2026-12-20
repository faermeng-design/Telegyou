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
            .setTitle("Что нового в Telegyou 3.9.2 · 7381")
            .setMessage("Сборка 7381\nНа главной появились карточки стриков и заданий. Добавлены анимации нажатий, переходов и самолётов. Настройки стриков доступны и до первой серии. Обновлены шкалы заданий, оптимизированы снег, гирлянда и размытие.\n\nИнтерфейс\nЧасть экранов обновлена в стиле Material 3 Expressive. Добавлены карточки настроек, векторные значки, ползунки и сегменты папок. Переход на новый дизайн ещё продолжается.\n\n"
                + "Навигация\nОбновлена нижняя панель с пятью вкладками. Переключение стало плавнее, а кнопки настроек реагируют на нажатия.\n\n"
                + "Настройки мода\nВместо колокольчика появился поиск. Через него можно открыть уведомления, стрики и настройки нижней панели. Значок Telegyou в настройках заменён на колокольчик. Этот список доступен на карточке «Твой Telegyou».\n\n"
                + "Стрики\nОбновлены статистика, восстановление и значки самолёта в чатах и профилях. Исправлен расчёт дня при смене часового смещения.\n\n"
                + "Свои шрифты\nПоддержка пока частичная. Файлы TTF, OTF и TTC до 32 МБ применяются не на всех экранах. Из TTC берётся первый шрифт.\n\nНастройки → Telegyou → Стиль и чаты → Шрифт интерфейса → Выбрать шрифт из файлов.\n\n"
                + "Производительность\nСокращены повторные расчёты при отрисовке стриков и переключении вкладок.")
            .setPositiveButton("Понятно", null).show();
        a.getSharedPreferences("telegyou_release", 0).edit().putInt("seen", BUILD).apply();
    }
}
