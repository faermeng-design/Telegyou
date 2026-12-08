# Telegyou: совместимый слой для плагинов exteraGram.
# Система плагинов и их API - функция exteraGram (exteraSquad),
# https://github.com/exteraSquad/exteraGram (GPL-3.0-or-later).
# Этап 1: базовые классы и загрузка. Хуки и перехват методов будут на следующих этапах.

from dataclasses import dataclass, field
from enum import Enum
from typing import Any, Callable, List, Optional

import android_utils


class HookStrategy(Enum):
    DEFAULT = "DEFAULT"
    CANCEL = "CANCEL"
    MODIFY = "MODIFY"
    MODIFY_FINAL = "MODIFY_FINAL"


@dataclass
class HookResult:
    strategy: HookStrategy = HookStrategy.DEFAULT
    request: Any = None
    response: Any = None
    update: Any = None
    updates: Any = None
    params: Any = None


class PluginError(Exception):
    def __init__(self, message: str, plugin_id: Optional[str] = None):
        super().__init__(message)
        self.plugin_id = plugin_id


class AppEvent(Enum):
    START = "START"
    STOP = "STOP"
    PAUSE = "PAUSE"
    RESUME = "RESUME"


class MenuItemType(Enum):
    MESSAGE_CONTEXT_MENU = "MESSAGE_CONTEXT_MENU"
    DRAWER_MENU = "DRAWER_MENU"
    CHAT_ACTION_MENU = "CHAT_ACTION_MENU"
    PROFILE_ACTION_MENU = "PROFILE_ACTION_MENU"


@dataclass
class MenuItemData:
    menu_type: MenuItemType
    text: str
    on_click: Optional[Callable] = None
    item_id: Optional[str] = None
    icon: Optional[str] = None
    subtext: Optional[str] = None
    condition: Optional[str] = None
    priority: int = 0


class XposedHook:
    pass


class MethodHook(XposedHook):
    def before_hooked_method(self, param):
        pass

    def after_hooked_method(self, param):
        pass


class MethodReplacement(XposedHook):
    def replace_hooked_method(self, param):
        return None


SETTINGS_DIR = None  # задаёт telegyou_plugins.load_all


class UnsupportedPluginFeature(NotImplementedError):
    """Raised instead of silently accepting an API Telegyou cannot execute."""


def _not_yet(what):
    raise UnsupportedPluginFeature("Plugin API '%s' is not implemented by Telegyou" % what)


class BasePlugin:
    """Базовый класс плагина (имена совместимы с SDK exteraGram)."""

    id: str = ""
    name: str = ""

    def __init__(self):
        self._settings = {}
        self._cleanups: List[Callable] = []

    # --- жизненный цикл
    def on_plugin_load(self):
        pass

    def on_plugin_unload(self):
        pass

    def on_app_event(self, event_type: AppEvent):
        pass

    def create_settings(self) -> List[Any]:
        return []

    def register_cleanup(self, cleanup):
        self._cleanups.append(cleanup)
        return cleanup

    # --- хуки (этап 2)
    def pre_request_hook(self, request_name, account, request) -> HookResult:
        return HookResult()

    def post_request_hook(self, request_name, account, response, error) -> HookResult:
        return HookResult()

    def on_update_hook(self, update_name, account, update) -> HookResult:
        return HookResult()

    def on_updates_hook(self, container_name, account, updates) -> HookResult:
        return HookResult()

    def on_send_message_hook(self, account, params) -> HookResult:
        return HookResult()

    def add_hook(self, name, match_substring=False, priority=0):
        return _not_yet("add_hook")

    def add_on_send_message_hook(self, priority=0):
        return _not_yet("add_on_send_message_hook")

    def hook_method(self, method, hook, priority=10):
        return _not_yet("hook_method")

    def hook_all_methods(self, clazz, name, hook, priority=10):
        return _not_yet("hook_all_methods")

    def hook_all_constructors(self, clazz, hook, priority=10):
        return _not_yet("hook_all_constructors")

    def unhook_method(self, unhook):
        return _not_yet("unhook_method")

    def add_menu_item(self, data: MenuItemData):
        return _not_yet("add_menu_item")

    def remove_menu_item(self, item_id):
        return _not_yet("remove_menu_item")

    # --- настройки
    def _settings_path(self):
        import os
        d = os.path.join(SETTINGS_DIR or ".", "settings")
        os.makedirs(d, exist_ok=True)
        return os.path.join(d, "%s.json" % (self.id or self.__class__.__name__))

    def _load_settings(self):
        import json
        try:
            with open(self._settings_path(), encoding="utf-8") as f:
                self._settings = json.load(f)
        except Exception:
            self._settings = {}

    def get_setting(self, key, default=None):
        return self._settings.get(key, default)

    def set_setting(self, key, value, reload_settings=False):
        import json
        self._settings[key] = value
        try:
            with open(self._settings_path(), "w", encoding="utf-8") as f:
                json.dump(self._settings, f, ensure_ascii=False)
        except Exception as e:
            android_utils.log("settings save: %s" % e)

    def get_all_settings(self):
        return dict(self._settings)

    def log(self, message):
        android_utils.log("[%s] %s" % (self.id or self.__class__.__name__, message))
