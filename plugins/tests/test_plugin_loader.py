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


if __name__ == "__main__":
    unittest.main()
