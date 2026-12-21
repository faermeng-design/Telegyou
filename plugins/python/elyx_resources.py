"""Per-package resources for exteraGram's Elyx format (exteraSquad, GPL-3.0+)."""
import json
import re
from pathlib import Path


class Asset:
    def __init__(self, path):
        self.path = path
        self.path_str = str(path)
        self.filename = path.name
        self.name = path.stem
        self.ext = path.suffix.lstrip(".")

    def content_bytes(self):
        return self.path.read_bytes()

    def content_string(self):
        return self.path.read_text(encoding="utf-8-sig")

    def content_json(self):
        return json.loads(self.content_string())

    def content_yaml(self):
        from telegyou_plugins import _simple_yaml
        return _simple_yaml(self.content_string())

    def content(self):
        suffix = self.path.suffix.lower()
        if suffix == ".json":
            return self.content_json()
        if suffix in (".yml", ".yaml"):
            return self.content_yaml()
        try:
            return self.content_string()
        except UnicodeDecodeError:
            return self.content_bytes()

    def __str__(self):
        return self.path_str


class Assets:
    def __init__(self, folder):
        self.dir_path = Path(folder).resolve()
        self.path = str(self.dir_path)
        self._files = sorted(p.name for p in self.dir_path.iterdir()) if self.dir_path.is_dir() else []
        self._aliases = {re.sub(r"[^a-zA-Z0-9_]", "_", f.split(".")[0]): f for f in self._files}

    def get_path(self, name):
        from telegyou_plugins import _safe_join
        return _safe_join(self.path, name)

    def read(self, name, mode="rb"):
        with open(self.get_path(name), mode) as f:
            return f.read()

    def get(self, name):
        parts = str(name).split("/")
        if any(part in ("", ".", "..") for part in parts):
            raise ValueError("Invalid asset name")
        first = parts[0]
        filename = first if first in self._files else self._aliases.get(first)
        if not filename:
            raise KeyError(name)
        path = Path(self.get_path(filename))
        if path.is_dir():
            folder = Assets(path)
            return folder if len(parts) == 1 else folder.get("/".join(parts[1:]))
        if len(parts) != 1:
            raise KeyError(name)
        return Asset(path)

    __getitem__ = get
    __truediv__ = get_path

    def __getattr__(self, name):
        try:
            return self.get(name)
        except KeyError as exc:
            raise AttributeError(name) from exc

    def __contains__(self, name):
        return name in self._files or name in self._aliases

    def __iter__(self):
        return (self.get(name) for name in self._files)

    def __len__(self):
        return len(self._files)


class Strings:
    def __init__(self, folder):
        from telegyou_plugins import _read_map, _safe_join
        self.all_strings = {}
        path = Path(folder)
        if path.is_dir():
            for f in sorted(path.iterdir()):
                if f.suffix in (".json", ".yml", ".yaml") and f.is_file():
                    self.all_strings[f.stem] = _read_map(_safe_join(folder, f.name))

    @staticmethod
    def get_current_language():
        try:
            from java.util import Locale
            return Locale.getDefault().getLanguage()
        except ImportError:
            return "en"

    def get_with_locale(self, key, default=None, locale=None):
        code = locale or self.get_current_language()
        for lang in (code, re.split('[-_]', code)[0], 'en'):
            values = self.all_strings.get(lang, self.all_strings.get("strings_" + lang, {}))
            if key in values:
                return values[key]
        return key if default is None else default

    def get(self, key, default=None):
        return self.get_with_locale(key, default)

    __getitem__ = get

    def __call__(self, key, *args, default=None, locale=None, **kwargs):
        value = self.get_with_locale(key, default, locale)
        return value.format(*args, **kwargs) if isinstance(value, str) and (args or kwargs) else value
