package com.exteragram.messenger.plugins.ui.components;

import android.content.Context;
import android.view.View;
import com.exteragram.messenger.plugins.Plugin;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.TelegyouPlugins;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;

public class PluginCell extends TextCell {
    public PluginCell(Context context, Theme.ResourcesProvider resources) {
        super(context, 20, false, false, resources);
    }

    public void set(Plugin plugin, PluginCellDelegate delegate) {
        setTextAndValue(plugin.getName(), plugin.getVersion(), false);
        setOnClickListener(v -> {
            try {
                if (!TelegyouPlugins.openCatalogItem(plugin.getEngine(), plugin.getId())) {
                    delegate.openPluginSettings();
                }
            } catch (Exception e) { FileLog.e(e); }
        });
        setOnLongClickListener(v -> {
            try { delegate.sharePlugin(); return true; }
            catch (Exception e) { FileLog.e(e); return false; }
        });
    }

    public static class Factory extends UItem.UItemFactory<PluginCell> {
        static { setup(new Factory()); }

        public static UItem asPlugin(Plugin plugin, PluginCellDelegate delegate) {
            UItem item = UItem.ofFactory(Factory.class);
            item.object = plugin;
            item.object2 = delegate;
            return item;
        }

        @Override public PluginCell createView(Context context, RecyclerListView list, int account,
                                               int guid, Theme.ResourcesProvider resources) {
            return new PluginCell(context, resources);
        }

        @Override public void bindView(View view, UItem item, boolean divider,
                                       UniversalAdapter adapter, UniversalRecyclerView listView) {
            ((PluginCell) view).set((Plugin) item.object, (PluginCellDelegate) item.object2);
        }

        @Override public boolean isClickable() { return false; }
    }
}
