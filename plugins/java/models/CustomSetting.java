package com.exteragram.messenger.plugins.models;

import com.exteragram.messenger.plugins.PluginsConstants;

/**
 * Custom (exteraGram-only UItem/factory) setting. The Telegyou host cannot
 * render its view, so item/factory fields are absent; the settings screen
 * shows an explanatory placeholder instead.
 */
public class CustomSetting extends SettingItem {
    public Object onClickCallback;
    public Object createSubFragmentCallback;

    public CustomSetting(Object onClickCallback, Object createSubFragmentCallback,
                         Object onLongClickCallback, String linkAlias) {
        super(PluginsConstants.Settings.TYPE_CUSTOM, null, onLongClickCallback, linkAlias);
        this.onClickCallback = onClickCallback;
        this.createSubFragmentCallback = createSubFragmentCallback;
    }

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
