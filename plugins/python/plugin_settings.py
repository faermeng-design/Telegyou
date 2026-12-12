# Telegyou: persistent plugin setting storage (exteraGram `plugin_settings`
# API, exteraSquad, GPL-3.0). The settings screen writes through
# base_plugin.BasePlugin.set_setting; SDK controllers read and write here.
import json
import os
import tempfile

import base_plugin


def _read(pid):
    try:
        with open(base_plugin.settings_file_path(pid), encoding="utf-8") as f:
            data = json.load(f)
        return data if isinstance(data, dict) else {}
    except (OSError, ValueError):
        return {}


def _write(pid, data):
    temp = None
    try:
        path = base_plugin.settings_file_path(pid)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with tempfile.NamedTemporaryFile("w", encoding="utf-8", dir=os.path.dirname(path), delete=False) as f:
            temp = f.name
            json.dump(data, f, ensure_ascii=False, allow_nan=False)
        os.replace(temp, path)
    except Exception as e:
        if temp:
            try:
                os.unlink(temp)
            except OSError:
                pass
        raise e


def _sync_live(pid, data):
    # A loaded plugin caches its settings; keep the cache consistent with disk.
    try:
        from telegyou_plugins import _loaded
    except ImportError:
        return
    item = _loaded.get(pid)
    if item:
        item[1]._settings = dict(data)


def get_setting(pid, key, default=None):
    return _read(pid).get(key, default)


def set_setting(pid, key, value):
    data = _read(pid)
    data[key] = value
    _write(pid, data)
    _sync_live(pid, data)


def remove_setting(pid, key):
    data = _read(pid)
    if key in data:
        del data[key]
        _write(pid, data)
        _sync_live(pid, data)


def get_all_settings(pid):
    return _read(pid)


def clear_settings(pid):
    _write(pid, {})
    _sync_live(pid, {})
