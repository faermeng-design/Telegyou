package com.exteragram.messenger.plugins;

import android.widget.Toast;
import com.exteragram.messenger.plugins.utils.PluginsWatchdog;
import java.io.File;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.TelegyouPlugins;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.TelegyouLang;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.TelegyouPluginsFragment;

/** Compatibility entry point for exteraGram plugins. Telegyou owns the registry. */
public final class PluginsController {
    private static final PluginsController INSTANCE = new PluginsController();
    public final PluginsWatchdog watchdog = new PluginsWatchdog();
    public volatile Map<String, Plugin> plugins = Collections.emptyMap();

    public final org.telegram.messenger.DispatchQueue pluginsQueue = new org.telegram.messenger.DispatchQueue("pluginsQueue");
    private PluginsController() {}
    public static PluginsController getInstance() { return INSTANCE; }
    public boolean isPluginActive(String id) {
        Plugin p = plugins.get(id);
        return p != null && p.getInfo().enabled && TelegyouPlugins.canRun() && !TelegyouPlugins.isLoading();
    }
    public File getPluginsDir() { return TelegyouPlugins.folder(); }
    public Map<String, Plugin> getPlugins() { return plugins; }
    public Plugin getPlugin(String id) { return plugins.get(id); }

    public void refresh() {
        Map<String, Plugin> snapshot = new LinkedHashMap<>();
        for (TelegyouPlugins.Info info : TelegyouPlugins.getList()) {
            if (!snapshot.containsKey(info.id)) snapshot.put(info.id, new Plugin(info));
        }
        plugins = Collections.unmodifiableMap(snapshot);
        for (Plugin plugin : plugins.values()) {
            if (plugin.isEnabled()) {
                watchdog.start();
                return;
            }
        }
        watchdog.stop();
    }

    public String getPluginPath(String id) {
        Plugin plugin = plugins.get(id);
        return plugin == null ? null : new File(getPluginsDir(), plugin.info.file).getAbsolutePath();
    }

    public static PluginsController getPluginEngine(File file) {
        return file != null && TelegyouPlugins.isSupported(file.getName()) ? INSTANCE : null;
    }

    /** Reloads only an installed plugin; temporary downloads are never executed here. */
    public void loadPluginFromFile(String path, Plugin plugin, Utilities.Callback<String> done, Object options) {
        if (plugin == null || !plugins.containsKey(plugin.getId()) || !TelegyouPlugins.canRun()) {
            if (done != null) done.run("Plugin inactive");
            return;
        }
        TelegyouPlugins.reloadAsync(() -> {
            Plugin updated = plugins.get(plugin.getId());
            if (done != null) done.run(updated == null ? "Plugin missing" : updated.info.error);
        });
    }

    public static void openPluginSettings(String id) {
        openPluginSettings(id, null);
    }

    public static void openPluginSettings(String id, String linkAlias) {
        AndroidUtilities.runOnUIThread(() -> {
            BaseFragment host = LaunchActivity.getSafeLastFragment();
            Plugin plugin = INSTANCE.plugins.get(id);
            if (host != null && plugin != null && plugin.isEnabled() && TelegyouPlugins.canRun()) {
                host.presentFragment(new com.exteragram.messenger.plugins.ui.PluginSettingsActivity(plugin, linkAlias));
            }
        });
    }

    public void loadPluginSettings(String id) {
        AndroidUtilities.runOnUIThread(() -> {
            BaseFragment host = LaunchActivity.getSafeLastFragment();
            if (host instanceof TelegyouPluginsFragment.Settings) {
                ((TelegyouPluginsFragment.Settings) host).refreshSettings(id);
            }
        });
    }

    public void showInstallDialog(BaseFragment host, String path, boolean fromPlugin) {
        if (path == null || host == null) return;
        File file = new File(path);
        if (!TelegyouPlugins.isSupported(file.getName())) return;
        boolean staged = TelegyouPlugins.folder().equals(file.getParentFile()) && file.getName().startsWith(".temp_");
        String target = staged ? file.getName().substring(6).replaceFirst("[.]plugin$", ".py") : file.getName();
        AndroidUtilities.runOnUIThread(() -> {
            if (host.getParentActivity() == null || !TelegyouPlugins.masterOn()) return;
            AlertDialog.Builder dialog = new AlertDialog.Builder(host.getParentActivity());
            dialog.setTitle(TelegyouLang.t("Установить"));
            dialog.setMessage(target + "\n\n" + TelegyouLang.t("Ставь плагины только от тех, кому доверяешь: плагин видит твои чаты. Файл .plugin можно установить и прямо из чата."));
            dialog.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
            dialog.setPositiveButton(TelegyouLang.t("Установить"), (d, which) ->
                Utilities.globalQueue.postRunnable(() -> {
                    if (!TelegyouPlugins.masterOn()) return;
                    String name = TelegyouPlugins.install(ApplicationLoader.applicationContext, null, file, "plugin", target);
                    if (name != null) TelegyouPlugins.reloadAsync(null);
                    AndroidUtilities.runOnUIThread(() -> Toast.makeText(ApplicationLoader.applicationContext,
                            name == null ? LocaleController.getString(R.string.ErrorOccurred) : name,
                            Toast.LENGTH_SHORT).show());
                }));
            host.showDialog(dialog.create());
        });
    }
}
