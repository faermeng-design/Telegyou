package com.exteragram.messenger.plugins.models;

import com.exteragram.messenger.plugins.PluginsConstants;

public class SelectorSetting extends SettingItem {
    public String key;
    public String text;
    public int defaultValue;
    public String[] items;
    public Object onChangeCallback;

    public SelectorSetting(String key, String text, int defaultValue, String[] items, String icon,
                           Object onChangeCallback, Object onLongClickCallback, String linkAlias) {
        super(PluginsConstants.Settings.TYPE_SELECTOR, icon, onLongClickCallback, linkAlias);
        this.key = key;
        this.text = text;
        this.defaultValue = defaultValue;
        this.items = items != null ? items : new String[0];
        this.onChangeCallback = onChangeCallback;
    }

    public String getKey() { return key; }
    public String getText() { return text; }
    public int getDefaultValue() { return defaultValue; }
    public String[] getItems() { return items; }
    public Object getOnChangeCallback() { return onChangeCallback; }

    @Override
    public void cleanup() {
        super.cleanup();
        closeCallback(onChangeCallback);
        onChangeCallback = null;
    }
}
