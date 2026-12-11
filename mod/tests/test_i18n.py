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

    def test_all_locales_have_an_on_device_translation_fallback(self):
        translate = (JAVA / "TelegyouTranslate.java").read_text(encoding="utf-8")
        self.assertIn("translateLocally(c, list, 0, id, account, cb)", translate)
        self.assertIn("TranslateLanguage.fromLanguageTag(base)", translate)
        self.assertIn("import com.google.mlkit.common.model.DownloadConditions;", translate)
        self.assertNotIn("import com.google.mlkit.nl.translate.DownloadConditions;", translate)
        self.assertIn("translator.downloadModelIfNeeded", translate)
        generator = (ROOT / "mod" / "080-profile-banner-and-languages.sh").read_text(encoding="utf-8")
        self.assertIn("com.google.mlkit:translate:17.0.3", generator)
        lang = (ROOT / "mod" / "late" / "20-i18n.sh").read_text(encoding="utf-8")
        self.assertIn('"en".equals(base) || "uk".equals(base)', lang)

    def test_appearance_entry_routes_to_the_full_style_page(self):
        layout = (ROOT / "mod" / "085-settings-layout.sh").read_text(encoding="utf-8")
        self.assertIn("nativeOpen('appearance')", layout)
        self.assertIn('new TelegyouLookFragment()', layout)
        foundation = (ROOT / "mod" / "035-native-ui-foundation.sh").read_text(encoding="utf-8")
        self.assertIn("Дизайн, снег и размытие", foundation)
        self.assertIn("TelegyouTranslate.ensureTelegramLanguage(currentAccount)", foundation)

    def test_remote_profile_banners_refresh_quickly_after_publish(self):
        remote = (JAVA / "TelegyouBannerNet.java").read_text(encoding="utf-8")
        self.assertIn("BANNER_CACHE_TTL_MS = 30 * 1000L", remote)
        self.assertIn("MISSING_BANNER_TTL_MS = 15 * 1000L", remote)
        self.assertIn('"?v=" + System.currentTimeMillis()', remote)
        self.assertIn('c.setRequestProperty("Cache-Control", "no-cache, no-store")', remote)

    def test_banner_video_keeps_animation_running_after_fade(self):
        profile = (JAVA / "TelegyouProfileBanner.java").read_text(encoding="utf-8")
        remote = (JAVA / "TelegyouBannerNet.java").read_text(encoding="utf-8")
        decoder = (JAVA / "TelegyouBannerVideo.java").read_text(encoding="utf-8")
        self.assertIn("if (view != null) {", profile)
        self.assertIn("if (view != null) {", remote)
        self.assertIn("MediaMetadataRetriever.OPTION_CLOSEST)", decoder)
        self.assertIn("new LruCache<Long, Anim>(24 * 1024)", decoder)
        self.assertIn("protected int sizeOf(Long key, Anim value)", decoder)
        self.assertIn("FRAME_MAX_EDGE", decoder)
        self.assertIn("private static Bitmap getForDraw(final View view)", profile)
        self.assertIn("Utilities.globalQueue.postRunnable", profile)

    def test_developer_version_and_community_link(self):
        foundation = (ROOT / "mod" / "035-native-ui-foundation.sh").read_text(encoding="utf-8")
        web = (ROOT / "mod" / "049-settings-webview.sh").read_text(encoding="utf-8")
        settings = (JAVA / "TelegyouSettingsFragment.java").read_text(encoding="utf-8")
        self.assertIn('VERSION = "Telegyou 1.0.0 beta"', foundation)
        self.assertNotIn("Версия 1.4.2", web)
        self.assertIn("https://t.me/+VvfmgwAyxYM4Njcy", web)
        self.assertIn("https://t.me/+VvfmgwAyxYM4Njcy", settings)

    def test_typing_and_achievement_share_dismissible_placement_banner(self):
        typing = (JAVA / "TelegyouTyping.java").read_text(encoding="utf-8")
        quest = (JAVA / "TelegyouQuestToast.java").read_text(encoding="utf-8")
        appearance = (JAVA / "TelegyouDesignFragment.java").read_text(encoding="utf-8")
        self.assertIn("showAchievement", typing)
        self.assertIn('return "typing"', typing)
        self.assertIn("public static String label(String kind)", typing)
        self.assertIn("Math.abs(e.getX() - start[0])", typing)
        self.assertIn("position() == 0 ? Gravity.TOP", typing)
        self.assertIn("TelegyouTyping.showAchievement", quest)
        self.assertIn("TelegyouTyping.setPosition(0)", appearance)

    def test_bottom_tabs_follow_the_current_accent_and_read_check_is_distinct(self):
        expressive = (JAVA / "TelegyouExpressive.java").read_text(encoding="utf-8")
        panel = (ROOT / "mod" / "062-bottom-panel-style.sh").read_text(encoding="utf-8")
        theme = (ROOT / "mod" / "035-native-ui-foundation.sh").read_text(encoding="utf-8")
        self.assertIn("TelegyouTheme.accent(), dark() ? 0.22f : 0.14f", panel)
        self.assertIn("refreshTabs()", expressive)
        self.assertIn("TelegyouExpressive.refreshTabs()", theme)
        self.assertIn("key == Theme.key_chat_outSentCheckRead", expressive)
        self.assertIn("readCheckBlend()", expressive)
        self.assertIn("readCheckDarkness()", expressive)
        self.assertIn("setReadCheckDarkness", expressive)
        self.assertIn('TelegyouLang.t("Контраст прочитанных галочек")', (JAVA / "TelegyouDesignFragment.java").read_text(encoding="utf-8"))

    def test_translation_pages_refresh_when_downloaded_strings_arrive(self):
        foundation = (ROOT / "mod" / "035-native-ui-foundation.sh").read_text(encoding="utf-8")
        self.assertIn("telegyouVersionWatch", foundation)
        self.assertIn("builtLangVersion != TelegyouTranslate.version", foundation)
        self.assertIn("AndroidUtilities.runOnUIThread(this, 2500)", foundation)
        translator = (JAVA / "TelegyouTranslate.java").read_text(encoding="utf-8")
        self.assertNotIn("e.apply();\\n                version++;", translator)

    def test_archive_notifications_are_opt_in_and_account_identity_is_visible(self):
        archive = (JAVA / "TelegyouArchiveFragment.java").read_text(encoding="utf-8")
        storage = (JAVA / "TelegyouDeletedArchive.java").read_text(encoding="utf-8")
        self.assertIn('getBoolean("archive_event_notifications", true)', storage)
        self.assertIn("TelegyouDeletedArchive.notificationsEnabled()", archive)
        self.assertIn("setNotificationsEnabled(enabled)", archive)
        self.assertIn('o.put("acc_name", accountDisplayName(account))', storage)
        self.assertIn('TelegyouLang.t("Сохранено с аккаунта")', archive)
        self.assertIn("PhoneFormat.getInstance().format", storage)

    def test_archive_is_primary_settings_tile_and_streak_icon_is_sized(self):
        settings = (JAVA / "TelegyouSettingsFragment.java").read_text(encoding="utf-8")
        streak = (ROOT / "mod" / "087-request-12-integration.sh").read_text(encoding="utf-8")
        archive_position = settings.index('"Архив удалённых"')
        security_position = settings.index('"Защита"')
        self.assertLess(archive_position, security_position)
        self.assertIn("R.drawable.send_plane_24", streak)
        self.assertNotIn("R.drawable.icon_plane,", streak)

    def test_proxy_form_text_is_centered_and_push_connection_keeps_native_default(self):
        proxy = (ROOT / "mod" / "038-proxy-ui.sh").read_text(encoding="utf-8")
        pet = (JAVA / "NotificationsService.java").read_text(encoding="utf-8")
        pet_ui = (JAVA / "TelegyouPetFragment.java").read_text(encoding="utf-8")
        push = (ROOT / "mod" / "032-push-service.sh").read_text(encoding="utf-8")
        pet_patch = (ROOT / "mod" / "030-pet-notifications.sh").read_text(encoding="utf-8")
        self.assertIn("input.setGravity(Gravity.CENTER_VERTICAL | Gravity.START)", proxy)
        self.assertIn("row.setGravity(Gravity.CENTER_VERTICAL)", proxy)
        self.assertNotIn("resumeNetworkMaybe()", pet)
        self.assertIn('getBoolean("keepAliveService", true)', pet)
        self.assertIn('getBoolean("keepAliveService", true)', pet_ui)
        reliability = (ROOT / "mod" / "089-reliability-fixes.sh").read_text(encoding="utf-8")
        self.assertIn('if (!preferences.contains("pushService"))', reliability)
        self.assertIn('MessagesController.getNotificationsSettings(account)', reliability)
        self.assertIn('if (!accountSettings.contains("keepAliveService"))', reliability)
        self.assertIn('UserConfig.getInstance(account).isClientActivated()', reliability)
        self.assertNotIn('UserConfig.isClientActivated(account)', reliability)
        notifications_ui = (ROOT / "TMessagesProj" / "src" / "main" / "java" / "org" / "telegram" / "ui" / "NotificationsSettingsActivity.java").read_text(encoding="utf-8")
        self.assertIn('SharedPreferences preferences = MessagesController.getGlobalNotificationsSettings();', notifications_ui)
        self.assertIn('MessagesController.getGlobalNotificationsSettings().getBoolean("pushService"', notifications_ui)
        self.assertIn('putBoolean("pushService", legacyChoiceFound ? legacyChoice : true)', reliability)
        self.assertIn('putBoolean("keepAliveService", true)', reliability)
        self.assertIn('applicationContext.startForegroundService(serviceIntent)', reliability)
        self.assertIn('startForegroundService(tgySvc)', (ROOT / "mod" / "042-pet-background-service.sh").read_text(encoding="utf-8"))
        self.assertIn(r"r'\1true'", push)
        self.assertIn(r"r'\1true'", pet_patch)

    def test_read_receipt_times_are_shown_where_telegram_exposes_them(self):
        seen = (ROOT / "TMessagesProj" / "src" / "main" / "java" / "org" / "telegram" / "ui" / "MessageSeenView.java").read_text(encoding="utf-8")
        private_seen = (ROOT / "TMessagesProj" / "src" / "main" / "java" / "org" / "telegram" / "ui" / "Components" / "MessagePrivateSeenView.java").read_text(encoding="utf-8")
        chat = (ROOT / "TMessagesProj" / "src" / "main" / "java" / "org" / "telegram" / "ui" / "ChatActivity.java").read_text(encoding="utf-8")
        self.assertIn("LocaleController.formatSeenDate(date)", seen)
        self.assertIn("LocaleController.formatPmSeenDate(r.date)", private_seen)
        self.assertIn("new MessageSeenView", chat)
        self.assertIn("new MessagePrivateSeenView(getContext(), MessagePrivateSeenView.TYPE_SEEN", chat)

    def test_summary_and_edit_archive_features_are_patched(self):
        summary = (ROOT / "mod" / "088-message-summary.sh").read_text(encoding="utf-8")
        archive = (JAVA / "TelegyouDeletedArchive.java").read_text(encoding="utf-8")
        edits = (ROOT / "mod" / "036-edit-history.sh").read_text(encoding="utf-8")
        self.assertIn("TL_messages_summarizeText", summary)
        self.assertIn("OPTION_TELEGYOU_SUMMARY", summary)
        self.assertIn("Суммаризация недоступна", summary)
        self.assertNotIn("source.substring(0, limit)", summary)
        self.assertIn("saveEdit", archive)
        self.assertIn("notifyArchived", archive)
        self.assertIn("TelegyouDeletedArchive.saveEdit", edits)
        self.assertIn("selectedObject.messageOwner.edit_date != 0", edits)

    def test_intro_uses_telegyou_customization_message(self):
        for path in (ROOT / "TMessagesProj/src/main/res/values/strings.xml",
                     ROOT / "TMessagesProj/src/main/res/values-ru/strings.xml",
                     ROOT / "TMessagesProj/src/main/res/values-uk/strings.xml"):
            self.assertIn("Telegyou", path.read_text(encoding="utf-8"))
        self.assertIn("большими возможностями кастомизации", (ROOT / "TMessagesProj/src/main/res/values-ru/strings.xml").read_text(encoding="utf-8"))

    def test_snow_controls_chat_caps_colors_seconds_and_share_links_exist(self):
        snow = (JAVA / "TelegyouSnow.java").read_text(encoding="utf-8")
        design = (JAVA / "TelegyouDesignFragment.java").read_text(encoding="utf-8")
        garland = (JAVA / "TelegyouGarland.java").read_text(encoding="utf-8")
        time_format = (JAVA / "TelegyouTimeFormat.java").read_text(encoding="utf-8")
        reliability = (ROOT / "mod" / "089-reliability-fixes.sh").read_text(encoding="utf-8")
        self.assertIn("setSnowSize", snow)
        self.assertIn("setSnowIntensity", snow)
        self.assertIn("drawChatListSnow", snow)
        self.assertIn("setBulbColor", garland)
        editor = (JAVA / "TelegyouGarlandEditorFragment.java").read_text(encoding="utf-8")
        self.assertIn("addCustomWire()", editor)
        self.assertIn("anchorCustomWireToLastChat", editor)
        self.assertIn("TelegyouKit.button(context", editor)
        self.assertNotIn("TelegyouUi.button(context", editor)
        self.assertIn("TelegyouTimeFormat.secondsEnabled()", design)
        links = (JAVA / "TelegyouSettingsLinks.java").read_text(encoding="utf-8")
        foundation = (ROOT / "mod" / "035-native-ui-foundation.sh").read_text(encoding="utf-8")
        self.assertIn("attachLinks(list, getClass().getName())", foundation)
        self.assertIn("appendQueryParameter(\"item\", label)", links)
        self.assertIn("COPY_HOLD_MS = 5000L", links)
        self.assertIn("handler.postDelayed(task, COPY_HOLD_MS)", links)
        self.assertIn('android:scheme="telegyou"', reliability)
        self.assertIn("drawChatListSnow(canvas, this)", reliability)
        self.assertIn("setActiveChat(dialog_id)", reliability)
        self.assertIn("DateFormat.getBestDateTimePattern", time_format)

    def test_reliability_fixes_for_snow_pages_banners_and_audio(self):
        reliability = (ROOT / "mod" / "089-reliability-fixes.sh").read_text(encoding="utf-8")
        snow = (JAVA / "TelegyouSnow.java").read_text(encoding="utf-8")
        banner = (JAVA / "TelegyouBannerNet.java").read_text(encoding="utf-8")
        video = (JAVA / "TelegyouBannerVideo.java").read_text(encoding="utf-8")
        icons = (JAVA / "TelegyouIconFragment.java").read_text(encoding="utf-8")
        page = (ROOT / "mod" / "035-native-ui-foundation.sh").read_text(encoding="utf-8")
        web_settings = (ROOT / "mod" / "068-mod-settings-page.sh").read_text(encoding="utf-8")
        self.assertIn("telegyou-banners.worcoutapptmwww.workers.dev", banner)
        self.assertIn("LruCache<>(8)", banner)
        self.assertIn("TARGET_FPS = 6", video)
        self.assertIn("isPowerSave(getContext()) ? 120 : FRAME", snow)
        self.assertIn("onAttachedToWindow()", snow)
        self.assertIn("setMaxLines(2)", icons)
        self.assertIn("TelegyouUi.dp(112)", page)
        self.assertNotIn('onclick="toggleSnow()"', web_settings)
        self.assertNotIn('onclick="toggleGarland()"', web_settings)
        self.assertIn("voiceNote", reliability)

if __name__ == "__main__":
    unittest.main()
