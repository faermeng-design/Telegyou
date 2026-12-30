package com.exteragram.messenger.plugins;

import org.telegram.messenger.TelegyouPlugins;

/** Java metadata view for exteraGram SDK clients running under Chaquopy. */
public final class Plugin {
    final TelegyouPlugins.Info info;

    private String engine;

    public Plugin(String id, String name) {
        info = new TelegyouPlugins.Info();
        info.id = id;
        info.name = name;
        info.version = info.author = info.icon = info.description = "";
    }

    public void setEngine(String engine) { this.engine = engine; }
    public String getEngine() { return engine; }
    public void setIcon(String icon) { info.icon = icon; }
    public void setVersion(String version) { info.version = version; }

    Plugin(TelegyouPlugins.Info info) {
        this(info.id, info.name);
        this.info.version = info.version;
        this.info.author = info.author;
        this.info.icon = info.icon;
        this.info.description = info.description;
        this.info.file = info.file;
        this.info.enabled = info.enabled;
    }

    public TelegyouPlugins.Info getInfo() { return info; }
    public String getId() { return info.id; }
    public String getName() { return info.name; }
    public String getVersion() { return info.version; }
    public String getAuthor() { return info.author; }
    public String getDescription() { return info.description; }
    public String getIcon() { return info.icon; }
    public boolean isNotResponding() { return PluginsController.getInstance().watchdog.isNotResponding(info.id); }
    public boolean isEnabled() { return info.enabled; }
}
