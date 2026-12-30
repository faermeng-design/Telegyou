import json
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "python"))
import telegyou_plugins as loader
import client_utils
import plugin_settings


class ExtendedSDK(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.folder = Path(tmp.name)
        self.addCleanup(loader.load_all, tmp.name, '["*"]')

    def load(self):
        return json.loads(loader.load_all(str(self.folder)))

    def test_bundles_keep_assets_settings_and_relative_imports_separate(self):
        for name in ('one', 'two'):
            root = self.folder / 'ElyxPlugins' / name / 'wrapper'
            (root / 'res').mkdir(parents=True)
            (root / 'strings').mkdir()
            (root / 'refmap.json').write_text('{"main":"entry.py","assets":"res"}')
            (root / 'metainfo.json').write_text(json.dumps({'id': name}))
            (root / 'res' / 'test.json').write_text(json.dumps({'id': name}))
            (root / 'strings' / 'en.json').write_text('{"title":"Hi {0}"}')
            (root / 'helper.py').write_text("""from elyx import metainfo
name = metainfo['id']
def late():
    from .nested import identity
    return identity()
""")
            (root / 'nested').mkdir()
            (root / 'nested' / '__init__.py').write_text("""def identity():
    import elyx
    return elyx.assets.test.content_json()['id']
""")
            (root / 'entry.py').write_text('''from base_plugin import BasePlugin
from .helper import name, late
class Plugin(BasePlugin):
    def on_plugin_load(self):
        from elyx import settings
        settings["count"] = settings("count", 0) + 1

    def identify(self):
        from elyx import assets, strings, get_environment, import_module
        assert get_environment()["assets"] is assets
        assert import_module("helper").name == name
        return name, late(), strings("title",name,locale="fr")
''')
        for count in [1, 2]:
            result = self.load()
            self.assertEqual([r["error"] for r in result], ["", ""])
            for name in ('one', 'two'):
                module, inst = loader._loaded[name]
                self.assertEqual(inst.identify(), (name, name, 'Hi ' + name))
                self.assertEqual(inst.get_setting('count'), count)
                with self.assertRaises((RuntimeError, ValueError)):
                    module.elyx.assets.read("../entry.py")

        self.assertNotIn("elyx", sys.modules)
        loader._unload("one")
        self.assertNotIn(loader._module_name("one") + ".nested", sys.modules)
        self.assertEqual(loader._loaded["two"][1].identify()[1], "two")

    def test_annotated_metadata_is_literal_only(self):
        path = self.folder / "typed.py"
        path.write_text('__id__: str = "typed_id"\n__version__: str = unknown()')
        self.assertTrue(loader._looks_like_plugin(path))
        self.assertEqual(loader._read_meta(path), {"id": "typed_id"})

    def test_lifecycle_and_settings(self):
        (self.folder / 'demo.plugin').write_text('''from base_plugin import BasePlugin
class Demo(BasePlugin):
    def on_plugin_load(self):
        self.events = []
        self.register_cleanup(lambda: self.events.append("cleanup"))
    def on_app_event(self, event):
        self.events.append(event.name)
    def on_plugin_unload(self):
        self.events.append(self.stop_event.is_set())
''')
        self.load()
        _, inst = loader._loaded["demo"]
        for e in ("RESUME", "RESUME", "PAUSE"):
            loader.dispatch_app_event(e)
        inst.import_settings({"value":[42]})
        inst.export_settings()["value"].clear()
        with self.assertRaises(TypeError):
            inst.set_setting("invalid", object())
        self.assertEqual(plugin_settings.get_all_settings("demo"), {"value":[42]})
        self.load()
        self.assertEqual(inst.events, ["START","RESUME","PAUSE","STOP",True,"cleanup"])
        self.assertEqual(loader._loaded["demo"][1].get_setting("value"), [42])

    def test_hook_account_and_deferred_send(self):
        (self.folder / 'client.plugin').write_text('''from base_plugin import BasePlugin
class Demo(BasePlugin):
    def on_send_message_hook(self, account, params):
        self.bound = self.client()
        self.bound.send_message(object())
''')
        self.load()
        tasks = []
        with patch.object(client_utils.android_utils, 'run_on_ui_thread', tasks.append), \
                patch.object(client_utils, 'get_send_messages_helper') as helper:
            loader.dispatch_send_message(2)
            self.assertIsNone(client_utils.get_hook_account())
            with client_utils.account_scope(1):
                tasks.pop()()
            helper.assert_called_once_with(2)

    def test_failed_start_does_not_disable_other_plugins(self):
        (self.folder / 'a.plugin').write_text('from base_plugin import BasePlugin\nclass A(BasePlugin):\n    def on_plugin_load(self): raise SystemExit(3)')
        (self.folder / 'b.plugin').write_text('from base_plugin import BasePlugin\nclass B(BasePlugin): pass')
        a, b = self.load()
        self.assertIn("SystemExit", a["error"])
        self.assertNotIn("a", plugin_settings._instances)
        self.assertTrue(b["enabled"])
