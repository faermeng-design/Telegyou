package com.exteragram.messenger.plugins;

import com.exteragram.messenger.plugins.models.CustomSetting;
import com.exteragram.messenger.plugins.models.DividerSetting;
import com.exteragram.messenger.plugins.models.EditTextSetting;
import com.exteragram.messenger.plugins.models.HeaderSetting;
import com.exteragram.messenger.plugins.models.InputSetting;
import com.exteragram.messenger.plugins.models.SelectorSetting;
import com.exteragram.messenger.plugins.models.SettingItem;
import com.exteragram.messenger.plugins.models.SwitchSetting;
import com.exteragram.messenger.plugins.models.TextSetting;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.TelegyouPlugins;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.TelegyouPluginsFragment;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Telegyou implementation of the exteraGram PluginsController API
 * (exteraSquad/exteraGram, GPL-3.0-or-later) for Chaquopy imports and jclass.
 * Host-only features (file-icon registry, notifications, hook records,
 * pinned-plugin UI, dev server) are not present in this client and are
 * intentionally not emulated.
 */
public final class PluginsController {
    private static final PluginsController INSTANCE = new PluginsController();

    private PluginsController() {}

    public static PluginsController getInstance() { return INSTANCE; }
    public File getPluginsDir() { return TelegyouPlugins.folder(); }

    // Snapshot of the last completed load. Never expose the loader's mutable registry.
    public ConcurrentHashMap<String, Plugin> getPlugins() {
        ConcurrentHashMap<String, Plugin> result = new ConcurrentHashMap<>();
        for (TelegyouPlugins.Info info : TelegyouPlugins.getList()) {
            result.putIfAbsent(info.id, new Plugin(info));
        }
        return result;
    }

    public String getPluginPath(String id) {
        if (id == null || id.isEmpty()) return null;
        for (TelegyouPlugins.Info info : TelegyouPlugins.getList()) {
            if (id.equals(info.id)) {
                return new File(getPluginsDir(), info.entry).getAbsolutePath();
            }
        }
        return null;
    }

    public static boolean isPluginEngineSupported() { return true; }
    public static boolean isPluginEngineAvailable() {
        return TelegyouPlugins.masterOn() && TelegyouPlugins.isInitialized();
    }
    public boolean isInitialized() { return TelegyouPlugins.isInitialized(); }
    public static void runOnPluginsQueue(Runnable task) { TelegyouPlugins.runOnPluginsQueue(task); }

    private static TelegyouPlugins.Info unique(String id) {
        if (id == null) return null;
        TelegyouPlugins.Info match = null;
        for (TelegyouPlugins.Info info : TelegyouPlugins.getList()) {
            if (id.equals(info.id)) {
                if (match != null) return null;
                match = info;
            }
        }
        return match;
    }

    /** Plugin exists, is enabled and the engine finished loading. */
    public boolean isPluginActive(String id) {
        if (id == null || id.isEmpty() || TelegyouPlugins.isLoading() || !isPluginEngineAvailable()) {
            return false;
        }
        TelegyouPlugins.Info info = unique(id);
        return info != null && info.enabled;
    }

    // --- app lifecycle -------------------------------------------------

    /** Dispatch an app event (PluginsConstants.APP_*) to loaded plugins. */
    public void executeOnAppEvent(String eventType) {
        if (eventType == null || eventType.isEmpty()) return;
        TelegyouPlugins.appEvent(eventType);
    }

    // --- plugin settings ----------------------------------------------

    public List<SettingItem> getPluginSettingsList(String id) {
        if (!isPluginActive(id)) return null;
        try {
            org.json.JSONArray arr = new org.json.JSONArray(TelegyouPlugins.settingsJson(id, ""));
            if (arr.length() == 0) return null;
            ArrayList<SettingItem> out = new ArrayList<>(arr.length());
            for (int i = 0; i < arr.length(); i++) {
                out.add(toSettingItem(arr.getJSONObject(i)));
            }
            return out;
        } catch (Throwable t) {
            FileLog.e(t);
            return null;
        }
    }

    /** Settings are read fresh from the plugin on every request; nothing is cached. */
    public List<SettingItem> loadPluginSettings(String id) {
        return getPluginSettingsList(id);
    }

    public void invalidatePluginSettings(String id) {
        // No settings cache exists in this host.
    }

    public boolean hasPluginSettings(String id) {
        return getPluginSettingsList(id) != null;
    }

    private static SettingItem toSettingItem(org.json.JSONObject o) {
        String type = o.optString("type");
        String icon = o.has("icon") && !o.isNull("icon") ? o.optString("icon") : null;
        String link = o.has("link_alias") && !o.isNull("link_alias") ? o.optString("link_alias") : null;
        Object longClick = o.optBoolean("has_long_click") ? Boolean.TRUE : null;
        String key = o.has("key") && !o.isNull("key") ? o.optString("key") : null;
        String text = o.optString("text");
        String subtext = o.optString("subtext");
        Object value = o.has("value") && !o.isNull("value") ? o.opt("value") : null;
        switch (type) {
            case PluginsConstants.Settings.TYPE_SWITCH:
                return new SwitchSetting(key, text, o.optBoolean("value"), subtext, icon, null, longClick, link);
            case PluginsConstants.Settings.TYPE_INPUT:
                return new InputSetting(key, text, value != null ? String.valueOf(value) : null,
                        subtext, icon, null, longClick, link);
            case PluginsConstants.Settings.TYPE_SELECTOR: {
                org.json.JSONArray items = o.optJSONArray("items");
                String[] arr = new String[items != null ? items.length() : 0];
                for (int i = 0; i < arr.length; i++) arr[i] = items.optString(i);
                return new SelectorSetting(key, text, o.optInt("value"), arr, icon, null, longClick, link);
            }
            case PluginsConstants.Settings.TYPE_HEADER:
                return new HeaderSetting(text);
            case PluginsConstants.Settings.TYPE_DIVIDER:
                return new DividerSetting(text);
            case PluginsConstants.Settings.TYPE_EDIT_TEXT:
                return new EditTextSetting(key, text, value != null ? String.valueOf(value) : null,
                        o.optBoolean("multiline"), o.optInt("max_length"),
                        o.has("mask") && !o.isNull("mask") ? o.optString("mask") : null, null);
            case PluginsConstants.Settings.TYPE_CUSTOM:
                return new CustomSetting(null, o.optBoolean("nested") ? Boolean.TRUE : null, longClick, link);
            case PluginsConstants.Settings.TYPE_TEXT:
            default:
                return new TextSetting(text, subtext, icon, o.optBoolean("accent"), o.optBoolean("red"),
                        o.optBoolean("clickable") ? Boolean.TRUE : null,
                        o.optBoolean("nested") ? Boolean.TRUE : null, longClick, link);
        }
    }

    public Map<String, Object> getPluginSettingsPreferences(String id) {
        if (!isPluginActive(id)) return null;
        try {
            org.json.JSONObject obj = new org.json.JSONObject(TelegyouPlugins.allSettingsJson(id));
            HashMap<String, Object> out = new HashMap<>();
            Iterator<String> keys = obj.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                out.put(k, obj.isNull(k) ? null : obj.get(k));
            }
            return out;
        } catch (Throwable t) {
            FileLog.e(t);
            return null;
        }
    }

    public boolean hasPluginSettingsPreferences(String id) {
        Map<String, Object> prefs = getPluginSettingsPreferences(id);
        return prefs != null && !prefs.isEmpty();
    }

    private Object rawSetting(String id, String key, Object def) {
        if (id == null || id.isEmpty() || key == null || key.isEmpty() || !isPluginActive(id)) {
            return def;
        }
        try {
            String defaultJson = org.json.JSONObject.wrap(def).toString();
            String json = TelegyouPlugins.pluginSettingJson(id, key, defaultJson);
            Object value = new org.json.JSONTokener(json).nextValue();
            return value == org.json.JSONObject.NULL ? null : value;
        } catch (Throwable t) {
            FileLog.e(t);
            return def;
        }
    }

    public boolean getPluginSettingBoolean(String id, String key, boolean defaultValue) {
        Object value = rawSetting(id, key, defaultValue);
        return value instanceof Boolean ? (Boolean) value : defaultValue;
    }

    public String getPluginSettingString(String id, String key, String defaultValue) {
        Object value = rawSetting(id, key, defaultValue);
        return value != null ? String.valueOf(value) : defaultValue;
    }

    public int getPluginSettingInt(String id, String key, int defaultValue) {
        Object value = rawSetting(id, key, defaultValue);
        return value instanceof Number ? ((Number) value).intValue() : defaultValue;
    }

    public void setPluginSetting(String id, String key, Object value) {
        setPluginSettingAndTriggerOnChange(id, key, value, null);
    }

    public void setPluginSettingAndTriggerOnChange(String id, String key, Object value, Object onChangeCallback) {
        if (id == null || id.isEmpty() || key == null || key.isEmpty() || !isPluginActive(id)) {
            return;
        }
        TelegyouPlugins.setPluginSetting(id, key, value);
        TelegyouPlugins.callSettingCallback(onChangeCallback, value);
    }

    // --- enable / delete ----------------------------------------------

    public void setPluginEnabled(String id, boolean enabled, Utilities.Callback<String> callback) {
        confirmChange(id, enabled, false, callback);
    }

    public void deletePlugin(String id, Utilities.Callback<String> callback) {
        confirmChange(id, false, true, callback);
    }

    /** Drop hooks and menu items of a still-loaded plugin. */
    public void cleanupPlugin(String id) {
        if (!isPluginActive(id)) return;
        runOnPluginsQueue(() -> TelegyouPlugins.cleanupPlugin(id));
    }

    private static void finish(Utilities.Callback<String> callback, String error) {
        if (callback != null) {
            try { callback.run(error); } catch (Throwable t) { FileLog.e(t); }
        }
    }

    // A plugin may request a change, but cannot silently enable code or delete files.
    private static void confirmChange(String id, boolean enabled, boolean delete, Utilities.Callback<String> callback) {
        AndroidUtilities.runOnUIThread(() -> {
            BaseFragment host = LaunchActivity.getSafeLastFragment();
            TelegyouPlugins.Info info = unique(id);
            if (host == null || host.getParentActivity() == null || info == null || !isPluginEngineAvailable()
                    || TelegyouPlugins.isLoading()) {
                finish(callback, "Plugin unavailable or busy");
                return;
            }
            String action = delete ? "Удалить плагин?" : enabled ? "Включить плагин?" : "Отключить плагин?";
            android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(host.getParentActivity())
                    .setTitle(org.telegram.messenger.TelegyouLang.t(action))
                    .setMessage(info.name + "\n" + info.file)
                    .setNegativeButton(android.R.string.cancel, (d, which) -> finish(callback, "Cancelled"))
                    .setOnCancelListener(d -> finish(callback, "Cancelled"))
                    .setPositiveButton(android.R.string.ok, (d, which) -> {
                        if (unique(id) != info || TelegyouPlugins.isLoading() || !isPluginEngineAvailable()) {
                            finish(callback, "Plugin changed");
                            return;
                        }
                        runOnPluginsQueue(() -> {
                            if (delete && !TelegyouPlugins.delete(info.file)) {
                                AndroidUtilities.runOnUIThread(() -> finish(callback, "Delete failed"));
                                return;
                            }
                            if (!delete) TelegyouPlugins.setEnabled(id, enabled);
                            TelegyouPlugins.reloadAsync(() -> {
                                TelegyouPlugins.Info after = unique(id);
                                String error = TelegyouPlugins.lastError();
                                boolean ok = delete ? after == null : after != null && after.enabled == enabled;
                                if (!ok && error.isEmpty()) error = after != null && !after.error.isEmpty()
                                        ? after.error : "Plugin state did not change";
                                finish(callback, error.isEmpty() ? null : error);
                            });
                        });
                    }).create();
            host.showDialog(dialog);
        });
    }

    // --- settings navigation ------------------------------------------

    public static void openPluginSettings(String id) {
        openPluginSettings(id, null);
    }

    /** Open the plugin settings screen, optionally at the screen holding `linkAlias`. */
    public static void openPluginSettings(String id, String linkAlias) {
        AndroidUtilities.runOnUIThread(() -> {
            BaseFragment host = LaunchActivity.getSafeLastFragment();
            TelegyouPlugins.Info info = unique(id);
            if (host == null || info == null || !info.enabled || !TelegyouPlugins.masterOn()) {
                return;
            }
            String path = "";
            String title = info.name;
            if (linkAlias != null && !linkAlias.isEmpty()) {
                try {
                    org.json.JSONObject loc = new org.json.JSONObject(TelegyouPlugins.settingsPathForAlias(id, linkAlias));
                    if (loc.optBoolean("found")) {
                        path = loc.optString("path");
                        if (!loc.optString("title").isEmpty()) {
                            title = loc.optString("title");
                        }
                    }
                } catch (Throwable t) {
                    FileLog.e(t);
                }
            }
            host.presentFragment(new TelegyouPluginsFragment.Settings(info, path, title));
        });
    }

    // --- pinned plugins ------------------------------------------------

    private static android.content.SharedPreferences pinPrefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("telegyou_plugins",
                android.content.Context.MODE_PRIVATE);
    }

    public boolean isPluginPinned(String id) {
        if (id == null || id.isEmpty()) return false;
        try {
            org.json.JSONArray pinned = new org.json.JSONArray(pinPrefs().getString("pinned", "[]"));
            for (int i = 0; i < pinned.length(); i++) {
                if (id.equals(pinned.optString(i))) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public void setPluginPinned(String id, boolean pinned) {
        if (id == null || id.isEmpty()) return;
        try {
            org.json.JSONArray arr = new org.json.JSONArray(pinPrefs().getString("pinned", "[]"));
            ArrayList<String> out = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                String v = arr.optString(i);
                if (!v.isEmpty() && !v.equals(id)) out.add(v);
            }
            if (pinned) out.add(id);
            pinPrefs().edit().putString("pinned", new org.json.JSONArray(out).toString()).apply();
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }
}
