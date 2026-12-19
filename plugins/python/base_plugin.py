# Telegyou: совместимый слой для плагинов exteraGram.
# Система плагинов и их API - функция exteraGram (exteraSquad),
# https://github.com/exteraSquad/exteraGram (GPL-3.0-or-later).

from dataclasses import dataclass, field
from enum import Enum
from typing import Any, Callable, Dict, List, Optional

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


def settings_file_path(pid):
    """JSON file holding one plugin's settings, inside the plugins folder."""
    import os
    d = os.path.join(SETTINGS_DIR or ".", "settings")
    os.makedirs(d, exist_ok=True)
    name = str(pid or "plugin")
    if any(ch in name for ch in ("/", "\\", "\0")) or len(name.encode()) > 220:
        import hashlib
        name = "encoded-" + hashlib.sha256(name.encode()).hexdigest()
    return os.path.join(d, name + ".json")


def _push_summary():
    """Сообщает Java, что состав хуков изменился (после add/remove в рантайме)."""
    try:
        import telegyou_plugins
        telegyou_plugins.push_summary()
    except Exception:
        pass


class BasePlugin:
    """Базовый класс плагина (имена совместимы с SDK exteraGram)."""

    id: str = ""
    name: str = ""

    def __init__(self):
        self._settings = {}
        self._next_menu_id = 0
        self._cleanups: List[Callable] = []
        self._registered_hooks: List[Dict[str, Any]] = []
        self._send_message_hooks: List[int] = []
        self._menu_items: Dict[str, MenuItemData] = {}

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

    # --- хуки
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
        entry = {
            "name": str(name or ""),
            "match_substring": bool(match_substring),
            "priority": int(priority or 0),
        }
        self._registered_hooks.append(entry)

        def _unhook():
            try:
                self._registered_hooks.remove(entry)
            except ValueError:
                pass

        return _unhook

    def remove_hook(self, name):
        self._registered_hooks[:] = [entry for entry in self._registered_hooks if entry["name"] != name]

    def remove_on_send_message_hook(self):
        self._send_message_hooks.clear()
        _push_summary()

    def add_on_send_message_hook(self, priority=0):
        prio = int(priority or 0)
        self._send_message_hooks.append(prio)
        _push_summary()

        def _unhook():
            try:
                self._send_message_hooks.remove(prio)
            except ValueError:
                pass
            _push_summary()

        return _unhook

    def hook_method(self, method, hook, priority=10):
        android_utils.log("[%s] hook_method: ART Xposed runtime unavailable, safe no-op" % (self.id or self.__class__.__name__))
        return lambda: None

    def hook_all_methods(self, clazz, name, hook, priority=10):
        android_utils.log("[%s] hook_all_methods(%s): ART Xposed runtime unavailable, safe no-op" % (self.id or self.__class__.__name__, name))
        return []

    def hook_all_constructors(self, clazz, hook, priority=10):
        android_utils.log("[%s] hook_all_constructors: ART Xposed runtime unavailable, safe no-op" % (self.id or self.__class__.__name__))
        return []

    def unhook_method(self, unhook):
        if callable(unhook):
            try:
                unhook()
            except Exception:
                pass
        return None

    def add_menu_item(self, data: MenuItemData):
        if data is None:
            return None
        item_id = getattr(data, "item_id", None)
        if not item_id:
            while not item_id or item_id in self._menu_items:
                self._next_menu_id += 1
                item_id = "item_%d" % self._next_menu_id
            data.item_id = item_id
        self._menu_items[str(item_id)] = data
        _push_summary()
        return item_id

    def remove_menu_item(self, item_id):
        if item_id is None:
            return None
        removed = self._menu_items.pop(str(item_id), None)
        _push_summary()
        return removed

    # --- настройки
    def _settings_path(self):
        return settings_file_path(self.id or self.__class__.__name__)

    def _load_settings(self):
        import json
        try:
            with open(self._settings_path(), encoding="utf-8") as f:
                data = json.load(f)
            self._settings = data if isinstance(data, dict) else {}
        except (OSError, ValueError):
            self._settings = {}

    def get_setting(self, key, default=None):
        return self._settings.get(key, default)

    def _save_settings(self, data):
        import json
        import os
        import tempfile
        temp = None
        try:
            path = self._settings_path()
            with tempfile.NamedTemporaryFile("w", encoding="utf-8", dir=os.path.dirname(path), delete=False) as f:
                temp = f.name
                json.dump(data, f, ensure_ascii=False, allow_nan=False)
            os.replace(temp, path)
            self._settings = data
        except Exception as e:
            if temp:
                try:
                    os.unlink(temp)
                except OSError:
                    pass
            android_utils.log("settings save: %s" % e)

    def set_setting(self, key, value, reload_settings=False):
        self._save_settings({**self._settings, key: value})

    def remove_setting(self, key):
        if key in self._settings:
            data = self.get_all_settings()
            del data[key]
            self._save_settings(data)

    def clear_settings(self):
        self._save_settings({})

    def get_all_settings(self):
        return dict(self._settings)

    def log(self, message):
        android_utils.log("[%s] %s" % (self.id or self.__class__.__name__, message))
