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
        if (!Python.isStarted()) {
            Python.start(new AndroidPlatform(c.getApplicationContext()));
        }
        return Python.getInstance().getModule("telegyou_plugins");
    }

    public static String loadAll(Context c, String folder, String disabledJson) {
        return module(c).callAttr("load_all", folder, disabledJson).toString();
    }

    public static void appEvent(Context c, String event) {
        module(c).callAttr("dispatch_app_event", event);
    }

    @androidx.annotation.Keep
    public static String probeTarget() {
        return "original";
    }

    public static boolean probeHook() throws Exception {
        if (!com.exteragram.hook.ExteraHook.initialize()) {
            throw new IllegalStateException("exteraHook initialization failed");
        }
        java.lang.reflect.Method target = TelegyouPython.class.getDeclaredMethod("probeTarget");
        de.robv.android.xposed.XC_MethodHook.Unhook handle =
                de.robv.android.xposed.XposedBridge.hookMethod(target, new de.robv.android.xposed.XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        param.setResult("hooked");
                    }
                });
        boolean intercepted;
        try {
            intercepted = "hooked".equals(target.invoke(null));
        } finally {
            handle.unhook();
        }
        return intercepted && "original".equals(target.invoke(null));
    }

    public static String engineInfo(Context c) {
        return module(c).callAttr("engine_info").toString();
    }

    public static android.view.View renderCustom(org.telegram.ui.ActionBar.BaseFragment host, org.telegram.ui.Components.UItem item, PyObject tap) {
        org.telegram.ui.Components.UniversalRecyclerView list = new org.telegram.ui.Components.UniversalRecyclerView(host,
                (items, adapter) -> items.add(item),
                (row, view, pos, x, y) -> tap.call(view, false),
                (row, view, pos, x, y) -> tap.call(view, true).toBoolean());
        list.setNestedScrollingEnabled(false);
        return list;
    }

    public static android.view.View custom(Context c, String id, String path, int index, Object host) {
        PyObject result = module(c).callAttr("custom_setting", id, path, index, host);
        return result == null ? null : result.toJava(android.view.View.class);
    }

    public static String settings(Context c, String id, String path) {
        return module(c).callAttr("settings_json", id, path).toString();
    }

    public static void setSetting(Context c, String id, String path, String key, String json) {
        module(c).callAttr("set_setting", id, key, json, path);
    }

    public static void click(Context c, String id, String path, int index, android.view.View view, boolean longClick) {
        module(c).callAttr("click_setting", id, index, path, view, longClick);
    }

    public static String pluginStatus(Context c, String id) {
        return module(c).callAttr("plugin_status", id).toString();
    }

    public static void managerAction(Context c, String id, String action) {
        module(c).callAttr("manager_action", id, action);
    }

    public static boolean openCatalogItem(Context c, String engine, String id) {
        return module(c).callAttr("open_catalog_item", engine, id).toBoolean();
    }

    public static String logs(Context c) {
        return module(c).callAttr("logs").toString();
    }

    public static void event(Context c, String kind, String name, int account, Object[] pair) {
        module(c).callAttr("dispatch_event", kind, name, account, pair);
    }

    public static String getMenuItems(Context c, String menuType, java.util.Map<String, Object> data) {
        return module(c).callAttr("get_menu_items", menuType, data).toString();
    }

    public static String invokeMenuItem(Context c, String pluginId, String itemId, java.util.Map<String, Object> data, boolean longClick) {
        return module(c).callAttr("invoke_menu_item", pluginId, itemId, data, longClick).toString();
    }
}
