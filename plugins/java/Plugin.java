package com.exteragram.messenger.plugins;

import org.telegram.messenger.TelegyouPlugins;

/** Metadata from Telegyou's loader, exposed under the exteraGram SDK class name. */
public final class Plugin {
    private final TelegyouPlugins.Info info;

    Plugin(TelegyouPlugins.Info info) { this.info = info; }

    public String getEngine() { return PluginsConstants.PYTHON; }
    public String getId() { return info.id; }
    public String getName() { return info.name; }
    public String getVersion() { return info.version; }
    public String getDescription() { return info.description; }
    public String getAuthor() { return info.author; }
    public boolean isEnabled() { return info.enabled; }
    public boolean hasError() { return info.error != null && !info.error.isEmpty(); }
    public Throwable getError() { return hasError() ? new IllegalStateException(info.error) : null; }
}
