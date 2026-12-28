import json
from pathlib import Path
import re
import subprocess
import tempfile
import unittest

MOD = Path(__file__).resolve().parents[1]


class ProfileEditorTest(unittest.TestCase):
    def test_placement_round_trip(self):
        editor = (MOD / 'java/TelegyouProfileEditor.java').read_text()
        function = editor[editor.index('    static int relative('):editor.index('    @Override public boolean onTouchEvent')]
        with tempfile.TemporaryDirectory() as folder:
            source = Path(folder, 'Coordinates.java')
            source.write_text('class Coordinates {\n' + function + """
                public static void main(String[] args) {
                    assert relative(0,0)==500;
                    for (int space : new int[]{1,72,152,280,360,1080,2160}) {
                        assert relative(-10,space)==0;
                        assert relative(space+10,space)==1000;
                        assert relative(space*.5f,space)==500;
                        for (int pos=0;pos<=1000;pos++) {
                            float offset=space*pos/1000f;
                            assert relative(offset,space)==pos;
                        }
                    }
                }
            }
            """)
            subprocess.run(['javac',str(source)],check=True)
            subprocess.run(['java','-ea','-cp',folder,'Coordinates'],check=True)

    def test_translations(self):
        dictionary = json.loads((MOD / 'i18n.json').read_text())
        for name in ('ProfileEditor','Nick','NickInventory','Placement'):
            code = (MOD / 'java' / ('Telegyou'+name+'.java')).read_text()
            for key in re.findall(r'"([^"\n]*[А-Яа-яЁё][^"\n]*)"',code):
                with self.subTest(name=name, key=key):
                    self.assertTrue(all(dictionary[key]))

    def test_confirmation_and_draft(self):
        editor = (MOD / 'java/TelegyouProfileEditor.java').read_text()
        self.assertIn('new JSONArray(original)',editor)
        self.assertIn('confirm(true)',editor)
        self.assertIn('confirm(false)',editor)
        self.assertEqual(editor.count('persist();'),1)
        confirm = editor.split('void confirm(boolean save)')[1].split('private void persist()')[0]
        self.assertIn('else persist();',confirm.split('.setPositiveButton(')[1])
        self.assertNotIn('"layout"',editor.split('private void persist()')[0])
