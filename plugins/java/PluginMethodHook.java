package org.telegram.messenger;

import com.chaquo.python.PyObject;
import de.robv.android.xposed.XC_MethodHook;


/** Telegyou adapter for the exteraHook Xposed API. */
public final class PluginMethodHook extends XC_MethodHook {
    private final PyObject callback, stop;
    private final boolean replace;

    public PluginMethodHook(int priority, PyObject callback, boolean replace, PyObject stop) {
        this.stop = stop;
        super(priority);
        this.callback = callback;
        this.replace = replace;
    }

    private boolean enabled() {
        return TelegyouPlugins.canRun() && !stop.callAttr("is_set").toBoolean();
    }

    @Override protected void beforeHookedMethod(MethodHookParam param) {
        if (!enabled()) return;
        if (replace) {
            PyObject result = callback.callAttr("replace_hooked_method", param);
            param.setResult(result == null ? null : result.toJava(Object.class));
        } else callback.callAttr("before_hooked_method", param);
    }

    @Override protected void afterHookedMethod(MethodHookParam param) {
        if (!replace && enabled()) callback.callAttr("after_hooked_method", param);
    }
}
