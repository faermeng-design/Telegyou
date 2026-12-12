package com.exteragram.messenger.plugins.models;

/**
 * Base class of plugin setting descriptors returned by
 * PluginsController.getPluginSettingsList. Callback fields mirror the
 * exteraGram model shape; the Telegyou host never populates them (settings
 * are edited through the settings screen instead).
 */
public abstract class SettingItem {
    public String type;
    public String icon;
    public Object onLongClickCallback;
    public String linkAlias;

    protected SettingItem(String type, String icon, Object onLongClickCallback, String linkAlias) {
        this.type = type;
        this.icon = icon;
        this.onLongClickCallback = onLongClickCallback;
        this.linkAlias = linkAlias;
    }

    public String getType() { return type; }
    public String getIcon() { return icon; }
    public Object getOnLongClickCallback() { return onLongClickCallback; }
    public String getLinkAlias() { return linkAlias; }

    protected static void closeCallback(Object callback) {
        if (callback == null) return;
        try {
            callback.getClass().getMethod("close").invoke(callback);
        } catch (Throwable ignored) {
        }
    }

    public void cleanup() {
        closeCallback(onLongClickCallback);
        onLongClickCallback = null;
    }
}
