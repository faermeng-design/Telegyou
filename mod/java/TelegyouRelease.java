package org.telegram.ui;

import android.app.Activity;
import org.telegram.ui.ActionBar.AlertDialog;

public final class TelegyouRelease {
    private static final int BUILD = 0; // filled by 098-release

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
            .setMessage("Вход и регистрация. Если проверка номера через Google недоступна, приложение запрашивает другой способ у Telegram. Через 45 секунд без ответа можно повторить попытку. При ошибке двухэтапной проверки кнопка продолжения остаётся доступной."
                + "\n\n" + "Снег. Снежинки снова появляются после возвращения в приложение. В режиме энергосбережения они падают с пониженной частотой кадров, а при отключённых системных анимациях остаются неподвижными."
                + "\n\n" + "Профиль. Аватар, ник и статус плавно переходят из выбранных позиций в компактную шапку и на раскрытую фотографию. Бейдж и стрик плавно скрываются."
                + "\n\n" + "Чаты. Если список диалогов или история не отвечают, приложение повторяет запрос. После восстановления связи загрузка истории продолжается."
                + "\n\n" + "Экономия трафика. Оформление и бейджи хранятся в кеше до 2 часов. Если основной сервер недоступен, приложение запрашивает резервную копию оформления."
                + "\n\n" + "Экспорт и импорт. Сохраните настройки Telegyou и Telegram в файл .tgy вместе со шрифтом и выбором иконки. Перед восстановлением видно, сколько параметров изменится. Пароли, сеансы и переписка в копию не входят."
                + "\n\n" + "Настройки. При сбое Android System WebView появится подсказка. Страница настроек больше не имеет доступа к файлам устройства и сети."
                + "\n\n" + "Обновления. Перед установкой приложение проверяет адреса загрузки и повторно сверяет файл с подписанным описанием выпуска.")
            .setPositiveButton("Понятно", null).show();
        } catch (android.view.WindowManager.BadTokenException closing) { return; }
        a.getSharedPreferences("telegyou_release", 0).edit().putInt("seen_410", BUILD).apply();
    }
}

