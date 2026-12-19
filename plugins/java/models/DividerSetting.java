package com.exteragram.messenger.plugins.models;

import com.exteragram.messenger.plugins.PluginsConstants;

public class DividerSetting extends SettingItem {
    public String text;

    public DividerSetting(String text) {
        super(PluginsConstants.Settings.TYPE_DIVIDER, null, null, null);
        this.text = text;
    }

    public String getText() { return text; }
}
