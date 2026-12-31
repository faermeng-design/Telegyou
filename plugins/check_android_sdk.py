"""Exercise the assembled SDK with exteraGram's Java stubs before Gradle."""
import importlib
import json
from pathlib import Path
import re
import subprocess
import sys
import tempfile
from types import SimpleNamespace
from zipfile import ZipFile

# The AAR exposes public callbacks even when the sources JAR says protected.
# Compile the Android-independent probe against the actual binary before Gradle.
with tempfile.TemporaryDirectory() as directory:
    aar = Path(sys.argv[1]) / "Tools/maven/com/exteragram/hook/hook-core/1.0.0/hook-core-1.0.0.aar"
    with ZipFile(aar) as archive:
        classes = archive.extract("classes.jar", directory)
    bridge = Path("plugins/java/TelegyouPython.java").read_text()
    probe = bridge[bridge.index("    public static String probeTarget"):bridge.index("    public static String engineInfo")]
    source_file = Path(directory, "TelegyouPython.java")
    source_file.write_text("public class TelegyouPython {\n" + probe + "}\n")
    subprocess.run(["javac", "-cp", classes, str(source_file)], check=True)


sys.path.insert(0, str(Path(sys.argv[1]) / 'plugins-pysdk/tests'))
import stubs
stubs.install("PIL", "requests", "yaml")
sys.path.remove(str(stubs.SRC))
app = Path("TMessagesProj_App/src/main")
sys.path.insert(0, str(app / "python"))
plugins = importlib.import_module("com.exteragram.messenger.plugins")
source = (app / "java/com/exteragram/messenger/plugins/PluginsConstants.kt").read_text()
constants = SimpleNamespace()
for name, body in re.findall(r"class (\w+) private constructor\(\) \{(.*?)\n    }", source, re.S):
    values = dict(re.findall(r'const val (\w+) = "(.*?)"', body))
    setattr(constants, name, SimpleNamespace(**values))
for key in ("START", "STOP", "PAUSE", "RESUME"):
    setattr(constants, "APP_" + key, key.lower())
plugins.PluginsConstants = constants

import telegyou_plugins as loader
import elyxcore
# Asset constructors use isinstance(..., java.io.File).
elyxcore.assets.File = type("File", (), {})
import ui.alert
import ui.bulletin

with tempfile.TemporaryDirectory() as directory:
    Path(directory, "demo.plugin").write_text("""
from base_plugin import BasePlugin, HookResult, HookStrategy, MenuItemData, MenuItemType
from ui.settings import Switch
class Test(BasePlugin):
    def on_plugin_load(self):
        self.add_hook("TL_test")
        self.add_menu_item(MenuItemData(MenuItemType.MESSAGE_CONTEXT_MENU, "Test",
            self.click, item_id="test", on_long_click=self.click))
    def click(self, ctx):
        self.message = ctx["message"]
    def pre_request_hook(self, *args):
        return HookResult(HookStrategy.CANCEL)
    def create_settings(self):
        return [Switch("flag", "Flag", True)]
""")
    result = json.loads(loader.load_all(directory))
    assert result[0]["enabled"] and not result[0]["error"], result
    assert json.loads(loader.settings_json("demo"))[0]["value"] is True
    pair = [object(), None]
    loader.dispatch_event("pre_request", "TL_test", 1, pair)
    assert pair[0] is None
    message = object()
    assert json.loads(loader.invoke_menu_item("demo", "test", {"message": message}, True))["ok"]
    assert loader._loaded["demo"][1].message is message
    loader._unload("demo")
    assert not json.loads(loader.get_menu_items("MESSAGE_CONTEXT_MENU"))

with tempfile.TemporaryDirectory() as tmp:
    for pid in ["first","second"]:
        root=Path(tmp,"ElyxPlugins",pid)
        (root/"assets").mkdir(parents=True)
        (root/"strings").mkdir()
        (root/"assets/file.json").write_text(json.dumps({"owner":pid}))
        (root/"strings/strings_en.json").write_text(json.dumps({"greeting":pid}))
        (root/"metainfo.json").write_text(json.dumps({"id":pid}))
        (root/"helper.py").write_text("from elyx import assets\nowner=assets.file.content_json()['owner']")
        (root/"main.py").write_text("""from base_plugin import BasePlugin, HookResult, HookStrategy
from elyx import get_environment, import_module
class Demo(BasePlugin):
    def on_plugin_load(self):
        self.add_hook("TL_test")
        self.add_on_send_message_hook()
        assert get_environment()["metainfo"]["id"] == self.id
        assert import_module("helper").owner == self.id
        assert import_module("helper").__extera_plugin_scope__ is self._lifecycle
        assert get_environment()["strings"].get_with_locale("greeting", locale="en") == self.id
    def pre_request_hook(self,n,a,x): return HookResult(HookStrategy.MODIFY,request=x+1)
    def post_request_hook(self,n,a,x,e): return HookResult(HookStrategy.MODIFY,response=x+2)
    def on_update_hook(self,n,a,x): return HookResult(HookStrategy.MODIFY,update=x+3)
    def on_updates_hook(self,n,a,x): return HookResult(HookStrategy.MODIFY,updates=x+4)
    def on_send_message_hook(self,a,x): return HookResult(HookStrategy.MODIFY,params=x+5)
""")
    results=json.loads(loader.load_all(tmp))
    assert len(results)==2 and all(r["enabled"] for r in results),results
    for idx,kind in enumerate(("pre_request","post_request","on_update","on_updates","send_message"),1):
        pair=[0,None]
        loader.dispatch_event(kind,"TL_test",0,pair)
        assert pair[0]==idx*2,(kind,pair)
    for pid in ["first","second"]:loader._unload(pid)

# The real SDK constructs the callback and owns the handle. Only Android/ART is mocked.
from unittest.mock import Mock, patch
import base_plugin

with tempfile.TemporaryDirectory() as directory:
    example = Path("plugins/examples/typing_pulse.plugin")
    Path(directory, example.name).write_bytes(example.read_bytes())
    handle = Mock()
    bridge = Mock()
    bridge.hookAllMethods.return_value.toArray.return_value = [handle]
    with patch.object(base_plugin, "XposedBridge", bridge), \
            patch.object(base_plugin, "PyMethodHook", side_effect=lambda pid, hook, *args: hook):
        info, = json.loads(loader.load_all(directory))
        assert info["enabled"], info
        _, name, callback = bridge.hookAllMethods.call_args.args
        assert name == "onTextChanged"
        assert json.loads(loader.plugin_status(info["id"]))["native"] == 1
        field = Mock()
        field.getResources.return_value.getDisplayMetrics.return_value.density = 2
        fragment = Mock()
        fragment.getChatActivityEnterView.return_value.getEditField.return_value = field
        field.equals.side_effect = lambda other: other is field
        module = loader._loaded[info["id"]][0]
        module.get_last_fragment = lambda: fragment
        callback.after_hooked_method(SimpleNamespace(thisObject=field))
        field.startAnimation.assert_called_once()
        loader.set_setting(info["id"], "pulse", "false")
        callback.after_hooked_method(SimpleNamespace(thisObject=field))
        field.startAnimation.assert_called_once()
        loader._unload(info["id"])
        handle.unhook.assert_called_once()

# Retry a failed initialization, then share the successful runtime across hooks.
runtime = Mock()
runtime.initialize.side_effect = [False, True]
with patch.object(importlib.import_module("com.exteragram.hook"), "ExteraHook", runtime), \
        patch.object(base_plugin, "_hook_ready", False):
    try:
        base_plugin._ensure_hook_runtime()
    except base_plugin.PluginError:
        pass
    else:
        raise AssertionError("hook initialization failure was ignored")
    base_plugin._ensure_hook_runtime()
    base_plugin._ensure_hook_runtime()
    assert runtime.initialize.call_count == 2
