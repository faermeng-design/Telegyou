package org.telegram.messenger;

import android.content.Context;

import com.chaquo.python.PyObject;
import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;

/**
 * Telegyou + плагины: мост к Python (Chaquopy).
 * Система плагинов - функция exteraGram (exteraSquad), github.com/exteraSquad/exteraGram, GPL-3.0.
 * Класс лежит в модуле приложения и вызывается из TelegyouPlugins через рефлексию.
 */
public class TelegyouPython {

    private static synchronized PyObject module(Context c) {
        return module(c, "telegyou_plugins");
    }

    private static synchronized PyObject module(Context c, String name) {
        if (!Python.isStarted()) {
            Python.start(new AndroidPlatform(c.getApplicationContext()));
        }
        return Python.getInstance().getModule(name);
    }

    public static String loadAll(Context c, String folder, String disabledJson) {
        return module(c).callAttr("load_all", folder, disabledJson).toString();
    }

    public static String engineInfo(Context c) {
        return module(c).callAttr("engine_info").toString();
    }

    public static void appEvent(Context c, String event) {
        module(c).callAttr("app_event", event);
    }

    public static String settings(Context c, String id, String path) {
        return module(c).callAttr("settings_json", id, path).toString();
    }

    public static void setSetting(Context c, String id, String key, String json, String path) {
        module(c).callAttr("set_setting", id, key, json, path);
    }

    public static void click(Context c, String id, int index, String path, boolean longClick) {
        module(c).callAttr("click_setting", id, index, path, longClick);
    }

    public static String getSettingJson(Context c, String id, String key, String defaultJson) {
        return module(c).callAttr("get_setting_json", id, key, defaultJson).toString();
    }

    public static String allSettingsJson(Context c, String id) {
        return module(c).callAttr("all_settings_json", id).toString();
    }

    public static void setPluginSetting(Context c, String id, String key, Object value) {
        module(c, "plugin_settings").callAttr("set_setting", id, key, value);
    }

    public static void callSettingCallback(Context c, Object callback, Object value) {
        module(c).callAttr("call_setting_callback", callback, value);
    }

    public static String settingsPathForAlias(Context c, String id, String alias) {
        return module(c).callAttr("settings_path_for_alias", id, alias).toString();
    }

    public static void cleanupPlugin(Context c, String id) {
        module(c).callAttr("cleanup_plugin", id);
    }

    public static String logs(Context c) {
        return module(c).callAttr("logs").toString();
    }

    public static String dispatchSendMessage(Context c, int account, String paramsJson) {
        return module(c).callAttr("dispatch_send_message", account, paramsJson).toString();
    }

    public static String dispatchHook(Context c, String kind, String name, int account, String payloadJson) {
        return module(c).callAttr("dispatch_hook", kind, name, account, payloadJson).toString();
    }

    public static String getMenuItems(Context c, String menuType) {
        return module(c).callAttr("get_menu_items", menuType).toString();
    }

    public static String invokeMenuItem(Context c, String pluginId, String itemId, String contextJson) {
        return module(c).callAttr("invoke_menu_item", pluginId, itemId, contextJson).toString();
    }
}
