# Telegyou build modules

The root scripts are applied in lexical filename order by `telegyou-mod.sh`.
The three-digit prefix is the execution order; the suffix describes each module.
Keep new root modules numbered between their neighboring steps and avoid renaming
without updating references. `late/` runs afterward, in its own lexical order.

## Ordered modules

- `001-gradle-compatibility.sh`
- `002-launcher-icons.sh`
- `003-main-tab-fix.sh`
- `004-launcher-icons-refresh.sh`
- `005-intro-artwork.sh`
- `006-icon-guard.sh`
- `007-launcher-entrypoint.sh`
- `008-deleted-message-indicator.sh`
- `009-core-compatibility-fixes.sh`
- `010-icon-resource-fixes.sh`
- `011-keep-local-messages.sh`
- `012-settings-menu.sh`
- `013-brand-name.sh`
- `014-owner-badges.sh`
- `015-badge-popups.sh`
- `016-self-status.sh`
- `017-settings-badge.sh`
- `018-badge-sizing.sh`
- `019-splash-screen.sh`
- `020-status-labels.sh`
- `021-mod-tab-icon.sh`
- `022-badge-toast.sh`
- `023-burn-media-protection.sh`
- `024-channel-badges.sh`
- `025-channel-badges-chat.sh`
- `026-deleted-message-style.sh`
- `027-brand-assets.sh`
- `028-deleted-message-preview.sh`
- `029-badge-animations.sh`
- `030-pet-notifications.sh`
- `031-package-identifiers.sh`
- `032-push-service.sh`
- `033-notification-icons.sh`
- `034-svg-badges.sh`
- `035-native-ui-foundation.sh`
- `036-edit-history.sh`
- `037-edit-history-sync.sh`
- `038-proxy-ui.sh`
- `039-interface-fixes.sh`
- `040-chat-input-colors.sh`
- `041-keep-local-message-actions.sh`
- `042-pet-background-service.sh`
- `043-svg-renderer.sh`
- `044-material-chat-style.sh`
- `045-intro-layout.sh`
- `046-deleted-archive-storage.sh`
- `047-build-optimization.sh`
- `048-deleted-message-live-label.sh`
- `049-settings-webview.sh`
- `050-eleventh-icon.sh`
- `051-voice-transcription.sh`
- `052-launcher-icon-aliases.sh`
- `053-material-design.sh`
- `054-design-switch.sh`
- `055-badge-admin.sh`
- `056-glass-tabs.sh`
- `057-message-view-counts.sh`
- `058-appearance-editor.sh`
- `059-holiday-garland.sh`
- `060-plugin-install-from-chat.sh`
- `061-animation-crash-fixes.sh`
- `062-bottom-panel-style.sh`
- `063-single-launcher-shortcut.sh`
- `064-quest-badges.sh`
- `065-edit-history-screen.sh`
- `066-snow-and-proxy.sh`
- `067-settings-groups.sh`
- `068-mod-settings-page.sh`
- `069-icon-settings-entry.sh`
- `070-archive-filters.sh`
- `071-chat-list-material-style.sh`
- `072-streak-tracking.sh`
- `073-quests-engine.sh`
- `074-streak-chat-pill.sh`
- `075-quests-screen.sh`
- `076-streak-notifications.sh`
- `077-streak-chat-cell.sh`
- `078-interface-bugfixes.sh`
- `079-settings-key.sh`
- `080-profile-banner-and-languages.sh`
- `081-icon-settings-integration.sh`
- `082-free-stories.sh`
- `083-adaptive-launcher-icon.sh`
- `084-premium-private-sharing.sh`
- `085-settings-layout.sh`
- `086-web-settings-features.sh`
- `087-request-12-integration.sh`

- `088-home-redesign.sh` — Telegyou 4.0.0 M3 Expressive home screen and connected navigation
- `089-streak-overhaul.sh` — streak lifecycle fixes and M3 Expressive plane UI
- `093-m3-expressive-overhaul.sh` — app-wide M3 Expressive surfaces, typography, chat, login, dialogs and attachment sheet
- `096-whats-new-m3.sh` — shared M3 Expressive Telegyou 4.0.0 release notes in update prompts and mod settings

## Late modules

- `late/10-brand-font.sh` — branding and fonts
- `late/20-i18n.sh` — generated Telegyou translations
- `late/25-keys.sh` — translations for resource strings
- `late/30-i18n-static.sh` — static labels

## Telegyou APK version

For a new release, increase the semantic version in `mod/version.txt` (`M.m.p`, minor and patch 0–99). `mod/098-app-version.sh` derives the Android base version code independently of Telegram's `APP_VERSION_*`. The existing Gradle plugin appends the flavor digit (`afat`: 9). Version 4.0.0 produces 73789, above the installed 3.9.0 code 73779. Both APK build workflows reapply this configuration and reject APKs with the wrong version, package ID, or signing certificate before artifact upload. Never change the package or signing key to work around install errors. Rebuilds of the same semantic version keep the same code; switching to an earlier semantic version is still an Android downgrade.
