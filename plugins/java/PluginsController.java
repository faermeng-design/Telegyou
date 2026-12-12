package com.exteragram.messenger.plugins;

import org.telegram.messenger.TelegyouPlugins;

import java.io.File;
import java.util.concurrent.ConcurrentHashMap;

/** Read-only exteraGram SDK compatibility for Chaquopy imports and jclass. */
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
}
