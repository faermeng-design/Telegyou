package com.exteragram.messenger.plugins.models;

import com.exteragram.messenger.plugins.PluginsConstants;

public class TextSetting extends SettingItem {
    public String text;
    public String subtext;
    public boolean accent;
    public boolean red;
    public Object onClickCallback;
    public Object createSubFragmentCallback;

    public TextSetting(String text, String subtext, String icon, boolean accent, boolean red,
                       Object onClickCallback, Object createSubFragmentCallback,
                       Object onLongClickCallback, String linkAlias) {
        super(PluginsConstants.Settings.TYPE_TEXT, icon, onLongClickCallback, linkAlias);
        this.text = text;
        this.subtext = subtext;
        this.accent = accent;
        this.red = red;
        this.onClickCallback = onClickCallback;
        this.createSubFragmentCallback = createSubFragmentCallback;
    }

    public String getText() { return text; }
    public String getSubtext() { return subtext; }
    public boolean getAccent() { return accent; }
    public boolean getRed() { return red; }
    public Object getOnClickCallback() { return onClickCallback; }
    public Object getCreateSubFragmentCallback() { return createSubFragmentCallback; }

    @Override
    public void cleanup() {
        super.cleanup();
        closeCallback(onClickCallback);
        closeCallback(createSubFragmentCallback);
        onClickCallback = null;
        createSubFragmentCallback = null;
    }
}
