import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / 'python'))
import telegyou_plugins as engine


class ManagerSettings(unittest.TestCase):
    def test_nested_pages_and_constructor_settings(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.addCleanup(engine.load_all, tmp.name, '["*"]')
        root = Path(tmp.name) / 'ElyxPlugins' / 'manager'
        (root / 'src').mkdir(parents=True)
        (root / 'locales').mkdir()
        (root / 'locales/strings_en.json').write_text('{"description":"Manager","general":"General"}')
        (root / 'refmap.json').write_text('{"main":"src/main.py","strings":"locales"}')
        (root / 'metainfo.json').write_text('{"id":"manager","description":"{description}","icon":"pack/5"}')
        (root / 'src/main.py').write_text('''from base_plugin import BasePlugin
from ui.settings import Text, Switch
from elyx import strings

class Manager(BasePlugin):
    def __init__(self):
        super().__init__()
        self.initial = self.get_setting('show', False)
        self.events = []

    def show_plugin_info_and_install(self, plugin_id):
        self.events.append(plugin_id)

    def create_settings(self):
        return [Text(strings.get('general'), create_sub_fragment=self.general)]

    def general(self):
        return [Text("Details", create_sub_fragment=lambda: [
            Switch("show", "Show", on_change=self.events.append),
            Text("Open", on_click=lambda _: self.events.append("open"))
        ])]
''')
        info, = json.loads(engine.load_all(tmp.name))
        self.assertEqual(info['error'], '')
        self.assertEqual(info['icon'], 'pack/5')
        self.assertEqual(info['description'], 'Manager')
        top, = json.loads(engine.settings_json('manager'))
        self.assertEqual(top['text'], 'General')
        self.assertTrue(top['nested'])
        self.assertEqual(json.loads(engine.settings_json('manager', '0.42')), [])
        self.assertEqual(json.loads(engine.settings_json('manager', '-1')), [])
        engine.set_setting('manager', 'show', 'true', '0.0')
        engine.click_setting('manager', 1, '0.0')
        self.assertEqual(engine._loaded['manager'][1].events, [True, 'open'])
        self.assertFalse(engine.open_catalog_item("unknown", "example"))
        self.assertTrue(engine.open_catalog_item("manager", "example"))
        self.assertEqual(engine._loaded["manager"][1].events[-1], "example")
        engine.load_all(tmp.name)
        self.assertTrue(engine._loaded['manager'][1].initial)
        self.assertTrue(json.loads(engine.settings_json('manager', '0.0'))[0]['value'])

    def test_document_dispatch_keeps_account_and_reply(self):
        import client_utils
        from unittest.mock import patch
        queue = []
        reply = object()
        with patch.object(client_utils, '_cls') as cls, \
                patch.object(client_utils, 'get_account_instance', side_effect=lambda account: account), \
                patch.object(client_utils, 'run_on_ui_thread', queue.append):
            with client_utils.account_scope(2):
                client_utils.send_document(101, __file__, 'example', replyToMsg=reply)
            with client_utils.account_scope(1):
                queue.pop()()
            args = cls.return_value.prepareSendingDocument.call_args.args
            self.assertEqual((args[0], args[4], args[6], args[7]), (2, 'example', 101, reply))
            self.assertEqual(len(args), 17)

    def test_manager_buttons_and_view_callbacks(self):
        with tempfile.TemporaryDirectory() as tmp:
            self.addCleanup(engine.load_all, tmp, '["*"]')
            Path(tmp, ".temp_staged.plugin").write_text("raise RuntimeError()")
            Path(tmp, "manager.plugin").write_text("""
from base_plugin import BasePlugin
from ui.settings import Text, Switch
class Manager(BasePlugin):
    def on_plugin_load(self):
        self.actions = []
    def open_install_dialog(self):
        self.actions.append("install")
    def open_update_dialog(self):
        self.actions.append("update")
    def create_settings(self):
        return [Text("Action", on_click=self.actions.append),
                Switch("show_add_button", "Add", True, on_long_click=self.actions.append)]
""")
            info, = json.loads(engine.load_all(tmp))
            self.assertTrue(info['enabled'], info)
            status = json.loads(engine.plugin_status("manager"))
            self.assertTrue(status['catalog'] and status['updates'])
            engine.manager_action("manager", "catalog")
            engine.manager_action("manager", "updates")
            view = object()
            engine.click_setting("manager", 0, "", view)
            engine.click_setting("manager", 1, "", view, True)
            engine.set_setting("manager", "show_add_button", "false")
            self.assertFalse(json.loads(engine.plugin_status("manager"))["catalog"])
            engine.manager_action("manager", "catalog")
            self.assertEqual(engine._loaded["manager"][1].actions, ["install", "update", view, view])

    def test_failed_settings_are_visible(self):
        with tempfile.TemporaryDirectory() as tmp:
            self.addCleanup(engine.load_all, tmp, '["*"]')
            Path(tmp, "broken.plugin").write_text("""
from base_plugin import BasePlugin
class Broken(BasePlugin):
    def create_settings(self):
        raise ValueError("no view")
""")
            engine.load_all(tmp)
            warning, = json.loads(engine.settings_json("broken"))
            self.assertIn('no view', warning["text"])
            self.assertTrue(warning["red"])
