"""Guard built-in and Telegram-backed localization against regressions."""
import json
import pathlib
import re
import unittest


ROOT = pathlib.Path(__file__).resolve().parents[2]
JAVA = ROOT / "mod" / "java"
TRANSLATIONS = json.loads((ROOT / "mod" / "i18n.json").read_text(encoding="utf-8"))
RUSSIAN = re.compile(r"[А-Яа-яЁё]")
JAVA_STRING = re.compile(r'"((?:[^"\\\n]|\\.)*)"')


def decode_java_string(value):
    return value.replace(r'\"', '"').replace(r"\\", "\\")


class ModLocalizationTest(unittest.TestCase):
    def test_builtin_translation_pairs_are_complete(self):
        malformed = [key for key, value in TRANSLATIONS.items()
                     if not isinstance(value, list) or len(value) != 2
                     or not all(isinstance(item, str) and item.strip() for item in value)]
        self.assertEqual([], malformed)

    def test_language_index_covers_all_mod_pages_and_notifications(self):
        # 25-keys.sh builds the list downloaded for every selectable Telegram
        # language, including strings outside the hand-maintained RU/EN/UK map.
        script = (ROOT / "mod" / "late" / "25-keys.sh").read_text(encoding="utf-8")
        self.assertIn('glob.glob(ROOT + "ui/Telegyou*.java")', script)
        self.assertIn('glob.glob(ROOT + "messenger/Telegyou*.java")', script)
        self.assertIn('ROOT + "messenger/NotificationsService.java"', script)
        self.assertIn("TelegyouKeys.all()", (JAVA / "TelegyouTranslate.java").read_text(encoding="utf-8"))

    def test_automatic_language_selection_downloads_telegram_language_cache(self):
        source = (JAVA / "TelegyouLanguageFragment.java").read_text(encoding="utf-8")
        self.assertIn("TelegyouTranslate.telegramCode()", source)
        self.assertIn("TelegyouTranslate.download(currentAccount, telegramCode", source)
        translate = (JAVA / "TelegyouTranslate.java").read_text(encoding="utf-8")
        self.assertIn("public static String telegramCode()", translate)

    def test_builtin_map_has_complete_translation_pairs(self):
        self.assertGreater(len(TRANSLATIONS), 0)
        self.assertTrue(all(len(pair) == 2 and all(pair) for pair in TRANSLATIONS.values()))

    def test_developer_badge_has_art_and_profile_info(self):
        import os
        badge = json.loads((ROOT / "badges.json").read_text(encoding="utf-8"))["badges"]["developer"]
        self.assertEqual("Этот пользователь разработчик мода", badge["info"])
        self.assertTrue(os.path.isfile(ROOT / badge["image"]))
        source = (ROOT / "mod" / "014-owner-badges.sh").read_text(encoding="utf-8")
        self.assertIn("svgImages", source)
        self.assertIn("imageFile(e.getKey())", source)
        self.assertIn("svgFile(e.getKey())", source)
        renderer = (ROOT / "mod" / "043-svg-renderer.sh").read_text(encoding="utf-8")
        self.assertIn("TelegyouSvg.render(svgFile(name), 192)", renderer)
        self.assertIn("BitmapFactory.decodeFile(f.getPath())", renderer)
        admin = (JAVA / "TelegyouBadgeAdmin.java").read_text(encoding="utf-8")
        self.assertIn('badgeDefs.has("developer")', admin)
        installer = (ROOT / "mod" / "014-owner-badges.sh").read_text(encoding="utf-8")
        self.assertIn("BadgeManager.applyImages(name, null)", installer)
        self.assertIn("NotificationsController.java", installer)

    def test_main_settings_keep_pet_and_developer_menu_entries(self):
        settings = (JAVA / "TelegyouSettingsFragment.java").read_text(encoding="utf-8")
        self.assertIn("new TelegyouPetFragment()", settings)
        self.assertIn("TelegyouPetFragment.shortStatus()", settings)
        self.assertIn('"Меню разработчика"', settings)
        self.assertIn("new TelegyouAdminFragment()", settings)
        installer = (ROOT / "mod" / "067-settings-groups.sh").read_text(encoding="utf-8")
        self.assertIn('install("TelegyouSettingsFragment.java"', installer)

    def test_appearance_entry_routes_to_the_full_style_page(self):
        layout = (ROOT / "mod" / "085-settings-layout.sh").read_text(encoding="utf-8")
        self.assertIn("nativeOpen('appearance')", layout)
        self.assertIn('new TelegyouLookFragment()', layout)
        foundation = (ROOT / "mod" / "035-native-ui-foundation.sh").read_text(encoding="utf-8")
        self.assertIn("Дизайн, снег и размытие", foundation)
        self.assertIn("TelegyouTranslate.ensureTelegramLanguage(currentAccount)", foundation)

if __name__ == "__main__":
    unittest.main()
