package com.exteragram.messenger.plugins;

import android.widget.Toast;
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
    public volatile Map<String, Plugin> plugins = Collections.emptyMap();

    private PluginsController() {}
    public static PluginsController getInstance() { return INSTANCE; }
    public File getPluginsDir() { return TelegyouPlugins.folder(); }
    public Map<String, Plugin> getPlugins() { return plugins; }
    public Plugin getPlugin(String id) { return plugins.get(id); }

    public void refresh() {
        Map<String, Plugin> snapshot = new LinkedHashMap<>();
        for (TelegyouPlugins.Info info : TelegyouPlugins.getList()) {
            if (!snapshot.containsKey(info.id)) snapshot.put(info.id, new Plugin(info));
        }
        plugins = Collections.unmodifiableMap(snapshot);
    }

    public String getPluginPath(String id) {
        Plugin plugin = plugins.get(id);
        return plugin == null ? null : new File(getPluginsDir(), plugin.info.file).getAbsolutePath();
    }

    public static void openPluginSettings(String id) {
        AndroidUtilities.runOnUIThread(() -> {
            BaseFragment host = LaunchActivity.getLastFragment();
            Plugin plugin = INSTANCE.plugins.get(id);
            if (host != null && plugin != null && plugin.isEnabled()) {
                host.presentFragment(new TelegyouPluginsFragment.Settings(plugin.info));
            }
        });
    }

    public static void openPluginSettings(String id, String linkAlias) {
        // Telegyou currently opens the entire settings page.
        openPluginSettings(id);
    }

    public void showInstallDialog(BaseFragment host, String path, boolean fromPlugin) {
        if (path == null || host == null) return;
        File file = new File(path);
        if (!TelegyouPlugins.isSupported(file.getName())) return;
        AndroidUtilities.runOnUIThread(() -> {
            if (host.getParentActivity() == null || !TelegyouPlugins.masterOn()) return;
            AlertDialog.Builder dialog = new AlertDialog.Builder(host.getParentActivity());
            dialog.setTitle(TelegyouLang.t("Установить"));
            dialog.setMessage(file.getName() + "\n\n" + TelegyouLang.t("Ставь плагины только от тех, кому доверяешь: плагин видит твои чаты. Файл .plugin можно установить и прямо из чата."));
            dialog.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
            dialog.setPositiveButton(TelegyouLang.t("Установить"), (d, which) ->
                Utilities.globalQueue.postRunnable(() -> {
                    if (!TelegyouPlugins.masterOn()) return;
                    String name = TelegyouPlugins.install(ApplicationLoader.applicationContext, null, file, "plugin");
                    if (name != null) TelegyouPlugins.reloadAsync(null);
                    AndroidUtilities.runOnUIThread(() -> Toast.makeText(ApplicationLoader.applicationContext,
                            name == null ? LocaleController.getString(R.string.ErrorOccurred) : name,
                            Toast.LENGTH_SHORT).show());
                }));
            host.showDialog(dialog.create());
        });
    }
}
