from pathlib import Path
import json
import re
import unittest

MOD = Path(__file__).resolve().parents[1]


class ReleaseUI(unittest.TestCase):
    def test_translated_controls(self):
        translations = json.loads((MOD / 'i18n.json').read_text())
        for screen in ('CallView', 'VideoView', 'DesignFragment', 'Release', 'StreakFragment',
                       'StreakListFragment', 'DateDisplayFragment'):
            code = (MOD / 'java' / ('Telegyou' + screen + '.java')).read_text()
            for key in re.findall(r'"([^"\n]*[А-Яа-яЁё][^"\n]*)"', code):
                with self.subTest(screen=screen, key=key):
                    en, uk = translations[key]
                    self.assertTrue(en.strip() and uk.strip())
                    self.assertNotRegex(en, '[А-Яа-яЁё]')

    def test_answer_style_is_only_in_settings(self):
        view = (MOD / 'java/TelegyouCallView.java').read_text()
        self.assertNotIn('slideMode', view)
        self.assertNotIn('buttonMode', view)
        self.assertIn('buttons(c) || accessible', view)
        self.assertIn('Кнопки вместо слайдера', (MOD / 'java/TelegyouDesignFragment.java').read_text())

    def test_chat_palette_precedence_and_invalidation(self):
        import subprocess
        import tempfile
        colors = (MOD / 'java/TelegyouColors.java').read_text()
        palette = colors[colors.index('private static final class ChatPalette'):colors.index('public static void set(')]
        harness = """
class ChatColors {
    static int explicit, reads;
    static boolean enabled = true;
    static final int CHAT_BG = 9;
    static int get(int group) { assert group == CHAT_BG; return explicit; }
    static class TelegyouTheme {
        static int version, bg;
        static boolean auto = true;
        static boolean accentAuto() { reads++; return auto; }
        static boolean hasCustomBackground() { return bg != 0; }
        static int bgColor() { return bg; }
    }
    static class TelegyouExpressive {
        static boolean design() { return enabled; }
        static Integer overrideThemeColor(int key, boolean dark) { return dark ? 1 : 2; }
    }
    static class SparseIntArray {
        int indexOfKey(int key) { return key == 7 ? 0 : -1; }
        int valueAt(int i) { return 42; }
    }
    static SparseIntArray map() { return new SparseIntArray(); }
    """ + palette + """
    public static void main(String[] args) {
        assert chatBackground() == 0xff000000;
        assert chatOverride(5, false) == null;
        TelegyouTheme.bg = 0xff111113;
        TelegyouTheme.auto = false;
        TelegyouTheme.version++;
        for (int i = 0; i < 10000; i++) {
            assert chatBackground() == TelegyouTheme.bg;
            assert chatOverride(5, false) == 2;
            assert chatOverride(5, true) == 1;
            assert chatOverride(7, false) == 42;
        }
        assert reads == 2;
        explicit = 0xff000000;
        assert chatBackground() == explicit;
        enabled = false;
        assert chatBackground() == explicit;
        assert chatOverride(5, true) == null;
        assert chatOverride(7, false) == 42;
        explicit = 0;
        assert chatBackground() == 0;
    }
}
"""
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / 'ChatColors.java'
            path.write_text(harness)
            subprocess.run(['java', '-ea', str(path)], check=True)
