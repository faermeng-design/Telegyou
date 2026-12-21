package com.exteragram.messenger.plugins.ui;

import com.exteragram.messenger.plugins.Plugin;
import org.telegram.ui.TelegyouPluginsFragment;

/** Opens plugin settings inside Telegyou's native settings screen. */
public final class PluginSettingsActivity extends TelegyouPluginsFragment.Settings {
    public PluginSettingsActivity(Plugin plugin) {
        super(plugin.getInfo());
    }
}
