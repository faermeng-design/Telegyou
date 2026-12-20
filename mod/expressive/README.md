# Telegyou Expressive

Module 096 runs after the settings pages are assembled. Edit settings.css, icons.svg and settings.py here. The resulting WebView uses local assets and needs no network connection.

The first 15 symbols were extracted from the Material Symbols Rounded glyph paths in the Iconography page of the supplied Google Material 3 Expressive — Design System (Unofficial) (Community) Figma file. The remaining symbols represent Telegyou message markers. The marker picker uses vectors and the message preview displays the actual saved symbol.

Module 062 integrates the segmented bar into MainTabsLayout and GlassTabView. Module 093 styles folder tabs and SettingsActivity rows. The optional glass and Telegram navigation styles remain selectable.

After generating the mod in a disposable copy, serve TMessagesProj/src/main/assets/telegyou on loopback. Run the browser smoke test with Node, playwright-core and Chromium available, passing the local index.html URL and the Chromium executable path as arguments to node mod/tests/settings-smoke.cjs.

The main bar uses five pages. The second page follows Telegram's News/Contacts configuration. Calls and Settings have separate positions. Only the main activity enables segments. The preference main_navigation_v3 defaults to segments independently of the legacy tab style and the chat theme.

Run python3 mod/tests/navigation_smoke.py from the generated checkout with a JDK on PATH to check page order, visibility and active segment widths. Use an Android device to check actual rendering, touch handling and transitions.
