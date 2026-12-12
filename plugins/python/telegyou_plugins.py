# Telegyou: загрузчик плагинов.
# Система плагинов и формат .plugin - функция exteraGram (exteraSquad),
# https://github.com/exteraSquad/exteraGram (GPL-3.0-or-later).
import ast
import importlib
import inspect
import json
import os
import sys
import traceback
import types

import android_utils
import base_plugin

_loaded = {}  # id -> (module, instance)
_managed_paths = set()
META_KEYS = ("__id__", "__name__", "__description__", "__author__", "__version__",
             "__icon__", "__min_version__")


def _read_tree(path):
    with open(path, encoding="utf-8-sig") as f:
        return ast.parse(f.read(), path)


def _read_meta(path, tree=None):
    """Читает метаданные без запуска кода (как в exteraGram: __id__, __name__ ...)."""
    meta = {}
    tree = tree or _read_tree(path)
    for node in tree.body:
        if isinstance(node, ast.Assign) and len(node.targets) == 1 \
                and isinstance(node.targets[0], ast.Name) and node.targets[0].id in META_KEYS:
            try:
                meta[node.targets[0].id.strip("_")] = ast.literal_eval(node.value)
            except Exception:
                pass
    return meta


def _looks_like_plugin(path, tree=None):
    """Do not mistake helper .py files in plugin bundles for standalone plugins."""
    try:
        tree = tree or _read_tree(path)
        if any(isinstance(n, ast.Assign) and any(isinstance(t, ast.Name) and t.id in META_KEYS for t in n.targets)
               for n in tree.body):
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
    fallback = None
    for value in vars(module).values():
        if isinstance(value, type) and value is not base_plugin.BasePlugin and issubclass(value, base_plugin.BasePlugin):
            if value.__module__ == module.__name__:
                return value
            if fallback is None:
                fallback = value
    return fallback


def _unload(pid):
    item = _loaded.pop(pid, None)
    if not item:
        return
    module, inst = item
    try:
        inst.on_app_event(base_plugin.AppEvent.STOP)
    except BaseException:
        android_utils.log(traceback.format_exc())
    try:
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
    push_summary()
    # Plugins often overwrite __name__ with a human-readable title.
    name = _module_name(pid)
    for key in list(sys.modules):
        if key == name or key.startswith(name + "."):
            sys.modules.pop(key, None)
    if getattr(module, "__telegyou_elyx__", None) is not None:
        resolver = _ELYX_STATE.get("resolver")
        if resolver is not None:
            resolver.unregister(pid)
            if not resolver.shims:
                _elyx_detach()
    own = _plugin_roots(getattr(module, "__path__", []) or [])
    others = _plugin_roots(list(_managed_paths) + list(_ROOTS.values()))
    for imported in reversed(getattr(module, "__telegyou_imports__", [])):
        mod = sys.modules.get(imported)
        if mod is None:
            continue
        real = _file_of(mod)
        if real is None:
            sys.modules.pop(imported, None)
        elif any(real.startswith(root) for root in own):
            sys.modules.pop(imported, None)
        elif not any(real.startswith(root) for root in others):
            sys.modules.pop(imported, None)
        # A same-named module now owned by another plugin is left in place.


def _patch_bundle_imports(names, bundle_import):
    # Sibling modules keep their own builtins dict; give every plugin-owned
    # module the same elyx shim so delayed imports stay per-plugin.
    import builtins
    shared = dict(vars(builtins), __import__=bundle_import)
    for name in names:
        mod = sys.modules.get(name)
        if isinstance(mod, types.ModuleType):
            try:
                mod.__builtins__ = shared
            except (TypeError, AttributeError):
                pass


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
    inst = cls()
    inst.id = pid
    inst.name = str(meta.get("name", pid))
    inst.description = str(meta.get("description", ""))
    inst.author = str(meta.get("author", ""))
    inst.version = str(meta.get("version", ""))
    inst.min_version = str(meta.get("min_version", ""))
    inst._load_settings()
    try:
        # Preserve implicit handlers, but allow explicit unregistration later.
        if type(inst).on_send_message_hook is not base_plugin.BasePlugin.on_send_message_hook:
            inst._send_message_hooks.append(0)
        inst.on_plugin_load()
        try:
            inst.on_app_event(base_plugin.AppEvent.START)
        except (Exception, SystemExit):
            android_utils.log(traceback.format_exc())
    except BaseException:
        for cleanup in reversed(getattr(inst, "_cleanups", [])):
            try:
                cleanup()
            except Exception:
                android_utils.log(traceback.format_exc())
        raise
    _loaded[pid] = (module, inst)


def _add_path(path):
    path = os.path.realpath(path)
    if path not in sys.path:
        sys.path.insert(0, path)
        _managed_paths.add(path)


def _plugin_roots(paths):
    out = []
    for path in paths:
        try:
            out.append(os.path.realpath(path) + os.sep)
        except (OSError, TypeError):
            pass
    return out


def _file_of(mod):
    path = getattr(mod, "__file__", None)
    if not path:
        return None
    try:
        return os.path.realpath(path)
    except (OSError, TypeError):
        return None


def _stash_foreign(own_paths):
    """Temporarily remove other plugins' sibling modules so `import helper`
    resolves against this plugin's directory instead of a cached one."""
    own = _plugin_roots(own_paths)
    managed = _plugin_roots(list(_managed_paths) + list(_ROOTS.values()))
    stashed = {}
    for key in list(sys.modules):
        real = _file_of(sys.modules.get(key))
        if real is None:
            continue
        if any(real.startswith(root) for root in own):
            continue
        if any(real.startswith(root) for root in managed):
            stashed[key] = sys.modules.pop(key)
    return stashed


def _restore_stashed(stashed):
    for key, mod in stashed.items():
        if key not in sys.modules:
            sys.modules[key] = mod


def _module_name(pid):
    # IDs are arbitrary plugin metadata, not valid Python identifiers.
    import hashlib
    return "telegyou_plugin_" + hashlib.sha256(str(pid).encode("utf-8")).hexdigest()[:16]


def _load(path, meta):
    pid = str(meta.get("id"))
    module_name = _module_name(pid)
    module = types.ModuleType(module_name)
    module.__file__ = path
    module.__package__ = module_name
    sys.modules[module_name] = module
    plugin_dir = os.path.dirname(os.path.realpath(path))
    stashed = _stash_foreign([plugin_dir])
    before = set(sys.modules)
    try:
        # Add the plugin directory for sibling imports, without permanently
        # accumulating duplicate entries across reloads.
        module.__path__ = [plugin_dir]
        _add_path(plugin_dir)
        with open(path, encoding="utf-8-sig") as f:
            code = compile(f.read(), path, "exec")
        exec(code, module.__dict__)
        _finish(module, meta, pid)
        module.__telegyou_imports__ = _module_imports_since(before, [plugin_dir])
    except BaseException:
        for imported in _module_imports_since(before, [plugin_dir]):
            sys.modules.pop(imported, None)
        sys.modules.pop(module_name, None)
        _restore_stashed(stashed)
        raise
    _restore_stashed(stashed)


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


class _ElyxResolver(types.ModuleType):
    """Persistent `elyx` module that serves the shim of the calling plugin.

    Functions cache __builtins__ at definition time, so sibling modules cannot
    be re-pointed after import; resolving through the call stack keeps delayed
    `import elyx` correct on every thread while several bundles are loaded.
    """

    def __init__(self):
        super().__init__("elyx")
        self.shims = {}      # pid -> shim module
        self.owners = {}     # plugin module name -> pid (only when unique)
        self.ambiguous = set()
        self.fallback = None

    def register(self, pid, module_name, shim):
        self.shims[pid] = shim
        if module_name in self.ambiguous:
            return
        owner = self.owners.get(module_name)
        if owner is None:
            self.owners[module_name] = pid
        elif owner != pid:
            del self.owners[module_name]
            self.ambiguous.add(module_name)

    def unregister(self, pid):
        self.shims.pop(pid, None)
        for name, owner in list(self.owners.items()):
            if owner == pid:
                del self.owners[name]

    def _current(self):
        frame = sys._getframe(1)
        while frame is not None:
            pid = self.owners.get(frame.f_globals.get("__name__"))
            if pid is not None and pid in self.shims:
                return self.shims[pid]
            frame = frame.f_back
        if len(self.shims) == 1:
            return next(iter(self.shims.values()))
        return self.fallback

    @property
    def assets(self):
        shim = self._current()
        if shim is None:
            raise ImportError("elyx is not available: no plugin bundle is loaded")
        return shim.assets

    @property
    def refmap(self):
        shim = self._current()
        if shim is None:
            raise ImportError("elyx is not available: no plugin bundle is loaded")
        return shim.refmap

    @property
    def root(self):
        shim = self._current()
        if shim is None:
            raise ImportError("elyx is not available: no plugin bundle is loaded")
        return shim.root

    def __getattr__(self, name):
        shim = self._current()
        if shim is None:
            raise AttributeError(name)
        return getattr(shim, name)


_ELYX_STATE = {"resolver": None, "previous": None}


def _elyx_install(previous):
    resolver = _ELYX_STATE.get("resolver")
    if resolver is None:
        resolver = _ElyxResolver()
        _ELYX_STATE["resolver"] = resolver
        _ELYX_STATE["previous"] = previous
        if previous is not None and not isinstance(previous, _ElyxResolver):
            resolver.fallback = previous
    sys.modules["elyx"] = resolver
    return resolver


def _elyx_detach():
    resolver = _ELYX_STATE.get("resolver")
    if resolver is not None and sys.modules.get("elyx") is resolver:
        previous = _ELYX_STATE.get("previous")
        if previous is None:
            sys.modules.pop("elyx", None)
        else:
            sys.modules["elyx"] = previous
    _ELYX_STATE.clear()


def _load_elyx(root, refmap, meta, entry):
    root = _ROOTS.get(entry, root)
    pid = str(meta.get("id"))
    assets_dir = _safe_join(root, refmap.get("assets", "assets"))
    elyx = types.ModuleType("elyx")
    elyx.assets = _Assets(assets_dir)
    elyx.refmap = dict(refmap)
    elyx.root = root
    paths = [root]
    entry_dir = os.path.dirname(entry)
    if entry_dir != root:
        paths.insert(0, entry_dir)
    wheels = _safe_join(root, refmap.get("wheels", "wheels"))
    if os.path.isdir(wheels):
        paths += [os.path.join(wheels, w) for w in sorted(os.listdir(wheels)) if w.endswith(".whl")]
    for p in reversed(paths):
        _add_path(p)
    name = _module_name(pid)
    module = types.ModuleType(name)
    module.__file__ = entry
    module.__package__ = name
    module.__path__ = list(paths)
    # A delayed import in plugin A must not return the assets of plugin B.
    import builtins
    original_import = builtins.__import__

    def bundle_import(target, globals=None, locals=None, fromlist=(), level=0):
        if not level and (target == "elyx" or target.startswith("elyx.")):
            if fromlist and target != "elyx":
                obj = elyx
                for part in target.split(".")[1:]:
                    obj = getattr(obj, part)
                return obj
            return elyx
        return original_import(target, globals, locals, fromlist, level)

    module.__builtins__ = dict(vars(builtins), __import__=bundle_import)
    # Eager `import elyx` anywhere below resolves through the call stack.
    resolver = _elyx_install(sys.modules.get("elyx"))
    resolver.register(pid, name, elyx)
    module.__telegyou_elyx__ = elyx
    sys.modules[name] = module
    stashed = _stash_foreign(paths)
    before = set(sys.modules)
    try:
        if entry.endswith(".pyc"):
            loader = importlib.machinery.SourcelessFileLoader(name, entry)
            code = loader.get_code(name)
        else:
            with open(entry, encoding="utf-8-sig") as f:
                code = compile(f.read(), entry, "exec")
        exec(code, module.__dict__)
        _finish(module, meta, pid)
        module.__telegyou_imports__ = _module_imports_since(before, paths)
        _patch_bundle_imports(module.__telegyou_imports__, bundle_import)
        _restore_stashed(stashed)
    except BaseException:
        for imported in _module_imports_since(before, paths):
            sys.modules.pop(imported, None)
        sys.modules.pop(name, None)
        resolver.unregister(pid)
        _restore_stashed(stashed)
        raise


def _load_error(exc):
    message = "%s: %s" % (type(exc).__name__, exc)
    if not isinstance(exc, ImportError):
        return message
    # Chaquopy falls back to Python's "No module named com" when a Java
    # class is absent. Inspect IMPORT_NAME, also available in sourceless .pyc.
    try:
        import dis
        tb = exc.__traceback__
        while tb:
            previous = None
            for op in dis.get_instructions(tb.tb_frame.f_code):
                if op.offset == tb.tb_lasti and op.opname == "IMPORT_NAME":
                    package = op.argval
                    if package.split(".")[0] in ("com", "org", "android", "androidx", "java", "javax"):
                        names = previous.argval if previous and previous.opname == "LOAD_CONST" else None
                        target = ("from %s import %s" % (package, ", ".join(names))
                                  if names else "import " + package)
                        message = "%s [%s:%s] %s" % (
                            type(exc).__name__, os.path.basename(tb.tb_frame.f_code.co_filename),
                            tb.tb_lineno, target)
                if op.offset >= tb.tb_lasti:
                    break
                previous = op
            tb = tb.tb_next
    except Exception:
        pass  # Diagnostics must never prevent other plugins from loading.
    return message


def load_all(folder, disabled_json="[]"):
    """Загружает все включённые плагины из папки. Возвращает JSON со списком."""
    global _managed_paths
    for pid in list(_loaded):
        _unload(pid)
    if _ELYX_STATE.get("resolver") is not None:
        _elyx_detach()
    _ROOTS.clear()
    # Drop import paths added by the previous scan; removed/replaced plugins
    # must not leave executable code reachable from sys.path.
    for path in _managed_paths:
        try:
            while path in sys.path:
                sys.path.remove(path)
        except ValueError:
            pass
        sys.path_importer_cache.pop(path, None)
    _managed_paths = set()
    importlib.invalidate_caches()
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
    result = []
    seen_ids = set()
    if not os.path.isdir(folder):
        os.makedirs(folder, exist_ok=True)
    for name in sorted(os.listdir(folder)):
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
                         ("id", "name", "author", "version", "description")})
            if not info["id"].strip():
                raise RuntimeError("plugin id is empty")
            if info["id"] in seen_ids:
                raise RuntimeError("duplicate plugin id: %s" % info["id"])
            seen_ids.add(info["id"])
            if all_off or info["id"] in disabled:
                info["error"] = ""
            else:
                _load(path, meta)
                info["enabled"] = True
        except (Exception, SystemExit) as e:
            info["error"] = _load_error(e)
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
                info["entry"] = os.path.relpath(entry, folder)
                if not meta.get("id"):
                    meta["id"] = d
                info.update({k: str(meta.get(k, info.get(k, ""))) for k in
                             ("id", "name", "author", "version", "description")})
                if not info["id"].strip():
                    raise RuntimeError("plugin id is empty")
                if info["id"] in seen_ids:
                    raise RuntimeError("duplicate plugin id: %s" % info["id"])
                seen_ids.add(info["id"])
                if not (all_off or info["id"] in disabled):
                    _load_elyx(root, refmap, meta, entry)
                    info["enabled"] = True
            except (Exception, SystemExit) as e:
                info["error"] = _load_error(e)
                android_utils.log(traceback.format_exc())
            result.append(info)
    push_summary()
    return json.dumps(result, ensure_ascii=False)


def _hook_summary():
    """Есть ли у загруженных плагинов хуки отправки / пункты меню."""
    send = False
    menu = False
    for _, (_, inst) in _loaded.items():
        if not send and getattr(inst, "_send_message_hooks", None):
            send = True
        if not menu and getattr(inst, "_menu_items", None):
            menu = True
        if send and menu:
            break
    return send, menu


def push_summary():
    """Пушит в Java актуальные флаги, чтобы отправка сообщений и открытие
    контекстного меню не заходили в Python, когда подписчиков нет.
    Любая ошибка молча игнорируется: Java остаётся на fail-open."""
    try:
        from chaquopy.python import jclass
        send, menu = _hook_summary()
        jclass("org.telegram.messenger.TelegyouPlugins").updateHookSummary(send, menu)
    except Exception:
        pass


def engine_info():
    return "Python %s" % sys.version.split()[0]


def logs():
    return android_utils.get_logs()


# ---------- настройки плагинов (create_settings) ----------

def app_event(event):
    # Accept PluginsConstants.APP_* values ("app_resume") and enum names.
    name = str(event or "").strip().upper()
    if name.startswith("APP_"):
        name = name[4:]
    try:
        ev = base_plugin.AppEvent[name]
    except KeyError:
        android_utils.log("unknown app event: %r" % (event,))
        return
    for pid, (_, inst) in list(_loaded.items()):
        try:
            inst.on_app_event(ev)
        except (Exception, SystemExit):
            android_utils.log("[%s] %s: %s" % (pid, ev.name, traceback.format_exc()))


def settings_path_for_alias(pid, alias):
    """Locate the nested settings screen that carries `link_alias`."""
    if alias is None or str(alias) == "":
        return json.dumps({"path": "", "title": "", "found": False})
    _, items = _items(pid)
    for i, it in enumerate(items):
        if str(getattr(it, "link_alias", "") or "") == str(alias):
            factory = getattr(it, "create_sub_fragment", None)
            if callable(factory):
                return json.dumps({"path": str(i),
                                   "title": str(getattr(it, "text", "") or ""),
                                   "found": True})
            return json.dumps({"path": "", "title": "", "found": True})
    return json.dumps({"path": "", "title": "", "found": False})


def cleanup_plugin(pid):
    """Drop hooks and menu items of a still-loaded plugin (SDK cleanupPlugin)."""
    item = _loaded.get(pid)
    if not item:
        return
    inst = item[1]
    try:
        inst._registered_hooks.clear()
        inst._send_message_hooks.clear()
        inst._menu_items.clear()
    except Exception:
        android_utils.log(traceback.format_exc())


def call_setting_callback(callback, value):
    """Run an SDK on_change callback with isolated failures."""
    if callback is None:
        return
    try:
        callback(value)
    except (Exception, SystemExit):
        android_utils.log(traceback.format_exc())


def get_setting_json(pid, key, default_json="null"):
    import plugin_settings
    try:
        default = json.loads(default_json)
    except ValueError:
        default = None
    try:
        return json.dumps(plugin_settings.get_setting(pid, key, default),
                          ensure_ascii=False, allow_nan=False)
    except (TypeError, ValueError):
        return json.dumps(default)


def all_settings_json(pid):
    import plugin_settings
    try:
        return json.dumps(plugin_settings.get_all_settings(pid),
                          ensure_ascii=False, allow_nan=False)
    except (TypeError, ValueError):
        return "{}"


def _items(pid, path=""):
    item = _loaded.get(pid)
    if not item:
        return None, []
    inst = item[1]
    try:
        items = list(inst.create_settings() or [])
        for step in path.split(".") if path else ():
            if not step.isdecimal() or int(step) >= len(items):
                return inst, []
            factory = getattr(items[int(step)], "create_sub_fragment", None)
            if not callable(factory):
                return inst, []
            items = list(factory() or [])
        return inst, items
    except Exception:
        android_utils.log(traceback.format_exc())
        return inst, []


def settings_json(pid, path=""):
    inst, items = _items(pid, path)
    out = []
    for i, it in enumerate(items):
        t = getattr(it, "type", it.__class__.__name__.lower())
        d = {"i": i, "type": t, "text": str(getattr(it, "text", "") or ""),
             "subtext": str(getattr(it, "subtext", "") or "")}
        if t == "custom":
            # Custom UItem/View/factory rendering relies on exteraGram Java
            # classes and cannot be safely fabricated by the Telegyou host.
            d["supported"] = False
            d["reason"] = "Custom settings require exteraGram-only UI classes"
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


def _invoke(cb, arg):
    # A TypeError inside a callback must not cause a second invocation.
    try:
        signature = inspect.signature(cb)
    except (TypeError, ValueError):
        return cb(arg)
    try:
        signature.bind(arg)
    except TypeError:
        return cb()
    return cb(arg)


def click_setting(pid, index, path="", long_click=False):
    _, items = _items(pid, path)
    if 0 <= index < len(items):
        cb = getattr(items[index], "on_long_click" if long_click else "on_click", None)
        if cb:
            try:
                _invoke(cb, None)
            except Exception:
                android_utils.log(traceback.format_exc())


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


def get_menu_items(menu_type=""):
    out = []
    target = str(menu_type or "").lower()
    for pid, (_, inst) in list(_loaded.items()):
        for item_id, data in list(getattr(inst, "_menu_items", {}).items()):
            mt = getattr(data, "menu_type", None)
            mt_val = mt.value if hasattr(mt, "value") else str(mt or "")
            mt_low = mt_val.lower()
            if target and mt_low != target and mt_low != (target + "_menu"):
                continue
            out.append({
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


def invoke_menu_item(plugin_id, item_id, context_json="{}"):
    item = _loaded.get(plugin_id)
    if not item:
        return json.dumps({"ok": False, "error": "plugin not loaded"})
    inst = item[1]
    data = getattr(inst, "_menu_items", {}).get(str(item_id))
    if not data or not getattr(data, "on_click", None):
        return json.dumps({"ok": False, "error": "menu item not found"})
    try:
        ctx = json.loads(context_json) if context_json else {}
    except Exception:
        ctx = {}
    try:
        _invoke(data.on_click, ctx)
        return json.dumps({"ok": True})
    except Exception as e:
        android_utils.log("[%s] menu item %s error:\n%s" % (plugin_id, item_id, traceback.format_exc()))
        return json.dumps({"ok": False, "error": "%s: %s" % (type(e).__name__, e)})
