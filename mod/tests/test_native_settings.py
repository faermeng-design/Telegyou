import tempfile
import unittest
from pathlib import Path
from xml.etree import ElementTree

from mod.expressive import native_settings as patch


class NativeSettings(unittest.TestCase):
    def test_settings_and_media(self):
        for file, transform in [('SettingsActivity.java', patch.settings),
                                ('Components/FragmentContextView.java', patch.bars)]:
            path = patch.ui / file
            if not path.exists():
                self.skipTest('Requires Telegram UI sources')
            src = path.read_text()
            if file == 'SettingsActivity.java' and 'telegyouQuickGrid' not in src:
                if 'SettingCell.Factory.of(7777,' not in src:
                    i = src.index('        items.add(SettingCell.Factory.of(1,')
                    src = src[:i] + '        items.add(SettingCell.Factory.of(7777,0,0,0,"Telegyou"));\n' + src[i:]
                if 'TelegyouExpressive.drawSettingRow' not in src:
                    src += '\n// org.telegram.messenger.TelegyouExpressive.drawSettingRow(canvas, this);'
            transformed = transform(src)
            self.assertEqual(transformed, transform(transformed))
            self.assertIn(patch.enabled, transformed)
            if transform == patch.settings:
                root = transformed.split('contentView = new SizeNotifierFrameLayout(context)', 1)[1]
                before_children = root.split('super.dispatchDraw(canvas);', 1)[0]
                self.assertNotIn('if (!hasMainTabs)', before_children)
                self.assertIn('canvas.drawColor(getThemedColor(Theme.key_windowBackgroundGray) | 0xff000000)', before_children)
                self.assertIn('onClick(action, v', transformed)
                self.assertIn('onLongClick(action, v', transformed)
                self.assertIn('LayoutHelper.WRAP_CONTENT', transformed)
            else:
                self.assertIn('message.audioProgress', transformed)
                self.assertIn('attrs.get(i).waveform', transformed)
                self.assertIn('canvas.restoreToCount(barSave)', transformed)

    def test_player_background(self):
        for name in ("ChatActivityTopPanelLayout", "DialogsActivityTopPanelLayout"):
            path = patch.ui / "Components" / (name + ".java")
            if not path.exists():
                self.skipTest("Requires Telegram top panels")
            source = patch.panel(path.read_text())
            self.assertEqual(patch.panel(source),source)
            self.assertLess(source.index("Region.Op.DIFFERENCE"),source.index("backgroundDrawable.draw(canvas)"))
            self.assertIn("if (!floating && callFragmentContextView", source)

    def test_launcher(self):
        if not Path('icon.png').exists():
            self.skipTest('Requires launcher art')
        from PIL import Image
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            source = root / 'mipmap-anydpi-v26'
            source.mkdir()
            for name in ['ic_launcher.xml','ic_launcher_round.xml']:
                (source/name).write_text('<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android"><background/><foreground/><monochrome/></adaptive-icon>')
            patch.icons(root)
            for original in source.iterdir():
                xml = ElementTree.parse(root / 'mipmap-anydpi-v33' / original.name)
                self.assertEqual(len(xml.findall('monochrome')), 1)
                self.assertIn('@mipmap/telegyou_mono',xml.find('monochrome').attrib.values())
            with Image.open(root / 'mipmap-xxxhdpi/telegyou_mono.png') as image:
                alpha = image.getchannel('A')
                self.assertEqual(alpha.getextrema(), (0,255))
                self.assertLess(alpha.crop(alpha.getbbox()).histogram()[255], 0.85 * alpha.crop(alpha.getbbox()).width * alpha.crop(alpha.getbbox()).height)
