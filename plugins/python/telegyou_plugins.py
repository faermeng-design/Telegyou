# Telegyou: загрузчик плагинов.
# Система плагинов и формат .plugin - функция exteraGram (exteraSquad),
# https://github.com/exteraSquad/exteraGram (GPL-3.0-or-later).
import ast
from contextlib import nullcontext
from importlib.machinery import PathFinder, SourceFileLoader, SourcelessFileLoader
import json
import os
import sys
import traceback
import types

import android_utils
import base_plugin
import client_utils
import plugin_settings
import builtins
try:
    from extera_utils import lifecycle
except ImportError:
    lifecycle = None
from elyx_resources import Asset, Assets, Strings

_loaded = {}  # id -> (module, instance)
_managed_paths = set()
META_KEYS = ("__id__", "__name__", "__description__", "__author__", "__version__",
             "__icon__", "__min_version__", "__requirements__", "__app_version__", "__sdk_version__", "__category__")


def _read_tree(path):
    with open(path, encoding="utf-8-sig") as f:
        return ast.parse(f.read(), path)


def _metadata_name(node):
    if isinstance(node, ast.AnnAssign):
        target = node.target
    elif isinstance(node, ast.Assign) and len(node.targets) == 1:
        target = node.targets[0]
    else:
        return None
    if isinstance(target, ast.Name) and target.id in META_KEYS:
        return target.id.strip("_")


def _read_meta(path, tree=None):
    """Читает метаданные без запуска кода (как в exteraGram: __id__, __name__ ...)."""
    meta = {}
    tree = tree or _read_tree(path)
    for node in tree.body:
        key = _metadata_name(node)
        if key:
            try:
                meta[key] = ast.literal_eval(node.value)
            except Exception:
                pass
    return meta


def _looks_like_plugin(path, tree=None):
    """Do not mistake helper .py files in plugin bundles for standalone plugins."""
    try:
        tree = tree or _read_tree(path)
        if any(_metadata_name(n) for n in tree.body):
            return True
        for node in tree.body:
            if not isinstance(node, ast.ClassDef):
                continue
            for base in node.bases:
                name = base.id if isinstance(base, ast.Name) else base.attr if isinstance(base, ast.Attribute) else ""
                if name in ("BasePlugin", "Plugin"):
                    return True
        return False
    except Exception:
        # Keep malformed standalone scripts visible so the user sees a useful error.
        return True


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
    inst.enabled = False
    inst.stop_event.set()
    if lifecycle:
        lifecycle.stop(pid)
    try:
        inst.on_app_event(base_plugin.AppEvent.STOP)
    except BaseException:
        android_utils.log(traceback.format_exc())
    try:
        with lifecycle.cleanup_context(inst._lifecycle) if lifecycle else nullcontext():
            inst.on_plugin_unload()
    except BaseException:
        android_utils.log(traceback.format_exc())
    for c in reversed(getattr(inst, "_cleanups", [])):
        try:
            c()
        except BaseException:
            android_utils.log(traceback.format_exc())
    try:
        inst._registered_hooks.clear()
        inst._send_message_hooks.clear()
        inst._menu_items.clear()
    except Exception:
        pass
    plugin_settings._instances.pop(pid, None)
    # __name__ is a user-visible metadata field in .plugin files.
    name = _module_name(pid)
    if sys.modules.get(name) is module:
        sys.modules.pop(name)
    for key in tuple(sys.modules):
        if key.startswith(name + "."):
            sys.modules.pop(key, None)
    for imported in reversed(getattr(module, "__telegyou_imports__", [])):
        sys.modules.pop(imported, None)


def _module_imports_since(before, roots):
    roots = [os.path.realpath(root) + os.sep for root in roots]
    found = []
    for name in set(sys.modules) - before:
        loaded = sys.modules.get(name)
        path = getattr(loaded, "__file__", None)
        if path:
            try:
                real = os.path.realpath(path)
                if any(real.startswith(root) for root in roots):
                    found.append(name)
            except (OSError, TypeError):
                pass
    return found


def _finish(module, meta, pid):
    cls = _find_plugin_class(module)
    if cls is None:
        raise RuntimeError("no BasePlugin subclass in plugin (expected class derived from BasePlugin)")
    if pid in _loaded:
        _unload(pid)
    # SDK clients may read their saved settings in __init__.
    cls.id = pid
    if lifecycle:
        lifecycle.begin(pid)
        scope = lifecycle._scopes[pid]
        module.__extera_plugin_scope__ = scope
        prefix = _module_name(pid) + "."
        for name, submodule in list(sys.modules.items()):
            if name.startswith(prefix) and submodule is not None:
                submodule.__extera_plugin_scope__ = scope
    try:
        with lifecycle.plugin_context(pid) if lifecycle else nullcontext():
            inst = cls()
            if not hasattr(inst, "_stop_event"):
                base_plugin.BasePlugin.__init__(inst)
    except BaseException:
        if lifecycle:
            lifecycle.stop(pid)
        raise
    inst.enabled = True
    inst.initialized = False
    inst.error_message = None
    inst.id = pid
    from log_utils import get_logger
    if not hasattr(inst, "logger"):
        inst.logger = get_logger(pid)
    inst.name = str(meta.get("name", pid))
    inst.description = str(meta.get("description", ""))
    inst.author = str(meta.get("author", ""))
    inst.version = str(meta.get("version", ""))
    inst.min_version = str(meta.get("min_version", ""))
    inst.app_version = str(meta.get("app_version", ""))
    inst.sdk_version = str(meta.get("sdk_version", ""))
    inst.category = str(meta.get("category", ""))
    inst.icon = str(meta.get("icon", ""))
    inst.requirements = meta.get("requirements") or []
    inst.metadata = base_plugin.PluginMetadata(inst.id, inst.name, inst.description, inst.author,
                                               inst.version, inst.icon, inst.min_version, inst.requirements)
    plugin_settings._instances[pid] = inst
    try:
        if lifecycle:
            inst._lifecycle = scope
            inst.register_cleanup(lambda: lifecycle.stop(pid))
        with lifecycle.plugin_context(pid) if lifecycle else nullcontext():
            inst.on_plugin_load()
            inst.initialized = True
            inst.on_app_event(base_plugin.AppEvent.START)
    except BaseException:
        plugin_settings._instances.pop(pid, None)
        inst.stop_event.set()
        for cleanup in reversed(getattr(inst, "_cleanups", [])):
            try:
                cleanup()
            except Exception:
                android_utils.log(traceback.format_exc())
        raise
    _loaded[pid] = (module, inst)


def dispatch_app_event(event):
    event = base_plugin.AppEvent[event]
    if event not in (base_plugin.AppEvent.RESUME, base_plugin.AppEvent.PAUSE):
        raise ValueError("START and STOP are managed by the loader")
    for pid, (_, inst) in list(_loaded.items()):
        if inst.stop_event.is_set() or getattr(inst, "_last_event", None) == event:
            continue
        inst._last_event = event
        try:
            with lifecycle.plugin_context(pid) if lifecycle else nullcontext():
                inst.on_app_event(event)
        except BaseException:
            android_utils.log("[%s] lifecycle error: %s" % (pid, traceback.format_exc()))


def _add_path(path):
    path = os.path.realpath(path)
    if path not in sys.path:
        sys.path.insert(0, path)
    _managed_paths.add(path)


def _module_name(pid):
    # IDs are arbitrary plugin metadata, not valid Python identifiers.
    import hashlib
    return "telegyou_plugin_" + hashlib.sha256(str(pid).encode("utf-8")).hexdigest()[:16]


def _dependencies(meta):
    requirements = meta.get("requirements") or []
    if not requirements:
        return []
    if isinstance(requirements, str):
        import re
        requirements = re.split(r",\s*(?=[A-Za-z_])", requirements)
    if not isinstance(requirements, list) or not all(isinstance(req, str) for req in requirements):
        raise ValueError("Invalid plugin requirements")
    meta["requirements"] = requirements
    from com.exteragram.messenger.plugins.pip import PipController
    from java.util import ArrayList
    deps = ArrayList()
    for req in requirements:
        deps.add(req)
    paths = list(PipController.INSTANCE.installDependencies(deps, str(meta["id"]), None))
    protected = {"base_plugin", "telegyou_plugins", "client_utils", "android_utils", "ui",
                 "file_utils", "plugin_settings", "extera_utils", "elyxcore", "java", "hook_utils"}
    for path in paths:
        if protected.intersection(os.path.splitext(f)[0] for f in os.listdir(path)):
            raise ValueError("Dependency conflicts with plugin SDK")
    for path in paths:
        if path not in sys.path:
            sys.path.append(path)
            _managed_paths.add(path)
    return paths


def _load(path, meta):
    pid = str(meta.get("id"))
    dependencies = _dependencies(meta)
    module_name = _module_name(pid)
    module = types.ModuleType(module_name)
    module.__file__ = path
    module.__package__ = module_name
    sys.modules[module_name] = module
    before = set(sys.modules)
    plugin_dir = os.path.dirname(os.path.realpath(path))
    try:
        # Add the plugin directory for sibling imports, without permanently
        # accumulating duplicate entries across reloads.
        module.__path__ = [plugin_dir]
        _add_path(plugin_dir)
        with open(path, encoding="utf-8-sig") as f:
            code = compile(f.read(), path, "exec")
        exec(code, module.__dict__)
        _finish(module, meta, pid)
        module.__telegyou_imports__ = _module_imports_since(before, [plugin_dir] + dependencies)
    except BaseException:
        for imported in _module_imports_since(before, [plugin_dir] + dependencies):
            sys.modules.pop(imported, None)
        sys.modules.pop(module_name, None)
        raise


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
    # Resolve Elyx metadata placeholders (for example "{description}") as data.
    for key in ("name", "description"):
        value = meta.get(key)
        if isinstance(value, str) and value.startswith("{") and value.endswith("}"):
            strings = Strings(_safe_join(root, refmap.get("strings") or "strings"))
            meta[key] = strings.get(value[1:-1], value)
    return refmap, meta, entry, root


class _BundleLoader:
    """Supply the owning bundle's imports to helpers, including deferred imports."""
    def __init__(self, loader, package):
        self.loader = loader
        self.package = package

    def __getattr__(self, key):
        return getattr(self.loader, key)

    def exec_module(self, module):
        module.__builtins__ = self.package.__builtins__
        module.elyx = self.package.elyx
        if hasattr(self.package, "__extera_plugin_scope__"):
            module.__extera_plugin_scope__ = self.package.__extera_plugin_scope__
        self.loader.exec_module(module)


class _BundleFinder:
    @staticmethod
    def find_spec(fullname, path=None, target=None):
        if not path or not fullname.startswith("telegyou_plugin_"):
            return None
        package = sys.modules.get(fullname.partition(".")[0])
        if package is None or not hasattr(package, "elyx"):
            return None
        spec = PathFinder.find_spec(fullname, path, target)
        if spec and isinstance(spec.loader, (SourceFileLoader, SourcelessFileLoader)):
            spec.loader = _BundleLoader(spec.loader, package)
            return spec
        return None


# Install once for the interpreter. No bundle references survive unload here.
sys.meta_path.insert(sys.meta_path.index(PathFinder) if PathFinder in sys.meta_path else 0, _BundleFinder)


def _load_elyx(root, refmap, meta, entry):
    pid = str(meta["id"])
    elyx = types.ModuleType("elyx")
    elyx.assets = Assets(_safe_join(root, refmap.get("assets") or "assets"))
    elyx.strings = Strings(_safe_join(root, refmap.get("strings") or "strings"))
    elyx.refmap = dict(refmap)
    elyx.metainfo = dict(meta)
    elyx.settings = plugin_settings.SettingsController(pid)
    elyx.root = root
    elyx.Asset, elyx.Assets, elyx.Strings = Asset, Assets, Strings
    elyx.SettingsController = plugin_settings.SettingsController
    if lifecycle is not None:
        import elyxcore
        for symbol in elyxcore.__all__:
            setattr(elyx, symbol, getattr(elyxcore, symbol))
        if elyx.assets.dir_path.is_dir():
            elyx.assets = elyx.Assets(elyx.assets.dir_path)
        translations = dict(elyx.strings.all_strings)
        for code, values in list(translations.items()):
            if code.startswith("strings_"):
                translations.setdefault(code[8:], values)
        elyx.strings = elyx.Strings(translations)

    def environment():
        return {k: getattr(elyx, k) for k in ("settings", "refmap", "metainfo", "assets", "strings")}

    def import_module(target, package=None):
        from importlib import import_module as load
        if target.startswith("."):
            return load(target, package or name)
        first = target.split(".")[0]
        if first.isidentifier() and any(
                os.path.exists(os.path.join(folder, first + suffix))
                for folder in module.__path__ for suffix in ("", ".py", ".pyc")):
            return load("." + target, name)
        return load(target, package)

    elyx.get_environment = environment
    elyx.import_module = import_module

    # A module-level alias in sys.modules would point every late import at the last package.
    def package_import(name, globals=None, locals=None, fromlist=(), level=0):
        if not level and name == "elyx":
            return elyx
        return builtins.__import__(name, globals, locals, fromlist, level)

    def bind(module):
        module.__package__ = name
        module.__path__ = list(dict.fromkeys((os.path.dirname(entry), root)))
        module.__builtins__ = dict(vars(builtins), __import__=package_import)
        module.elyx = elyx

    paths = [root] + _dependencies(meta)
    wheels = _safe_join(root, refmap.get("wheels", "wheels"))
    if os.path.isdir(wheels):
        paths += [os.path.join(wheels, w) for w in sorted(os.listdir(wheels)) if w.endswith(".whl")]
    added = [os.path.realpath(p) for p in paths if os.path.realpath(p) not in sys.path]
    for p in reversed(added):
        _add_path(p)
    name = _module_name(pid)
    module = None
    before = set(sys.modules)
    try:
        if entry.endswith(".pyc"):
            import importlib.machinery
            import importlib.util
            loader = importlib.machinery.SourcelessFileLoader(name, entry)
            spec = importlib.util.spec_from_loader(name, loader)
            module = importlib.util.module_from_spec(spec)
            sys.modules[name] = module
            bind(module)
            loader.exec_module(module)
        else:
            with open(entry, encoding="utf-8-sig") as f:
                code = compile(f.read(), entry, "exec")
            module = types.ModuleType(name)
            module.__file__ = entry
            bind(module)
            sys.modules[name] = module
            exec(code, module.__dict__)
        _finish(module, meta, pid)
        module.__telegyou_imports__ = _module_imports_since(before, paths)
    except BaseException:
        for imported in _module_imports_since(before, paths):
            sys.modules.pop(imported, None)
        sys.modules.pop(name, None)
        for path in added:
            if path in sys.path:
                sys.path.remove(path)
            _managed_paths.discard(path)
        raise


def load_all(folder, disabled_json="[]"):
    """Загружает все включённые плагины из папки. Возвращает JSON со списком."""
    global _managed_paths
    # Drop import paths added by the previous scan; removed/replaced plugins
    # must not leave executable code reachable from sys.path.
    for path in _managed_paths:
        try:
            while path in sys.path:
                sys.path.remove(path)
        except ValueError:
            pass
    _managed_paths = set()
    try:
        raw_disabled = json.loads(disabled_json or "[]")
        if not isinstance(raw_disabled, list):
            raise ValueError("disabled plugin list must be a JSON array")
        disabled = set(str(x) for x in raw_disabled)
    except Exception as e:
        android_utils.log("Invalid disabled plugin list; disabling all plugins: %s" % e)
        disabled = {"*"}
    base_plugin.SETTINGS_DIR = folder
    all_off = "*" in disabled
    for pid in list(_loaded):
        _unload(pid)
    result = []
    seen_ids = set()
    if not os.path.isdir(folder):
        os.makedirs(folder, exist_ok=True)
    for name in sorted(os.listdir(folder)):
        if name.startswith("."):
            continue  # pending installs must not run before confirmation
        lower_name = name.lower()
        if not lower_name.endswith((".py", ".plugin")):
            continue
        path = os.path.join(folder, name)
        tree = None
        if lower_name.endswith(".py"):
            try:
                tree = _read_tree(path)
            except Exception:
                # Let the regular per-plugin error handler report syntax/IO errors.
                pass
        if lower_name.endswith(".py") and not _looks_like_plugin(path, tree):
            continue
        info = {"file": name, "id": name.rsplit(".", 1)[0], "name": name, "author": "",
                "version": "", "description": "", "enabled": False, "error": ""}
        try:
            meta = _read_meta(path)
            if not meta.get("id"):
                meta["id"] = info["id"]
            info.update({k: str(meta.get(k, info.get(k, ""))) for k in
                         ("id", "name", "author", "version", "description", "icon")})
            if not info["id"].strip() or any(c in info["id"] for c in ("/", "\\", "\0")):
                raise RuntimeError("invalid plugin id")
            if info["id"] in seen_ids:
                raise RuntimeError("duplicate plugin id: %s" % info["id"])
            seen_ids.add(info["id"])
            if all_off or info["id"] in disabled:
                info["error"] = ""
            else:
                _load(path, meta)
                info["enabled"] = True
        except (Exception, SystemExit) as e:
            info["error"] = "%s: %s" % (type(e).__name__, e)
            android_utils.log("[%s] %s" % (info["id"], traceback.format_exc()))
        result.append(info)
    elyx_root = os.path.join(folder, "ElyxPlugins")
    if os.path.isdir(elyx_root):
        for d in sorted(os.listdir(elyx_root)):
            if d.startswith("."):
                continue
            root = os.path.join(elyx_root, d)
            if not os.path.isdir(root):
                continue
            info = {"file": "ElyxPlugins/" + d, "id": d, "name": d, "author": "",
                    "version": "", "description": "", "enabled": False, "error": ""}
            try:
                refmap, meta, entry, root = _elyx_info(root)
                if not meta.get("id"):
                    meta["id"] = d
                info.update({k: str(meta.get(k, info.get(k, ""))) for k in
                             ("id", "name", "author", "version", "description", "icon")})
                if not info["id"].strip() or any(c in info["id"] for c in ("/", "\\", "\0")):
                    raise RuntimeError("invalid plugin id")
                if info["id"] in seen_ids:
                    raise RuntimeError("duplicate plugin id: %s" % info["id"])
                seen_ids.add(info["id"])
                if not (all_off or info["id"] in disabled):
                    _load_elyx(root, refmap, meta, entry)
                    info["enabled"] = True
            except (Exception, SystemExit) as e:
                info["error"] = "%s: %s" % (type(e).__name__, e)
                android_utils.log("[%s] %s" % (info["id"], traceback.format_exc()))
            result.append(info)
    try:
        from org.telegram.messenger import TelegyouPlugins
        TelegyouPlugins.requireNetworkEvents(any(plugin._registered_hooks for _, plugin in _loaded.values()))
    except (ImportError, AttributeError):
        pass
    return json.dumps(result, ensure_ascii=False)


def engine_info():
    return "Python %s" % sys.version.split()[0]


def logs():
    return android_utils.get_logs()


# ---------- настройки плагинов (create_settings) ----------

def _items(pid, path):
    item = _loaded.get(pid)
    if not item:
        return None, []
    inst = item[1]
    inst._settings_error = ""
    try:
        items = list(inst.create_settings() or [])
        for step in path.split(".") if path else ():
            if not step.isdecimal() or int(step) >= len(items):
                return inst, []
            create = getattr(items[int(step)], "create_sub_fragment", None)
            if not callable(create):
                return inst, []
            items = list(create() or [])
        return inst, items
    except Exception as exc:
        inst._settings_error = f"{type(exc).__name__}: {exc}"
        android_utils.log(traceback.format_exc())
        return inst, []


def settings_json(pid, path=""):
    inst, items = _items(pid, path)
    if inst and inst._settings_error:
        return json.dumps([{"type": "text", "red": True, "text": inst._settings_error}])
    out = []
    for i, it in enumerate(items):
        t = getattr(it, "type", it.__class__.__name__.lower())
        d = {"i": i, "type": t, "text": str(getattr(it, "text", "") or ""),
             "subtext": str(getattr(it, "subtext", "") or "")}
        if t == "edit_text":
            d.update(type="input", text=str(getattr(it, "hint", "") or ""))
        if t == "custom":
            d["supported"] = lifecycle is not None
        elif getattr(it, "create_sub_fragment", None):
            d["nested"] = True
        if hasattr(it, "icon"):
            d["icon"] = getattr(it, "icon", None)
        if hasattr(it, "link_alias"):
            d["link_alias"] = getattr(it, "link_alias", None)
        if hasattr(it, "on_long_click"):
            d["has_long_click"] = bool(getattr(it, "on_long_click", None))
        if hasattr(it, "multiline"):
            d["multiline"] = bool(it.multiline)
        if hasattr(it, "max_length"):
            d["max_length"] = int(it.max_length or 0)
        if hasattr(it, "mask"):
            d["mask"] = getattr(it, "mask", None)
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


def set_setting(pid, key, value_json, path=""):
    inst, items = _items(pid, path)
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


def click_setting(pid, index, path="", view=None, long_press=False):
    import inspect
    inst, items = _items(pid, path)
    if not inst or not 0 <= index < len(items):
        raise LookupError("Setting no longer available")
    callback = getattr(items[index], "on_long_click" if long_press else "on_click", None)
    if callback:
        try:
            parameters = inspect.signature(callback).parameters
        except (TypeError, ValueError):
            parameters = None
        callback() if parameters == {} else callback(view)


_MANAGER_ACTIONS = {"catalog": ("open_install_dialog", "show_add_button"),
                    "updates": ("open_update_dialog", "show_update_button")}


def plugin_status(pid):
    item = _loaded.get(pid)
    if not item:
        return "{}"
    plugin = item[1]
    status = {key: callable(getattr(plugin, method, None)) and bool(plugin.get_setting(pref, True))
              for key, (method, pref) in _MANAGER_ACTIONS.items()}
    status.update(menus=len(plugin._menu_items),
                  events=len(plugin._registered_hooks) + len(plugin._send_message_hooks),
                  native=getattr(plugin, "_native_count", 0),
                  warning=getattr(plugin, "_native_warning", ""))
    return json.dumps(status, ensure_ascii=False)


def manager_action(pid, key):
    plugin = _loaded[pid][1]
    if plugin.stop_event.is_set():
        raise RuntimeError("Plugin stopped")
    method, pref = _MANAGER_ACTIONS[key]
    if plugin.get_setting(pref, True):
        getattr(plugin, method)()


# ---------- диспетчер хуков и пунктов меню ----------

class _HookParams:
    def __init__(self, data=None):
        if isinstance(data, dict):
            for k, v in data.items():
                setattr(self, k, v)

    def get(self, key, default=None):
        return getattr(self, key, default)

    def to_dict(self):
        return {k: v for k, v in self.__dict__.items() if not k.startswith("_")}


def dispatch_send_message(account, params_json="{}"):
    with client_utils.account_scope(account):
        return _dispatch_send_message(account, params_json)


def _dispatch_send_message(account, params_json):
    try:
        raw = json.loads(params_json) if params_json else {}
    except Exception:
        raw = {}
    params = _HookParams(raw)
    candidates = []
    for pid, (_, inst) in list(_loaded.items()):
        hooks = getattr(inst, "_send_message_hooks", None)
        if hooks:
            prio = max(hooks)
            candidates.append((prio, pid, inst))
        elif type(inst).on_send_message_hook is not base_plugin.BasePlugin.on_send_message_hook:
            candidates.append((0, pid, inst))
    candidates.sort(key=lambda x: (-x[0], x[1]))

    modified = False
    for _, pid, inst in candidates:
        try:
            res = inst.on_send_message_hook(account, params)
            if not isinstance(res, base_plugin.HookResult):
                continue
            strategy = res.strategy
            if strategy == base_plugin.HookStrategy.CANCEL:
                return json.dumps({"cancel": True, "modify": False}, ensure_ascii=False)
            if strategy in (base_plugin.HookStrategy.MODIFY, base_plugin.HookStrategy.MODIFY_FINAL):
                if res.params is not None:
                    if isinstance(res.params, _HookParams):
                        params = res.params
                    elif isinstance(res.params, dict):
                        for k, v in res.params.items():
                            setattr(params, k, v)
                    else:
                        params = res.params
                modified = True
                if strategy == base_plugin.HookStrategy.MODIFY_FINAL:
                    break
        except Exception:
            android_utils.log("[%s] on_send_message_hook error:\n%s" % (pid, traceback.format_exc()))

    out = {"cancel": False, "modify": modified}
    if modified:
        if isinstance(params, _HookParams):
            out["params"] = params.to_dict()
        elif isinstance(params, dict):
            out["params"] = params
        else:
            out["params"] = {"message": getattr(params, "message", "")}
    return json.dumps(out, ensure_ascii=False)


def dispatch_hook(kind, name, account, payload_json="{}"):
    with client_utils.account_scope(account):
        return _dispatch_hook(kind, name, account, payload_json)


def _dispatch_hook(kind, name, account, payload_json):
    try:
        raw = json.loads(payload_json) if payload_json else {}
    except Exception:
        raw = {}
    obj = _HookParams(raw)
    matched = []
    for pid, (_, inst) in list(_loaded.items()):
        for h in getattr(inst, "_registered_hooks", []):
            hname = h.get("name", "")
            if not hname:
                continue
            if (h.get("match_substring") and hname in name) or (hname == name):
                matched.append((h.get("priority", 0), pid, inst))
                break
    matched.sort(key=lambda x: (-x[0], x[1]))

    modified = False
    for _, pid, inst in matched:
        try:
            if kind == "pre_request":
                res = inst.pre_request_hook(name, account, obj)
            elif kind == "post_request":
                res = inst.post_request_hook(name, account, obj, getattr(obj, "error", None))
            elif kind == "on_update":
                res = inst.on_update_hook(name, account, obj)
            elif kind == "on_updates":
                res = inst.on_updates_hook(name, account, obj)
            else:
                res = None
            if isinstance(res, base_plugin.HookResult):
                if res.strategy == base_plugin.HookStrategy.CANCEL:
                    return json.dumps({"cancel": True, "modify": False}, ensure_ascii=False)
                if res.strategy in (base_plugin.HookStrategy.MODIFY, base_plugin.HookStrategy.MODIFY_FINAL):
                    modified = True
                    if res.strategy == base_plugin.HookStrategy.MODIFY_FINAL:
                        break
        except Exception:
            android_utils.log("[%s] %s error:\n%s" % (pid, kind, traceback.format_exc()))

    return json.dumps({"cancel": False, "modify": modified}, ensure_ascii=False)


def get_menu_items(menu_type="", context=None):
    out = []
    target = str(menu_type or "").lower()
    for pid, (_, inst) in list(_loaded.items()):
        for item_id, data in list(getattr(inst, "_menu_items", {}).items()):
            mt = getattr(data, "menu_type", None)
            mt_val = mt.value if hasattr(mt, "value") else str(mt or "")
            mt_low = mt_val.lower()
            if target and mt_low != target and mt_low != (target + "_menu"):
                continue
            if context is not None and data.condition:
                try:
                    from org.mvel2 import MVEL
                    if not MVEL.evalToBoolean(data.condition, context):
                        continue
                except Exception:
                    android_utils.log(traceback.format_exc())
                    continue
            out.append({
                "long_click": bool(data.on_long_click),
                "plugin_id": pid,
                "item_id": str(item_id),
                "text": str(getattr(data, "text", "") or ""),
                "subtext": str(getattr(data, "subtext", "") or ""),
                "icon": getattr(data, "icon", None),
                "menu_type": mt_val,
                "priority": int(getattr(data, "priority", 0) or 0),
            })
    out.sort(key=lambda x: (-x["priority"], x["plugin_id"], x["item_id"]))
    return json.dumps(out, ensure_ascii=False)


def invoke_menu_item(plugin_id, item_id, context_json="{}", long_click=False):
    item = _loaded.get(plugin_id)
    if not item:
        return json.dumps({"ok": False, "error": "plugin not loaded"})
    inst = item[1]
    data = getattr(inst, "_menu_items", {}).get(str(item_id))
    callback = getattr(data, "on_long_click" if long_click else "on_click", None)
    if not callback:
        return json.dumps({"ok": False, "error": "menu item not found"})
    try:
        if isinstance(context_json, str):
            ctx = json.loads(context_json or "{}")
        elif isinstance(context_json, dict):
            ctx = context_json.copy()
        else:
            ctx = {str(k): context_json.get(k) for k in context_json.keySet().toArray()}
        import inspect
        try:
            params = inspect.signature(callback).parameters
        except (TypeError, ValueError):
            params = None
        with client_utils.account_scope(ctx.get("account")):
            callback() if params == {} else callback(ctx)
        return json.dumps({"ok": True})
    except Exception as e:
        android_utils.log("[%s] menu item %s error:\n%s" % (plugin_id, item_id, traceback.format_exc()))
        return json.dumps({"ok": False, "error": "%s: %s" % (type(e).__name__, e)})


def open_catalog_item(engine, plugin_id):
    """Open the manager's own details flow on an explicit tap, without ART hooks."""
    item = _loaded.get(engine)
    show = getattr(item[1], "show_plugin_info_and_install", None) if item else None
    if not callable(show):
        return False
    show(plugin_id)
    return True

# The array is supplied by Chaquopy. Keep the original Java objects across callbacks.
def dispatch_event(kind, name, account, pair):
    method, field = {
        "pre_request": ("pre_request_hook", "request"),
        "post_request": ("post_request_hook", "response"),
        "on_update": ("on_update_hook", "update"),
        "on_updates": ("on_updates_hook", "updates"),
        "send_message": ("on_send_message_hook", "params"),
    }[kind]
    handlers = []
    for pid, (_, plugin) in list(_loaded.items()):
        priorities = [h["priority"] for h in plugin._registered_hooks
                      if h["name"] and (h["name"] == name or h["match_substring"] and h["name"] in name)]
        if kind == "send_message":
            priorities.extend(plugin._send_message_hooks)
            if not priorities and not plugin._send_hook_removed and type(plugin).on_send_message_hook is not base_plugin.BasePlugin.on_send_message_hook:
                priorities.append(0)
        if priorities:
            handlers.append((-max(priorities), pid, plugin))
    with client_utils.account_scope(account):
        for _, pid, plugin in sorted(handlers):
            if plugin.stop_event.is_set():
                continue
            watchdog = None
            if lifecycle:
                from com.exteragram.messenger.plugins import PluginsController
                watchdog = PluginsController.getInstance().watchdog
                watchdog.onPluginExecutionStarted(pid)
            try:
                if kind == "send_message":
                    result = plugin.on_send_message_hook(account, pair[0])
                elif kind == "post_request":
                    result = plugin.post_request_hook(name, account, pair[0], pair[1])
                else:
                    result = getattr(plugin, method)(name, account, pair[0])
                if not isinstance(result, base_plugin.HookResult):
                    continue
                strategy = result.strategy
                if strategy == base_plugin.HookStrategy.CANCEL:
                    if kind != "post_request":
                        pair[0] = None
                    return
                if strategy in (base_plugin.HookStrategy.MODIFY, base_plugin.HookStrategy.MODIFY_FINAL):
                    value = getattr(result, field)
                    if kind == "post_request":
                        if value is not None or result.error is not None:
                            pair[0], pair[1] = value, result.error
                    elif value is not None:
                        if kind == "send_message" and isinstance(value, dict):
                            for key, item in value.items():
                                setattr(pair[0], key, item)
                        else:
                            pair[0] = value
                    if strategy == base_plugin.HookStrategy.MODIFY_FINAL:
                        return
            except BaseException:
                android_utils.log("[%s] %s: %s" % (pid, method, traceback.format_exc()))

            finally:
                if watchdog is not None:
                    watchdog.onPluginExecutionFinished(pid)


def custom_setting(pid, path, index, host):
    from com.exteragram.messenger.plugins import PluginsController
    from com.exteragram.messenger.plugins.models import CustomSetting
    from org.telegram.ui.Components import UItem
    inst, items = _items(pid, path)
    if not inst or not 0 <= index < len(items):
        return None
    entry = items[index]
    plugin = PluginsController.getInstance().getPlugin(pid)
    factory = getattr(entry.factory, "java", entry.factory)
    item = entry.item
    if factory is not None:
        setting = CustomSetting(factory, entry.factory_args, entry.on_click,
                                entry.create_sub_fragment, entry.on_long_click, entry.link_alias)
        item = factory.create(plugin, setting, entry.factory_args)
    elif entry.view is not None:
        item = UItem.asCustom(entry.view)
    if item is None:
        return None

    def tap(view, long_press):
        if inst.stop_event.is_set():
            return False
        callback = entry.on_long_click if long_press else entry.on_click
        if callback:
            callback(view)
        elif factory is not None:
            (factory.onLongClick if long_press else factory.onClick)(plugin, item, view)
        else:
            return False
        return True
    from org.telegram.messenger import TelegyouPython
    return TelegyouPython.renderCustom(host, item, tap)
