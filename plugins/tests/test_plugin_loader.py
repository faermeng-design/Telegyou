import json
import os
import sys
import tempfile
import unittest
import py_compile
from unittest.mock import patch
from types import SimpleNamespace
from pathlib import Path

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "python"))
if ROOT not in sys.path:
    sys.path.insert(0, ROOT)

import telegyou_plugins


class PluginLoaderTest(unittest.TestCase):
    def tearDown(self):
        for pid in list(telegyou_plugins._loaded):
            telegyou_plugins._unload(pid)

    def test_settings_sdk_exports_custom_and_common_types(self):
        from ui.settings import CheckBox, Custom, Divider, EditText, Header, Input, Selector, Switch, Text
        self.assertTrue(Custom(view=object()))
        self.assertFalse(Switch("enabled", "Enabled").default)
        self.assertEqual("input", EditText("text", "Text").type)
        self.assertTrue(all((CheckBox, Divider, Header, Input, Selector, Text)))

    def test_load_success_and_settings_metadata(self):
        with tempfile.TemporaryDirectory() as folder:
            path = os.path.join(folder, "sample.plugin")
            with open(path, "w", encoding="utf-8") as f:
                f.write('''__id__ = "sample.id"
__name__ = "Sample"
from base_plugin import BasePlugin
from ui.settings import Switch, Custom
class Plugin(BasePlugin):
    def create_settings(self):
        return [Switch("enabled", "Enabled"), Custom(view=object())]
''')
            result = json.loads(telegyou_plugins.load_all(folder))
            self.assertEqual(1, len(result))
            self.assertTrue(result[0]["enabled"], result[0]["error"])
            settings = json.loads(telegyou_plugins.settings_json("sample.id"))
            self.assertEqual(["switch", "custom"], [x["type"] for x in settings])
            self.assertFalse(settings[1]["supported"])

    def test_sibling_imports_are_available_and_cleaned_on_reload(self):
        with tempfile.TemporaryDirectory() as folder:
            with open(os.path.join(folder, "plugin_fixture_helper.py"), "w", encoding="utf-8") as f:
                f.write("VALUE = 42\n")
            with open(os.path.join(folder, "fixture.plugin"), "w", encoding="utf-8") as f:
                f.write('''__id__ = "fixture"
import plugin_fixture_helper
from base_plugin import BasePlugin
class Plugin(BasePlugin):
    def on_plugin_load(self):
        assert plugin_fixture_helper.VALUE == 42
''')
            result = json.loads(telegyou_plugins.load_all(folder))
            self.assertTrue(result[0]["enabled"], result[0]["error"])
            self.assertIn("plugin_fixture_helper", sys.modules)
            telegyou_plugins.load_all(folder, '["fixture"]')
            self.assertNotIn("plugin_fixture_helper", sys.modules)

    def test_hooks_and_menu_items_dispatch_and_cleanup(self):
        with tempfile.TemporaryDirectory() as folder:
            path = os.path.join(folder, "hooks.plugin")
            with open(path, "w", encoding="utf-8") as f:
                f.write('''__id__ = "hooks.id"
__name__ = "Hooks"
from base_plugin import BasePlugin, HookResult, HookStrategy, MenuItemData, MenuItemType

INVOKED = []

class Plugin(BasePlugin):
    def on_plugin_load(self):
        self.add_hook("messages.", match_substring=True, priority=5)
        self.add_on_send_message_hook(priority=10)
        self.add_menu_item(MenuItemData(
            menu_type=MenuItemType.MESSAGE_CONTEXT_MENU,
            text="Plugin Action",
            on_click=lambda ctx: INVOKED.append(ctx.get("message_id")),
            item_id="act1",
        ))

    def pre_request_hook(self, request_name, account, request):
        if request_name == "messages.cancelMe":
            return HookResult(strategy=HookStrategy.CANCEL)
        return HookResult()

    def on_send_message_hook(self, account, params):
        if getattr(params, "message", "") == "/block":
            return HookResult(strategy=HookStrategy.CANCEL)
        if getattr(params, "message", "") == "hi":
            params.message = "hello!"
            return HookResult(strategy=HookStrategy.MODIFY, params=params)
        return HookResult()
''')
            result = json.loads(telegyou_plugins.load_all(folder))
            self.assertTrue(result[0]["enabled"], result[0]["error"])

            # Test send_message MODIFY
            res_mod = json.loads(telegyou_plugins.dispatch_send_message(0, json.dumps({"message": "hi"})))
            self.assertFalse(res_mod["cancel"])
            self.assertTrue(res_mod["modify"])
            self.assertEqual("hello!", res_mod["params"]["message"])

            # Test send_message CANCEL
            res_cancel = json.loads(telegyou_plugins.dispatch_send_message(0, json.dumps({"message": "/block"})))
            self.assertTrue(res_cancel["cancel"])

            # Test pre_request hook substring match
            req_res = json.loads(telegyou_plugins.dispatch_hook("pre_request", "messages.cancelMe", 0, "{}"))
            self.assertTrue(req_res["cancel"])

            # Test menu items registration & invocation
            items = json.loads(telegyou_plugins.get_menu_items("MESSAGE_CONTEXT_MENU"))
            self.assertEqual(1, len(items))
            self.assertEqual("Plugin Action", items[0]["text"])
            inv = json.loads(telegyou_plugins.invoke_menu_item("hooks.id", "act1", json.dumps({"message_id": 123})))
            self.assertTrue(inv["ok"])
            self.assertEqual([123], telegyou_plugins._loaded["hooks.id"][0].INVOKED)

            # Test cleanup on unload
            telegyou_plugins._unload("hooks.id")
            self.assertEqual([], json.loads(telegyou_plugins.get_menu_items("MESSAGE_CONTEXT_MENU")))


    def test_sdk_package_imports(self):
        classes = {"com.exteragram.messenger.plugins.PluginsController": object(),
                   "com.exteragram.messenger.plugins.PluginsConstants": object(),
                   "com.exteragram.messenger.plugins.Plugin": object()}
        with patch.dict(sys.modules, {"java": SimpleNamespace(jclass=classes.__getitem__)}):
            import com.exteragram.messenger.plugins as sdk
            from com.exteragram.messenger.plugins import PluginsController, Plugin
            self.assertIs(PluginsController, sdk.PluginsController)
            self.assertIs(Plugin, classes["com.exteragram.messenger.plugins.Plugin"])

    def test_missing_java_import_shows_class_even_without_source(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder, "ElyxPlugins", "bundle", "nested")
            root.mkdir(parents=True)
            source = root / "main.py"
            source.write_text("from com.example.missing import MissingClass\n", encoding="utf-8")
            py_compile.compile(str(source), str(root / "main.pyc"), doraise=True)
            source.unlink()
            Path(folder, "direct.plugin").write_text(
                "from org.example.missing import AnotherClass\n", encoding="utf-8")
            result = json.loads(telegyou_plugins.load_all(folder))
            self.assertEqual(2, len(result))
            self.assertFalse(any(item["enabled"] for item in result))
            self.assertIn("from org.example.missing import AnotherClass", result[0]["error"])
            self.assertIn("from com.example.missing import MissingClass", result[1]["error"])
            self.assertEqual("ElyxPlugins/bundle/nested/main.pyc", result[1]["entry"])

    def test_duplicate_ids_are_reported(self):
        with tempfile.TemporaryDirectory() as folder:
            for filename in ("one.plugin", "two.plugin"):
                with open(os.path.join(folder, filename), "w", encoding="utf-8") as f:
                    f.write('''__id__ = "same"
from base_plugin import BasePlugin
class Plugin(BasePlugin): pass
''')
            result = json.loads(telegyou_plugins.load_all(folder))
            self.assertEqual(2, len(result))
            self.assertEqual(1, sum(bool(x["error"]) for x in result))
            self.assertIn("duplicate plugin id", " ".join(x["error"] for x in result))

    def test_import_error_is_reported_without_enabled_state(self):
        with tempfile.TemporaryDirectory() as folder:
            path = os.path.join(folder, "broken.py")
            with open(path, "w", encoding="utf-8") as f:
                f.write('''from base_plugin import BasePlugin
import module_that_does_not_exist
class Plugin(BasePlugin): pass
''')
            result = json.loads(telegyou_plugins.load_all(folder))
            self.assertFalse(result[0]["enabled"])
            self.assertIn("ModuleNotFoundError", result[0]["error"])


    def test_app_event_normalizes_constants_and_isolates_failures(self):
        with tempfile.TemporaryDirectory() as folder:
            with open(os.path.join(folder, "bad.plugin"), "w", encoding="utf-8") as f:
                f.write('''__id__ = "bad.event"
from base_plugin import BasePlugin
class Plugin(BasePlugin):
    def on_app_event(self, event):
        raise RuntimeError("boom")
''')
            with open(os.path.join(folder, "good.plugin"), "w", encoding="utf-8") as f:
                f.write('''__id__ = "good.event"
from base_plugin import BasePlugin
EVENTS = []
class Plugin(BasePlugin):
    def on_app_event(self, event):
        EVENTS.append(event.name)
''')
            result = json.loads(telegyou_plugins.load_all(folder))
            self.assertTrue(all(x["enabled"] for x in result), result)
            telegyou_plugins.app_event("app_pause")    # PluginsConstants.APP_PAUSE
            telegyou_plugins.app_event("APP_RESUME")   # enum-style name
            telegyou_plugins.app_event("not_an_event") # unknown: logged, not raised
            good = telegyou_plugins._loaded["good.event"][0]
            self.assertEqual(["START", "PAUSE", "RESUME"], good.EVENTS)

    def test_nested_settings_navigation_alias_and_long_click(self):
        with tempfile.TemporaryDirectory() as folder:
            path = os.path.join(folder, "nested.plugin")
            with open(path, "w", encoding="utf-8") as f:
                f.write('''__id__ = "nested.id"
from base_plugin import BasePlugin
from ui.settings import Switch, Text
CLICKS, LONGS = [], []
class Plugin(BasePlugin):
    def create_settings(self):
        return [
            Text("Action", on_click=lambda: CLICKS.append(1)),
            Switch("root", "Root", on_long_click=lambda: LONGS.append(1)),
            Text("Child screen", link_alias="child_alias",
                 create_sub_fragment=lambda: [
                     Switch("child", "Child"),
                     Text("Deep screen", link_alias="deep_alias",
                          create_sub_fragment=lambda: [Switch("deep", "Deep")]),
                 ]),
        ]
''')
            result = json.loads(telegyou_plugins.load_all(folder))
            self.assertTrue(result[0]["enabled"], result[0]["error"])
            root = json.loads(telegyou_plugins.settings_json("nested.id"))
            self.assertTrue(root[2].get("nested"))
            self.assertEqual("child_alias", root[2].get("link_alias"))
            child = json.loads(telegyou_plugins.settings_json("nested.id", "2"))
            self.assertEqual("child", child[0]["key"])
            deep = json.loads(telegyou_plugins.settings_json("nested.id", "2.1"))
            self.assertEqual("deep", deep[0]["key"])
            self.assertEqual([], json.loads(telegyou_plugins.settings_json("nested.id", "9")))

            loc = json.loads(telegyou_plugins.settings_path_for_alias("nested.id", "child_alias"))
            self.assertTrue(loc["found"])
            self.assertEqual("2", loc["path"])
            self.assertFalse(json.loads(telegyou_plugins.settings_path_for_alias("nested.id", "nope"))["found"])
            self.assertFalse(json.loads(telegyou_plugins.settings_path_for_alias("nested.id", "deep_alias"))["found"])

            telegyou_plugins.set_setting("nested.id", "child", "true", "2")
            inst = telegyou_plugins._loaded["nested.id"][1]
            self.assertIs(True, inst.get_setting("child"))

            telegyou_plugins.click_setting("nested.id", 0)
            telegyou_plugins.click_setting("nested.id", 1, "", True)
            telegyou_plugins.click_setting("nested.id", 1, "", False)  # Switch has no on_click
            mod = telegyou_plugins._loaded["nested.id"][0]
            self.assertEqual([1], mod.CLICKS)
            self.assertEqual([1], mod.LONGS)

    def test_setting_callback_typeerror_is_not_retried(self):
        with tempfile.TemporaryDirectory() as folder:
            path = os.path.join(folder, "cb.plugin")
            with open(path, "w", encoding="utf-8") as f:
                f.write('''__id__ = "cb.id"
from base_plugin import BasePlugin
from ui.settings import Text
CALLS = []
def broken(ctx):
    CALLS.append(1)
    raise TypeError("inside callback")
class Plugin(BasePlugin):
    def create_settings(self):
        return [Text("Go", on_click=broken)]
''')
            result = json.loads(telegyou_plugins.load_all(folder))
            self.assertTrue(result[0]["enabled"], result[0]["error"])
            telegyou_plugins.click_setting("cb.id", 0)
            mod = telegyou_plugins._loaded["cb.id"][0]
            self.assertEqual(1, len(mod.CALLS))

    def test_sdk_setting_storage_roundtrip_and_persistence(self):
        import plugin_settings
        with tempfile.TemporaryDirectory() as folder:
            path = os.path.join(folder, "store.plugin")
            with open(path, "w", encoding="utf-8") as f:
                f.write('''__id__ = "store.id"
from base_plugin import BasePlugin
from ui.settings import Switch
class Plugin(BasePlugin):
    def create_settings(self):
        return [Switch("flag", "Flag")]
''')
            result = json.loads(telegyou_plugins.load_all(folder))
            self.assertTrue(result[0]["enabled"], result[0]["error"])

            # UI-style write -> SDK read
            telegyou_plugins.set_setting("store.id", "flag", "true")
            self.assertEqual("true", telegyou_plugins.get_setting_json("store.id", "flag", "null"))
            # SDK write -> live instance sees it without reload
            plugin_settings.set_setting("store.id", "count", 42)
            inst = telegyou_plugins._loaded["store.id"][1]
            self.assertEqual(42, inst.get_setting("count"))
            self.assertEqual(42, json.loads(telegyou_plugins.get_setting_json("store.id", "count", "0")))
            self.assertEqual(7, json.loads(telegyou_plugins.get_setting_json("store.id", "missing", "7")))
            prefs = json.loads(telegyou_plugins.all_settings_json("store.id"))
            self.assertEqual({"flag": True, "count": 42}, prefs)

            # Values survive a full reload
            result = json.loads(telegyou_plugins.load_all(folder))
            inst = telegyou_plugins._loaded["store.id"][1]
            self.assertEqual(42, inst.get_setting("count"))

            # A hostile id cannot escape the settings directory
            plugin_settings.set_setting("evil/../x", "k", "v")
            files = os.listdir(os.path.join(folder, "settings"))
            self.assertTrue(any(name.startswith("encoded-") for name in files), files)
            self.assertFalse(os.path.exists(os.path.join(folder, "settings", "evil")))

    def test_system_exit_is_isolated(self):
        with tempfile.TemporaryDirectory() as folder:
            with open(os.path.join(folder, "exit.plugin"), "w", encoding="utf-8") as f:
                f.write('''__id__ = "exit.id"
import sys
from base_plugin import BasePlugin
sys.exit(7)
class Plugin(BasePlugin): pass
''')
            with open(os.path.join(folder, "fine.plugin"), "w", encoding="utf-8") as f:
                f.write('''__id__ = "fine.id"
from base_plugin import BasePlugin
class Plugin(BasePlugin): pass
''')
            result = {x["id"]: x for x in json.loads(telegyou_plugins.load_all(folder))}
            self.assertFalse(result["exit.id"]["enabled"])
            self.assertIn("SystemExit", result["exit.id"]["error"])
            self.assertTrue(result["fine.id"]["enabled"], result["fine.id"]["error"])

    def test_cleanup_plugin_clears_menu_but_keeps_instance(self):
        with tempfile.TemporaryDirectory() as folder:
            path = os.path.join(folder, "menu.plugin")
            with open(path, "w", encoding="utf-8") as f:
                f.write('''__id__ = "menu.id"
from base_plugin import BasePlugin, MenuItemData, MenuItemType
class Plugin(BasePlugin):
    def on_plugin_load(self):
        self.add_menu_item(MenuItemData(
            menu_type=MenuItemType.MESSAGE_CONTEXT_MENU,
            text="Action", on_click=lambda ctx: None, item_id="m1"))
''')
            result = json.loads(telegyou_plugins.load_all(folder))
            self.assertTrue(result[0]["enabled"], result[0]["error"])
            self.assertEqual(1, len(json.loads(telegyou_plugins.get_menu_items("MESSAGE_CONTEXT_MENU"))))
            telegyou_plugins.cleanup_plugin("menu.id")
            self.assertEqual([], json.loads(telegyou_plugins.get_menu_items("MESSAGE_CONTEXT_MENU")))
            self.assertIn("menu.id", telegyou_plugins._loaded)

    def test_elyx_plugins_isolate_helpers_and_assets(self):
        with tempfile.TemporaryDirectory() as folder:
            for name, marker in (("alpha", "alpha-data"), ("beta", "beta-data")):
                root = Path(folder, "ElyxPlugins", name)
                (root / "assets").mkdir(parents=True)
                (root / "refmap.yaml").write_text("main: main.py\n", encoding="utf-8")
                (root / "assets" / "data.txt").write_text(marker, encoding="utf-8")
                (root / "helper.py").write_text(
                    "def read_asset():\n"
                    "    import elyx\n"
                    "    return elyx.assets.read('data.txt')\n", encoding="utf-8")
                (root / "main.py").write_text(
                    "__id__ = %r\n" % name +
                    "from base_plugin import BasePlugin\n"
                    "from helper import read_asset\n"
                    "class Plugin(BasePlugin):\n"
                    "    def asset(self):\n"
                    "        return read_asset()\n"
                    "    def direct(self):\n"
                    "        import elyx\n"
                    "        return elyx.assets.read('data.txt')\n", encoding="utf-8")
            result = json.loads(telegyou_plugins.load_all(folder))
            by_id = {x["id"]: x for x in result}
            self.assertTrue(by_id["alpha"]["enabled"], by_id["alpha"]["error"])
            self.assertTrue(by_id["beta"]["enabled"], by_id["beta"]["error"])
            alpha = telegyou_plugins._loaded["alpha"][1]
            beta = telegyou_plugins._loaded["beta"][1]
            self.assertEqual(b"alpha-data", alpha.asset())
            self.assertEqual(b"beta-data", beta.asset())
            self.assertEqual(b"alpha-data", alpha.direct())
            self.assertEqual(b"beta-data", beta.direct())
            # Unloading alpha must not remove beta's same-named helper.
            telegyou_plugins._unload("alpha")
            self.assertEqual(b"beta-data", beta.asset())
            # Last bundle gone -> the resolver leaves sys.modules clean.
            telegyou_plugins._unload("beta")
            self.assertNotIn("elyx", sys.modules)

    def test_models_subpackage_imports(self):
        names = ["SettingItem", "SwitchSetting", "InputSetting", "SelectorSetting",
                 "TextSetting", "HeaderSetting", "DividerSetting", "EditTextSetting",
                 "CustomSetting"]
        classes = {"com.exteragram.messenger.plugins.models." + n: object() for n in names}
        for cls in ("PluginsController", "Plugin", "PluginsConstants"):
            classes["com.exteragram.messenger.plugins." + cls] = object()
        with patch.dict(sys.modules, {"java": SimpleNamespace(jclass=classes.__getitem__)}):
            for mod in list(sys.modules):
                if mod.startswith("com.exteragram"):
                    sys.modules.pop(mod, None)
            from com.exteragram.messenger.plugins.models import SwitchSetting, SettingItem
            self.assertIs(SwitchSetting, classes["com.exteragram.messenger.plugins.models.SwitchSetting"])
            self.assertIs(SettingItem, classes["com.exteragram.messenger.plugins.models.SettingItem"])
            import com.exteragram.messenger.plugins as sdk
            self.assertTrue(hasattr(sdk, "__path__"))


if __name__ == "__main__":
    unittest.main()
