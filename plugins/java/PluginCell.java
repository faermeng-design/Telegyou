package com.exteragram.messenger.plugins.ui.components;

import android.content.Context;
import android.view.View;
import com.exteragram.messenger.plugins.Plugin;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.TelegyouPlugins;
import org.telegram.ui.ActionBar.Theme;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;
import static org.telegram.messenger.AndroidUtilities.dp;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;

/** exteraGram PluginCell compatibility for catalog plugins (exteraSquad, GPLv3+).
 * Kangel accesses these fields and createButton by reflection. */
public class PluginCell extends FrameLayout {
    private final TextView titleView, subtitleView, descriptionView;
    private final BackupImageView imageView;
    private final ImageView shareButton, openInButton;
    private final Theme.ResourcesProvider resources;
    private PluginCellDelegate delegate;

    public PluginCell(Context context, Theme.ResourcesProvider resources) {
        super(context);
        this.resources = resources;
        LinearLayout labels = new LinearLayout(context);
        labels.setOrientation(LinearLayout.VERTICAL);
        titleView = label(labels, 16, Theme.key_windowBackgroundWhiteBlackText);
        titleView.setTypeface(org.telegram.messenger.AndroidUtilities.bold());
        subtitleView = label(labels, 13, Theme.key_windowBackgroundWhiteGrayText);
        descriptionView = label(labels, 14, Theme.key_windowBackgroundWhiteBlackText);
        descriptionView.setPadding(0, dp(6), 0, 0);
        addView(labels, LayoutHelper.createFrame(-1, -2, Gravity.TOP, 76, 14, 48, 60));
        imageView = new BackupImageView(context);
        imageView.setRoundRadius(dp(16));
        addView(imageView, LayoutHelper.createFrame(48, 48, Gravity.TOP | Gravity.LEFT, 14, 12, 0, 0));
        setMinimumHeight(dp(124));
        shareButton = createButton(context, R.drawable.msg_share, false, v -> delegate.sharePlugin());
        shareButton.setContentDescription(LocaleController.getString(R.string.ShareFile));
        openInButton = createButton(context, R.drawable.msg_openin, false, v -> delegate.openInExternalApp());
        openInButton.setContentDescription(LocaleController.getString(R.string.Open));
        addView(openInButton, LayoutHelper.createFrame(48, 40, Gravity.BOTTOM | Gravity.RIGHT, 0, 0, 72, 8));
    }

    private TextView label(LinearLayout parent, int size, int key) {
        TextView text = new TextView(getContext());
        text.setTextSize(size);
        text.setTextColor(Theme.getColor(key, resources));
        parent.addView(text, new LinearLayout.LayoutParams(-1, -2));
        return text;
    }

    private ImageView createButton(Context context, int icon, boolean destructive, View.OnClickListener listener) {
        ImageView button = new ImageView(context);
        int color = Theme.getColor(destructive ? Theme.key_text_RedRegular : Theme.key_windowBackgroundWhiteBlueText, resources);
        button.setScaleType(ImageView.ScaleType.CENTER);
        button.setImageResource(icon);
        button.setColorFilter(color);
        button.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(20),
                (color & 0xffffff) | 0x18000000, (color & 0xffffff) | 0x38000000));
        button.setOnClickListener(listener);
        return button;
    }

    public void set(Plugin plugin, PluginCellDelegate delegate) {
        this.delegate = delegate;
        // A catalog may move shareButton into its own action row during binding.
        if (shareButton.getParent() != null) ((ViewGroup) shareButton.getParent()).removeView(shareButton);
        for (String tag : new String[]{"kpm_buttons", "kpm_bubbles", "kpm_translate_btn"}) {
            View row = findViewWithTag(tag);
            if (row != null) removeView(row);
        }
        addView(shareButton, LayoutHelper.createFrame(48, 40, Gravity.BOTTOM | Gravity.RIGHT, 0, 0, 16, 8));
        shareButton.setVisibility(VISIBLE);
        shareButton.setOnClickListener(v -> delegate.sharePlugin());
        openInButton.setVisibility(delegate.canOpenInExternalApp() ? VISIBLE : GONE);
        imageView.setImageDrawable(getContext().getDrawable(R.drawable.msg_settings));
        titleView.setText(plugin.getName());
        subtitleView.setText(plugin.getVersion());
        descriptionView.setText(plugin.getDescription());
        descriptionView.setVisibility(android.text.TextUtils.isEmpty(plugin.getDescription()) ? GONE : VISIBLE);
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
