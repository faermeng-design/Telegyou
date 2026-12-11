import json
import os
import sys
import tempfile
import unittest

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

    def test_unsupported_hook_fails_loudly(self):
        from base_plugin import BasePlugin, UnsupportedPluginFeature
        with self.assertRaises(UnsupportedPluginFeature):
            BasePlugin().add_hook("messages.send")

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

    def test_legacy_plugin_system_exit_is_isolated(self):
        with tempfile.TemporaryDirectory() as folder:
            path = os.path.join(folder, "legacy.plugin")
            with open(path, "w", encoding="utf-8") as f:
                f.write('raise SystemExit("old plugin startup")\n')
            result = json.loads(telegyou_plugins.load_all(folder))
            self.assertFalse(result[0]["enabled"])
            self.assertIn("SystemExit", result[0]["error"])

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
