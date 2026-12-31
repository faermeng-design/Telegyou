package org.telegram.ui;

import java.io.*;
import java.security.*;
import java.util.*;

// Only portable preferences. File data never supplies a preferences filename or a filesystem path.
final class TelegyouSettingsFormat {
    private static final int MAGIC = 0x54475901;
    static final String ICON = "telegyou_launcher/icon";
    static final Map<String, Character> fields = new LinkedHashMap<>();

    private static void add(String group, char type, String names) {
        for (String key : names.split(" ")) {
            if (fields.put(group + "/" + key, type) != null) throw new IllegalStateException(key);
        }
    }

    static {
        add("telegyou", 'b', "keep_deleted keep_burn no_online no_typing no_read no_stories keep_mine_last nick_effects");
        add("telegyou", 'i', "asr_mode");
        add("telegyou_style", 'i', "label dim dim_pct");
        add("telegyou_theme", 'b', "accent_auto glass notif_top show_seconds design_on m3_cards archive_notify");
        for (String kind : new String[]{"e_", "d_"}) for (int i = 0; i < 3; i++) {
            add("telegyou_theme", 'b', "arch_save_" + kind + i + " arch_notify_" + kind + i);
        }
        add("telegyou_theme", 't', "arch_forced");
        add("telegyou_theme", 'i', "accent bg panel_size main_navigation_v3");
        add("telegyou_theme", 's', "design_mode");
        for (int i = 0; i <= 10; i++) add("telegyou_colors", 'i', "g" + i);
        add("telegyou_motion_blur", 'b', "enabled");
        add("telegyou_motion_blur", 'i', "scopes strength");
        add("telegyou_newyear", 'b', "snow snow_accum garland");
        add("telegyou_newyear", 'i', "snow_fps snow_intensity garland_pal animation");
        add("telegyou_newyear", 'f', "snow_speed snow_size");
        add("telegyou_garlands", 's', "items");
        add("telegyou_profile_dates", 'b', "show_channels show_groups show_private");
        add("telegyou_downloads", 'i', "mode");
        add("telegyou_calls", 'b', "buttons");
        add("telegyou_typing", 'b', "on");
        add("telegyou_streak", 'b', "streak_popups");
        add("telegyou_pet", 'b', "enabled");
        add("telegyou_pet", 's', "name");
        add("telegyou_pet", 'i', "character");
        add("telegyou_updates", 'b', "auto wifi");
        add("telegyou_plugins", 'b', "beta_hide");
        add("telegyou_font", 's', "name");
        add("telegyou_lang", 's', "code");
        add("telegyou_lang", 'b', "auto_translate_chats");
        add("telegyou_launcher", 'i', "icon");

        add("mainconfig", 'b', "raise_to_listen raise_to_speak next_media_on_tap record_via_sco adaptableBrowser onlyLocalInstantView direct_share shuffleMusic playOrderReversed inappCamera allowBigEmoji useSystemEmoji useSystemBoldFont forceForumTabs fastWallpaperDisabled streamMedia saveStreamMedia pauseMusicOnRecord pauseMusicOnMedia compactMode forceDisableTabletMode streamAllVideo streamMkv suggestAnimatedEmoji sortContactsByName sortFilesByName useThreeLinesLayout archiveHidden disableVoiceAudioEffects noiseSupression updateStickersOrderOnSend useNewBlur useSurfaceInStories photoViewerBlur photoHighQualityDefault photoLiveDefault send_by_enter view_animations autoplay_gif autoplay_video chatBlur loopStickers");
        add("mainconfig", 'i', "mapPreviewType searchEngineType repeatMode fons_size bubbleRadius iv_font_size suggestStickers distanceSystemType keep_media ChatSwipeAction mediaColumnsCount storiesColumnsCount lite_mode6 lite_mode_battery_level sortContactsBy selectedAutoNightType autoNightDayStartTime autoNightDayEndTime VoipDataSaving");
        add("mainconfig", 'f', "autoNightBrighnessThreshold");
        add("mainconfig", 's', "theme nighttheme language");
        add("themeconfig", 's', "lastDayTheme lastDarkTheme");
        for (String theme : new String[]{"bluebubbles", "darkblue", "arctic", "day", "night"}) {
            add("themeconfig", 'i', "accent_current_" + theme + ".attheme");
        }
        for (String group : new String[]{"user", "groups", "channels"}) {
            add("mainconfig", 'b', group + "_save_gallery_photo " + group + "_save_gallery_video");
            add("mainconfig", 'l', group + "_save_gallery_limitVideo");
        }
        add("userconfing", 'i', "keep_media_type_0 keep_media_type_1 keep_media_type_2 keep_media_type_3");
        add("mainconfig", 't', "translate_button_restricted_languages");
        add("@main", 'b', "translate_chat_button translate_button keepAliveService globalAutodownloadEnabled");
        add("@main", 'i', "currentMobilePreset currentWifiPreset currentRoamingPreset secretWebpage2");
        add("@main", 's', "mobilePreset wifiPreset roamingPreset");
        add("Notifications", 'b', "AllAccounts pushService");
        add("@notify", 'b', "pushConnection pushService EnableCallVibrate EnableAllStories EnableHideStoriesSenders EnableInAppPopup EnableInAppPreview EnableInAppSounds EnableInAppVibrate EnableInChatSound EnablePreviewAll EnablePreviewChannel EnablePreviewGroup EnableReactionsMessages EnableReactionsMessagesContacts EnableReactionsPreview EnableReactionsStories EnableReactionsStoriesContacts PinnedMessages badgeNumber badgeNumberMessages badgeNumberMuted EnableContactJoined EnableAutoNotifications");
        add("@notify", 'i', "EnableAll2 EnableChannel2 EnableGroup2 ChannelLed GroupLed MessagesLed ReactionsLed popupChannel popupAll popupGroup priority_channel priority_group priority_messages priority_react repeat_messages vibrate_channel vibrate_group vibrate_messages vibrate_react vibrate_calls");
    }

    // On slot zero Telegram and the global pet service share one physical key.
    static boolean applies(String field, int slot) {
        return slot != 0 || !field.equals("@notify/pushService");
    }

    static String group(String field, int slot) {
        String name = field.substring(0, field.indexOf('/'));
        String suffix = slot == 0 ? "" : String.valueOf(slot);
        if (name.equals("@main")) return "mainconfig" + suffix;
        if (name.equals("@notify")) return "Notifications" + suffix;
        return name;
    }

    private static void validate(String field, Object value) throws IOException {
        if (value == null) return;
        String key = field.substring(field.indexOf('/') + 1);
        if (value instanceof Integer) {
            int i = (Integer) value;
            switch (key) {
                case "fons_size": case "iv_font_size": range(i, 1, 64); break;
                case "mediaColumnsCount": case "storiesColumnsCount": range(i, 1, 12); break;
                case "asr_mode": case "panel_size": case "main_navigation_v3": range(i, 0, 2); break;
                case "mode": case "animation": range(i, 0, 3); break;
                case "keep_media": case "keep_media_type_0": case "keep_media_type_1":
                case "keep_media_type_2": case "keep_media_type_3": range(i, 0, 6); break;
                case "bubbleRadius": range(i, 0, 32); break;
                case "currentMobilePreset": case "currentWifiPreset": case "currentRoamingPreset":
                case "selectedAutoNightType": range(i, 0, 3); break;
                case "ChatSwipeAction": case "searchEngineType": case "mapPreviewType":
                case "repeatMode": case "suggestStickers": case "distanceSystemType":
                case "VoipDataSaving": case "sortContactsBy": range(i, -1, 16); break;
                case "autoNightDayStartTime": case "autoNightDayEndTime": range(i, 0, 1440); break;
            }
        } else if (value instanceof Set) {
            range(((Set<?>) value).size(), 0, 4096);
            for (Object item : (Set<?>) value) {
                if (!(item instanceof String) || !((String) item).matches(key.equals("arch_forced")
                        ? "-?[0-9]{1,19}" : "[a-zA-Z0-9_-]{1,64}")) throw new IOException(field);
            }
        } else if (value instanceof Float) {
            float f = (Float) value;
            if (!(f >= 0 && f <= 100)) throw new IOException(field);
        } else if (value instanceof String) {
            String s = (String) value;
            if (key.equals("items")) return;
            if (s.length() > 512 || s.indexOf('\0') >= 0) throw new IOException(field);
            if (key.equals("design_mode") && !s.matches("expressive|look")) throw new IOException(field);
            if (key.endsWith("Preset") && !s.matches("-?[0-9]{1,12}(_-?[0-9]{1,12}){10,13}")) throw new IOException(field);
            if ((key.equals("code") || key.equals("language")) && !s.matches("[a-zA-Z0-9_-]{0,64}")) throw new IOException(field);
            if (key.toLowerCase(Locale.ROOT).contains("theme") && (s.contains("/") || s.contains("\\") || s.contains(".."))) throw new IOException(field);
        }
    }

    private static void range(int i, int min, int max) throws IOException {
        if (i < min || i > max) throw new IOException("range");
    }

    private static MessageDigest digest() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }

    private static void copy(InputStream in, OutputStream out, int remaining) throws IOException {
        byte[] buffer = new byte[16384];
        while (remaining > 0) {
            int n = in.read(buffer, 0, Math.min(buffer.length, remaining));
            if (n <= 0) throw new EOFException();
            out.write(buffer, 0, n);
            remaining -= n;
        }
    }

    // SHA-256 detects accidental corruption. It does not authenticate the author.
    static void write(OutputStream target, Map<String, Object> values, File font, int limit) throws IOException {
        MessageDigest digest = digest();
        DataOutputStream out = new DataOutputStream(new DigestOutputStream(target, digest));
        out.writeInt(MAGIC);
        out.writeInt(fields.size());
        for (String field : fields.keySet()) {
            Object v = values.get(field);
            validate(field, v);
            out.writeUTF(field);
            char type = v == null ? 'n' : fields.get(field);
            out.writeByte(type);
            switch (type) {
                case 'b': out.writeBoolean((Boolean) v); break;
                case 'i': out.writeInt((Integer) v); break;
                case 'l': out.writeLong((Long) v); break;
                case 'f': out.writeFloat((Float) v); break;
                case 't':
                    out.writeInt(((Set<?>) v).size());
                    for (Object item : (Set<?>) v) out.writeUTF((String) item);
                    break;
                case 's': out.writeUTF((String) v); break;
            }
        }
        long size = font.length();
        if (size > limit) throw new IOException("font");
        out.writeInt((int) size);
        if (size > 0) try (InputStream in = new FileInputStream(font)) { copy(in, out, (int) size); }
        target.write(digest.digest());
        target.flush();
    }

    static Map<String, Object> read(InputStream source, File temp, int limit) throws IOException {
        MessageDigest digest = digest();
        DataInputStream in = new DataInputStream(new DigestInputStream(source, digest));
        if (in.readInt() != MAGIC) throw new IOException("version");
        int count = in.readInt();
        range(count, 1, fields.size());
        Map<String, Object> result = new LinkedHashMap<>();
        for (int n = 0; n < count; n++) {
            String field = in.readUTF();
            int tag = in.readUnsignedByte();
            Character type = fields.get(field);
            if (field.length() > 128 || type == null || result.containsKey(field) || (tag != 'n' && tag != type)) throw new IOException("field");
            Object v;
            switch (tag) {
                case 'n': v = null; break;
                case 'b': int b = in.readUnsignedByte(); range(b, 0, 1); v = b == 1; break;
                case 'i': v = in.readInt(); break;
                case 'l': v = in.readLong(); break;
                case 'f': v = in.readFloat(); break;
                case 't':
                    int length = in.readInt();
                    range(length, 0, 4096);
                    Set<String> set = new LinkedHashSet<>();
                    for (int j = 0; j < length; j++) {
                        String item = in.readUTF();
                        if (item.length() > 64 || !set.add(item)) throw new IOException(field);
                    }
                    v = set;
                    break;
                case 's': v = in.readUTF(); break;
                default: throw new IOException("type");
            }
            validate(field, v);
            result.put(field, v);
        }
        int size = in.readInt();
        range(size, 0, limit);
        if (size > 0) try (OutputStream out = new FileOutputStream(temp)) { copy(in, out, size); }
        byte[] expected = digest.digest();
        byte[] actual = new byte[expected.length];
        new DataInputStream(source).readFully(actual);
        if (!MessageDigest.isEqual(expected, actual) || source.read() != -1) throw new IOException("checksum");
        return result;
    }
}
