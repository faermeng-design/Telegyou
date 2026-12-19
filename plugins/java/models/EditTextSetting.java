package com.exteragram.messenger.plugins.models;

import com.exteragram.messenger.plugins.PluginsConstants;

public class EditTextSetting extends SettingItem {
    public String key;
    public String hint;
    public String defaultValue;
    public boolean multiline;
    public int maxLength;
    public String mask;
    public Object onChangeCallback;

    public EditTextSetting(String key, String hint, String defaultValue, boolean multiline,
                           int maxLength, String mask, Object onChangeCallback) {
        super(PluginsConstants.Settings.TYPE_EDIT_TEXT, null, null, null);
        this.key = key;
        this.hint = hint;
        this.defaultValue = defaultValue;
        this.multiline = multiline;
        this.maxLength = maxLength;
        this.mask = mask;
        this.onChangeCallback = onChangeCallback;
    }

    public String getKey() { return key; }
    public String getHint() { return hint; }
    public String getDefaultValue() { return defaultValue; }
    public boolean getMultiline() { return multiline; }
    public int getMaxLength() { return maxLength; }
    public String getMask() { return mask; }
    public Object getOnChangeCallback() { return onChangeCallback; }

    @Override
    public void cleanup() {
        super.cleanup();
        closeCallback(onChangeCallback);
        onChangeCallback = null;
    }
}
