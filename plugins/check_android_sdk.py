"""Exercise the assembled SDK with exteraGram's Java stubs before Gradle."""
import importlib
import json
from pathlib import Path
import re
import sys
import tempfile
from types import SimpleNamespace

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
