from pathlib import Path
import subprocess
import tempfile
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
UI = Path('TMessagesProj/src/main/java/org/telegram/ui')


class DesignInstall(unittest.TestCase):
    def test_profile_and_icons(self):
        with tempfile.TemporaryDirectory() as folder:
            work = Path(folder)
            (work/'mod').symlink_to(ROOT/'mod',target_is_directory=True)
            ui = work/UI
            ui.mkdir(parents=True)
            (ui.parent/'messenger').mkdir()
            profile = ui/'ProfileActivity.java'
            profile.write_text((ROOT/UI/profile.name).read_text())
            subprocess.run(['bash','mod/059-holiday-garland.sh'],cwd=work,check=True,capture_output=True)
            self.assertIn('TelegyouGarland.strip(actionBar',profile.read_text())
            resources = work/'TMessagesProj/src/main/res/drawable'
            for name in ['add','delete','pin','palette','done']:
                vec = ET.parse(resources/f'tgy_light_{name}.xml')
                self.assertTrue(vec.find('path').get('{http://schemas.android.com/apk/res/android}pathData'))
            patch = (ROOT/'mod/089-streak-overhaul.sh').read_text()
            profile_part = patch.split("<<'PY'")[1].split('# Conversation header')[0]
            subprocess.run(['python3','-c',profile_part],cwd=work,check=True,capture_output=True)
            self.assertEqual(profile.read_text().count('myProfile || userId == getUserConfig().getClientUserId() ? newString :'),2)
