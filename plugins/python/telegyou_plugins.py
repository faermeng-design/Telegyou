# Telegyou: загрузчик плагинов.
# Система плагинов и формат .plugin - функция exteraGram (exteraSquad),
# https://github.com/exteraSquad/exteraGram (GPL-3.0-or-later).
import ast
import json
import os
import sys
import traceback
import types

import android_utils
import base_plugin

_loaded = {}  # id -> (module, instance)
META_KEYS = ("__id__", "__name__", "__description__", "__author__", "__version__",
             "__icon__", "__min_version__")


def _read_meta(path):
    """Читает метаданные без запуска кода (как в exteraGram: __id__, __name__ ...)."""
    meta = {}
    with open(path, encoding="utf-8") as f:
        tree = ast.parse(f.read(), path)
    for node in tree.body:
        if isinstance(node, ast.Assign) and len(node.targets) == 1 \
                and isinstance(node.targets[0], ast.Name) and node.targets[0].id in META_KEYS:
            try:
                meta[node.targets[0].id.strip("_")] = ast.literal_eval(node.value)
            except Exception:
                pass
    return meta


def _find_plugin_class(module):
    for value in vars(module).values():
        if isinstance(value, type) and issubclass(value, base_plugin.BasePlugin) \
                and value is not base_plugin.BasePlugin:
            return value
    return None


def _unload(pid):
    item = _loaded.pop(pid, None)
    if not item:
        return
    module, inst = item
    try:
        inst.on_plugin_unload()
    except Exception:
        android_utils.log(traceback.format_exc())
    for c in getattr(inst, "_cleanups", []):
        try:
            c()
        except Exception:
            pass
    sys.modules.pop("telegyou_plugin_" + pid, None)


def _finish(module, meta, pid):
    cls = _find_plugin_class(module)
    if cls is None:
        raise RuntimeError("no BasePlugin subclass in plugin")
    inst = cls()
    inst.id = pid
    inst.name = str(meta.get("name", pid))
    inst._load_settings()
    inst.on_plugin_load()
    _loaded[pid] = (module, inst)


def _load(path, meta):
    pid = str(meta.get("id"))
    with open(path, encoding="utf-8-sig") as f:
        code = compile(f.read(), path, "exec")
    module = types.ModuleType("telegyou_plugin_" + pid)
    module.__file__ = path
    sys.modules[module.__name__] = module
    exec(code, module.__dict__)
    _finish(module, meta, pid)


# ---------- архивы .elyx / .eaf (формат exteraGram) ----------

def _simple_yaml(text):
    """Очень простой разбор YAML вида «ключ: значение» (вложенность не нужна)."""
    try:
        import yaml  # если есть PyYAML
        v = yaml.safe_load(text)
        return v if isinstance(v, dict) else {}
    except Exception:
        pass
    out = {}
    for line in text.splitlines():
        line = line.split(" #", 1)[0].rstrip()
        if not line or line.lstrip().startswith("#") or line.startswith((" ", "\t", "-")) or ":" not in line:
            continue
        k, v = line.split(":", 1)
        v = v.strip()
        if len(v) >= 2 and v[0] == v[-1] and v[0] in "\"'":
            v = v[1:-1]
        out[k.strip()] = v
    return out


def _read_map(path):
    if path.endswith(".py"):
        return _read_meta(path)
    with open(path, encoding="utf-8-sig") as f:
        text = f.read()
    if path.endswith(".json"):
        v = json.loads(text)
        return v if isinstance(v, dict) else {}
    return _simple_yaml(text)


def _first(folder, names):
    for n in names:
        p = os.path.join(folder, n)
        if os.path.exists(p):
            return p
    return None


def _safe_join(root, rel):
    p = os.path.realpath(os.path.join(root, str(rel)))
    if not (p == os.path.realpath(root) or p.startswith(os.path.realpath(root) + os.sep)):
        raise RuntimeError("path outside plugin: %s" % rel)
    return p


_ROOTS = {}


def _elyx_info(root):
    """Возвращает (refmap, meta, entry_path)."""
    # архив упакован вместе с папкой (zip -r name.elyx name/): заходим внутрь
    for _ in range(2):
        if _first(root, ("refmap.yaml", "refmap.yml", "refmap.json", "main.py", "main.pyc")):
            break
        kids = [k for k in os.listdir(root) if not k.startswith((".", "__MACOSX"))]
        if len(kids) == 1 and os.path.isdir(os.path.join(root, kids[0])):
            root = os.path.join(root, kids[0])
        else:
            break
    rp = _first(root, ("refmap.yaml", "refmap.yml", "refmap.json"))
    refmap = _read_map(rp) if rp else {}
    entry = _safe_join(root, refmap["main"]) if refmap.get("main") else \
        _first(root, ("main.py", "main.pyc"))
    if not entry or not os.path.exists(entry):
        raise RuntimeError("entry file (main.py) not found")
    mp = _safe_join(root, refmap["metainfo"]) if refmap.get("metainfo") else \
        _first(root, ("metainfo.yaml", "metainfo.yml", "metainfo.json"))
    meta = {}
    if mp and os.path.exists(mp):
        raw = _read_map(mp)
        for k, v in raw.items():
            meta[str(k).strip("_")] = v
    elif entry.endswith(".py"):
        meta = _read_meta(entry)
    _ROOTS[entry] = root
    return refmap, meta, entry


class _Assets(object):
    def __init__(self, folder):
        self.path = folder

    def get_path(self, name):
        return _safe_join(self.path, name)

    def read(self, name, mode="rb"):
        with open(self.get_path(name), mode) as f:
            return f.read()

    def __truediv__(self, name):
        return self.get_path(name)


def _load_elyx(root, refmap, meta, entry):
    root = _ROOTS.get(entry, root)
    pid = str(meta.get("id"))
    assets_dir = _safe_join(root, refmap.get("assets", "assets"))
    elyx = types.ModuleType("elyx")
    elyx.assets = _Assets(assets_dir)
    elyx.refmap = dict(refmap)
    elyx.root = root
    sys.modules["elyx"] = elyx
    paths = [root]
    wheels = _safe_join(root, refmap.get("wheels", "wheels"))
    if os.path.isdir(wheels):
        paths += [os.path.join(wheels, w) for w in sorted(os.listdir(wheels)) if w.endswith(".whl")]
    for p in reversed(paths):
        if p not in sys.path:
            sys.path.insert(0, p)
    name = "telegyou_plugin_" + pid
    if entry.endswith(".pyc"):
        import importlib.machinery
        import importlib.util
        loader = importlib.machinery.SourcelessFileLoader(name, entry)
        spec = importlib.util.spec_from_loader(name, loader)
        module = importlib.util.module_from_spec(spec)
        sys.modules[name] = module
        loader.exec_module(module)
    else:
        with open(entry, encoding="utf-8-sig") as f:
            code = compile(f.read(), entry, "exec")
        module = types.ModuleType(name)
        module.__file__ = entry
        sys.modules[name] = module
        exec(code, module.__dict__)
    _finish(module, meta, pid)


def load_all(folder, disabled_json="[]"):
    """Загружает все включённые плагины из папки. Возвращает JSON со списком."""
    disabled = set(json.loads(disabled_json or "[]"))
    base_plugin.SETTINGS_DIR = folder
    all_off = "*" in disabled
    for pid in list(_loaded):
        _unload(pid)
    result = []
    if not os.path.isdir(folder):
        os.makedirs(folder, exist_ok=True)
    for name in sorted(os.listdir(folder)):
        if not (name.endswith(".py") or name.endswith(".plugin")):
            continue
        path = os.path.join(folder, name)
        info = {"file": name, "id": name.rsplit(".", 1)[0], "name": name, "author": "",
                "version": "", "description": "", "enabled": False, "error": ""}
        try:
            meta = _read_meta(path)
            if not meta.get("id"):
                meta["id"] = info["id"]
            info.update({k: str(meta.get(k, info.get(k, ""))) for k in
                         ("id", "name", "author", "version", "description")})
            if all_off or info["id"] in disabled:
                info["error"] = ""
            else:
                _load(path, meta)
                info["enabled"] = True
        except Exception as e:
            info["error"] = "%s: %s" % (type(e).__name__, e)
            android_utils.log(traceback.format_exc())
        result.append(info)
    elyx_root = os.path.join(folder, "ElyxPlugins")
    if os.path.isdir(elyx_root):
        for d in sorted(os.listdir(elyx_root)):
            root = os.path.join(elyx_root, d)
            if not os.path.isdir(root):
                continue
            info = {"file": "ElyxPlugins/" + d, "id": d, "name": d, "author": "",
                    "version": "", "description": "", "enabled": False, "error": ""}
            try:
                refmap, meta, entry = _elyx_info(root)
                if not meta.get("id"):
                    meta["id"] = d
                info.update({k: str(meta.get(k, info.get(k, ""))) for k in
                             ("id", "name", "author", "version", "description")})
                if not (all_off or info["id"] in disabled):
                    _load_elyx(root, refmap, meta, entry)
                    info["enabled"] = True
            except Exception as e:
                info["error"] = "%s: %s" % (type(e).__name__, e)
                android_utils.log(traceback.format_exc())
            result.append(info)
    return json.dumps(result, ensure_ascii=False)


def engine_info():
    return "Python %s" % sys.version.split()[0]


def logs():
    return android_utils.get_logs()


# ---------- настройки плагинов (create_settings) ----------

def _items(pid):
    item = _loaded.get(pid)
    if not item:
        return None, []
    inst = item[1]
    try:
        return inst, list(inst.create_settings() or [])
    except Exception:
        android_utils.log(traceback.format_exc())
        return inst, []


def settings_json(pid):
    inst, items = _items(pid)
    out = []
    for i, it in enumerate(items):
        t = getattr(it, "type", it.__class__.__name__.lower())
        d = {"i": i, "type": t, "text": str(getattr(it, "text", "") or ""),
             "subtext": str(getattr(it, "subtext", "") or "")}
        key = getattr(it, "key", None)
        if key is not None:
            d["key"] = key
            d["value"] = inst.get_setting(key, getattr(it, "default", None))
        if t == "selector":
            d["items"] = [str(x) for x in (getattr(it, "items", []) or [])]
        if t == "text":
            d["clickable"] = bool(getattr(it, "on_click", None))
            d["accent"] = bool(getattr(it, "accent", False))
            d["red"] = bool(getattr(it, "red", False))
        out.append(d)
    return json.dumps(out, ensure_ascii=False)


def set_setting(pid, key, value_json):
    inst, items = _items(pid)
    if inst is None:
        return
    value = json.loads(value_json)
    inst.set_setting(key, value)
    for it in items:
        if getattr(it, "key", None) == key and getattr(it, "on_change", None):
            try:
                it.on_change(value)
            except Exception:
                android_utils.log(traceback.format_exc())


def click_setting(pid, index):
    inst, items = _items(pid)
    if 0 <= index < len(items):
        cb = getattr(items[index], "on_click", None)
        if cb:
            try:
                try:
                    cb(None)
                except TypeError:
                    cb()
            except Exception:
                android_utils.log(traceback.format_exc())
