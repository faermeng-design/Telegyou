# Telegyou: совместимый слой для плагинов exteraGram.
# Система плагинов и их API - функция exteraGram (exteraSquad),
# https://github.com/exteraSquad/exteraGram (GPL-3.0-or-later).


from dataclasses import dataclass, field
from enum import Enum
from typing import Any, Callable, Dict, List, Optional

import android_utils
import threading


@dataclass
class PluginMetadata:
    id: str
    name: str
    description: str
    author: str
    version: str
    icon: str
    min_version: str
    requirements: List[str]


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
    error: Any = None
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
    MAIN_MENU = "MAIN_MENU"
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
    on_long_click: Optional[Callable] = None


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
        self._stop_event = threading.Event()
        self._settings = {}
        self._cleanups: List[Callable] = []
        self._send_hook_removed = False
        self._registered_hooks: List[Dict[str, Any]] = []
        self._send_message_hooks: List[int] = []
        self._menu_items: Dict[str, MenuItemData] = {}
        self._next_item = 0
        if self.id:
            self._load_settings()

    # --- жизненный цикл
    @property
    def stop_event(self):
        return self._stop_event

    def client(self, account=None):
        import client_utils
        return client_utils.get_client(account)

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

    def add_on_send_message_hook(self, priority=0):
        prio = int(priority or 0)
        self._send_message_hooks.append(prio)

        def _unhook():
            try:
                self._send_message_hooks.remove(prio)
                self._send_hook_removed = True
            except ValueError:
                pass

        return _unhook

    def remove_hook(self, name):
        self._registered_hooks[:] = [h for h in self._registered_hooks if h["name"] != name]
        if name == "send_message_hook":
            self._send_message_hooks.clear()
            self._send_hook_removed = True

    def _install_hook(self, action, args, hook, priority):
        if self.stop_event.is_set():
            raise PluginError("Plugin is stopped", self.id)
        from com.exteragram.hook import ExteraHook
        from de.robv.android.xposed import XposedBridge
        from org.telegram.messenger import PluginMethodHook
        if not ExteraHook.initialize():
            raise PluginError("exteraHook initialization failed", self.id)
        adapter = PluginMethodHook(priority, hook, isinstance(hook, MethodReplacement), self.stop_event)
        handles = getattr(XposedBridge, action)(*args, adapter)
        for handle in ([handles] if action == "hookMethod" else handles):
            self.register_cleanup(handle.unhook)
        return handles

    def hook_method(self, method, hook, priority=10):
        return self._install_hook("hookMethod", (method,), hook, priority)

    def hook_all_methods(self, clazz, name, hook, priority=10):
        return self._install_hook("hookAllMethods", (clazz, name), hook, priority)

    def hook_all_constructors(self, clazz, hook, priority=10):
        return self._install_hook("hookAllConstructors", (clazz,), hook, priority)

    def unhook_method(self, unhook):
        if hasattr(unhook, "unhook"):
            unhook.unhook()
        elif callable(unhook):
            unhook()

    def add_menu_item(self, data: MenuItemData):
        if data is None:
            return None
        item_id = getattr(data, "item_id", None)
        if not item_id:
            while not item_id or item_id in self._menu_items:
                self._next_item += 1
                item_id = "item_%d" % self._next_item
            data.item_id = item_id
        self._menu_items[str(item_id)] = data
        return item_id

    def remove_menu_item(self, item_id):
        if item_id is None:
            return None
        return self._menu_items.pop(str(item_id), None)

    # --- настройки
    def _settings_path(self):
        import os
        d = os.path.join(SETTINGS_DIR or ".", "settings")
        os.makedirs(d, exist_ok=True)
        name = self.id or self.__class__.__name__
        if "/" in name or "\\" in name or name in (".", ".."):
            raise ValueError("Invalid plugin id")
        return os.path.join(d, name + ".json")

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
        self.import_settings({**self._settings, key: value}, reload_settings)

    def get_all_settings(self):
        return self.export_settings()

    def export_settings(self):
        import copy
        return copy.deepcopy(self._settings)

    def import_settings(self, settings, reload_settings=True):
        import json, os, tempfile
        if not isinstance(settings, dict):
            raise TypeError("Settings must be a dictionary")
        path = self._settings_path()
        data = json.dumps(settings, ensure_ascii=False, allow_nan=False)
        temp = tempfile.NamedTemporaryFile(mode="w", encoding="utf-8",
                                           dir=os.path.dirname(path), delete=False)
        try:
            with temp:
                temp.write(data)
            os.replace(temp.name, path)
            self._settings = json.loads(data)
        finally:
            if os.path.exists(temp.name):
                os.unlink(temp.name)

    def log(self, message):
        android_utils.log("[%s] %s" % (self.id or self.__class__.__name__, message))
