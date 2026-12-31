package com.exteragram.messenger.plugins.ui;

import com.exteragram.messenger.plugins.Plugin;
import org.telegram.ui.TelegyouPluginsFragment;

/** Opens plugin settings inside Telegyou's native settings screen. */
public final class PluginSettingsActivity extends TelegyouPluginsFragment.Settings {
    private final Plugin plugin;
    public Plugin getPlugin() { return plugin; }
    public PluginSettingsActivity(Plugin plugin) { this(plugin, null); }
    public PluginSettingsActivity(Plugin plugin, String alias) {
        super(plugin.getInfo(), alias);
        this.plugin = plugin;
    }
}
