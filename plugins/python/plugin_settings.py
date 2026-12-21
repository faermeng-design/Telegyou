"""Settings shared by BasePlugin and Elyx plugins, including during initialization."""
import base_plugin

_instances = {}


def _store(plugin_id):
    if plugin_id in _instances:
        return _instances[plugin_id]
    store = base_plugin.BasePlugin()
    store.id = plugin_id
    store._load_settings()
    return store


def get_setting(plugin_id, key, default=None):
    return _store(plugin_id).get_setting(key, default)


def set_setting(plugin_id, key, value):
    _store(plugin_id).set_setting(key, value)


def get_all_settings(plugin_id):
    return _store(plugin_id).export_settings()


def set_all_settings(plugin_id, settings):
    _store(plugin_id).import_settings(settings)


def clear_settings(plugin_id):
    set_all_settings(plugin_id, {})


class SettingsController:
    def __init__(self, plugin_id):
        self.plugin_id = plugin_id

    def get_settings(self):
        return get_all_settings(self.plugin_id)

    def get_setting(self, key, default=None):
        return get_setting(self.plugin_id, key, default)

    def set_setting(self, key, value, reload_settings=False):
        _store(self.plugin_id).set_setting(key, value, reload_settings)

    def clear_settings(self):
        clear_settings(self.plugin_id)

    get = __getitem__ = __call__ = get_setting
    set = __setitem__ = set_setting
