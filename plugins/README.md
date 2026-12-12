# Telegyou + плагины

**Плагины — функция exteraGram (exteraSquad).**
Исходный код: https://github.com/exteraSquad/exteraGram (GPL-3.0-or-later).
Telegyou переносит эту систему с указанием авторов. Название и логотип exteraGram
принадлежат их авторам и не используются как бренд Telegyou.

Эта папка собирает отдельную версию «Telegyou + плагины» (workflow `build-plugins.yml`).
Обычная сборка (`build.yml`) эту папку не трогает.

## Статус совместимости

Плагинная сборка использует Python 3.11/Chaquopy и совместимый слой API. Это **не полная копия** SDK exteraGram: плагины, использующие внутренние классы Java exteraGram, DexMaker, UI-компоненты exteraGram или Xposed-перехваты, не становятся совместимыми только потому, что импортируются одноимённые Python-классы.

### Что реализовано

- **Загрузка и изоляция сбоев.** Python-плагины (`.py`, `.plugin`) и архивы `.elyx`/`.eaf`/`.zip`; метаданные `__id__`/`__name__` и базовые поля; `BasePlugin`, `on_plugin_load`/`on_plugin_unload`. Ошибка одного плагина (включая `SystemExit`) не мешает остальным; при повторной загрузке устаревшие модули и пути `sys.path` удаляются, одноимённые вспомогательные модули разных плагинов не подменяют друг друга.
- **События приложения.** `on_app_event` получает `START/STOP/PAUSE/RESUME`; Java-мост принимает и имена `app_start`/`app_stop`/`app_pause`/`app_resume` из `PluginsConstants`. События, пришедшие до первой загрузки, откладываются и доставляются после неё.
- **Настройки.** `Switch`, `Input`, `EditText`, `Selector`, `Text`, `Header`, `Divider`, `Custom` (описание), вложенные экраны через `create_sub_fragment`, `link_alias`, долгое нажатие. Сохранение атомарное (через временный файл), ид плагина с недопустимыми символами не может выйти за папку настроек. SDK-хранилище `plugin_settings` (`get_setting`/`set_setting`/`get_all_settings`) читает и пишет те же файлы, что экран настроек, и синхронизируется с живым экземпляром плагина.
- **`PluginsController` (SDK).** `getInstance()`, `getPluginsDir()`, `getPluginPath(id)`, `getPlugins()` (снимок), `isPluginEngineSupported/Available`, `isInitialized`, `runOnPluginsQueue`, `isPluginActive`, `executeOnAppEvent`, `getPluginSettingsList`/`loadPluginSettings`/`hasPluginSettings` (модели `com.exteragram.messenger.plugins.models.*`), `getPluginSettingsPreferences`, `getPluginSettingBoolean/String/Int`, `setPluginSetting[AndTriggerOnChange]`, `setPluginEnabled`, `deletePlugin`, `cleanupPlugin`, `openPluginSettings(id[, linkAlias])`, `isPluginPinned`/`setPluginPinned`. Константы `PluginsConstants` перенесены полностью (включая `Settings`, `Strategy`, `MenuItemTypes` и др.).
- **Включение/удаление через SDK всегда показывает диалог подтверждения** — плагин не может молча включить себя или удалить файлы.
- **Меню и отправка.** Пункты меню (`MESSAGE_CONTEXT_MENU` и др.), `dispatch_send_message` со стратегиями `MODIFY`/`CANCEL`, `dispatch_hook`. `run_on_queue` выполняется на именованном `DispatchQueue` Telegram (с защитой от исключений).
- **Архивы `.elyx`.** `elyx.assets`/`refmap`/`root` разрешаются по стеку вызовов: отложенный `import elyx` в любом модуле бандла получает ресурсы своего плагина, даже когда загружено несколько бандлов.
- **Диагностика.** Ошибка импорта показывает полный `IMPORT_NAME` (в том числе для `.pyc`) вместо общего «No module named com»; отсутствующие классы не подменяются фиктивными реализациями.

### Ограничения

- `hook_method`, `hook_all_methods`, `hook_all_constructors` — безопасные no-op (нет ART Xposed-рантайма); стратегии хуков в `dispatch_hook` работают только для перехватов, подключённых самим Telegyou.
- Рендеринг `UItem`/фабрик в `Custom` и кастомные Java/UI-классы exteraGram не поддерживаются: экран настроек показывает пояснение вместо пустого элемента.
- Kotlin/Java-плагины и `PluginsEngine`/`getPluginEngine` не выполняются — движок только Python. `notifyPluginsChanged` и dev-server API отсутствуют.
- Коллизии одноимённых helper-модулей двух плагинов разрешаются при загрузке; отложенный `import helper` внутри фоновой задачи (вне стека плагина) может получить модуль последнего загруженного плагина — импортируйте общие модули на верхнем уровне файла.
- Гарантий совместимости со всеми устройствами и плагинами нет: конкретный плагин нужно проверять в сборке.

Для локальной проверки загрузчика: `python3 -m unittest discover -s plugins/tests -v`.
