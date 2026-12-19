package com.exteragram.messenger.plugins.models;

import com.exteragram.messenger.plugins.PluginsConstants;

public class SwitchSetting extends SettingItem {
    public String key;
    public String text;
    public boolean defaultValue;
    public String subtext;
    public Object onChangeCallback;

    public SwitchSetting(String key, String text, boolean defaultValue, String subtext, String icon,
                         Object onChangeCallback, Object onLongClickCallback, String linkAlias) {
        super(PluginsConstants.Settings.TYPE_SWITCH, icon, onLongClickCallback, linkAlias);
        this.key = key;
        this.text = text;
        this.defaultValue = defaultValue;
        this.subtext = subtext;
        this.onChangeCallback = onChangeCallback;
    }

    public String getKey() { return key; }
    public String getText() { return text; }
    public boolean getDefaultValue() { return defaultValue; }
    public String getSubtext() { return subtext; }
    public Object getOnChangeCallback() { return onChangeCallback; }

    @Override
    public void cleanup() {
        super.cleanup();
        closeCallback(onChangeCallback);
        onChangeCallback = null;
    }
}
