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
