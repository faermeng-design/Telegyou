package com.exteragram.messenger.plugins.ui.components.templates;

import android.content.Context;
import android.view.View;
import java.util.ArrayList;
import org.telegram.messenger.FileLog;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BackDrawable;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;

/** Host for SDK list delegates, including delegates which supply their own content view. */
public class UniversalFragment extends BaseFragment {
    public interface UniversalFragmentDelegate {
        String getTitle();
        void onFragmentCreate();
        void onFragmentDestroy();
        Boolean onBackPressed();
        View beforeCreateView();
        void afterCreateView(View view);
        void fillItems(ArrayList<UItem> items, UniversalAdapter adapter);
        void onClick(UItem item, View view, int position, float x, float y);
        boolean onLongClick(UItem item, View view, int position, float x, float y);
    }

    private final UniversalFragmentDelegate delegate;
    public UniversalFragment(UniversalFragmentDelegate delegate) {
        this.delegate = delegate;
    }

    @Override public boolean onFragmentCreate() {
        if (!super.onFragmentCreate()) return false;
        try { delegate.onFragmentCreate(); } catch (Exception e) { FileLog.e(e); }
        return true;
    }

    public void setTitle(String title, boolean animated, int direction) {
        if (actionBar != null) actionBar.setTitle(title);
        if (simpleActionBar != null) simpleActionBar.setTitle(title);
    }

    @Override public View createView(Context context) {
        if (actionBar != null) {
            actionBar.setBackButtonDrawable(new BackDrawable(false));
            actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
                @Override public void onItemClick(int id) {
                    if (id == -1 && onBackPressed(true)) finishFragment();
                }
            });
        }
        try {
            setTitle(delegate.getTitle(), false, 0);
            fragmentView = delegate.beforeCreateView();
        } catch (Exception e) { FileLog.e(e); }
        if (fragmentView == null) {
            fragmentView = new UniversalRecyclerView(this, (items, adapter) -> {
                try { delegate.fillItems(items, adapter); } catch (Exception e) { FileLog.e(e); }
            }, (item, view, pos, x, y) -> {
                try { delegate.onClick(item, view, pos, x, y); } catch (Exception e) { FileLog.e(e); }
            }, (item, view, pos, x, y) -> {
                try { return delegate.onLongClick(item, view, pos, x, y); }
                catch (Exception e) { FileLog.e(e); return false; }
            });
        }
        try { delegate.afterCreateView(fragmentView); } catch (Exception e) { FileLog.e(e); }
        return fragmentView;
    }

    @Override public boolean onBackPressed(boolean invoked) {
        try {
            if (invoked && Boolean.FALSE.equals(delegate.onBackPressed())) return false;
        } catch (Exception e) { FileLog.e(e); }
        return super.onBackPressed(invoked);
    }

    @Override public void onFragmentDestroy() {
        try { delegate.onFragmentDestroy(); } catch (Exception e) { FileLog.e(e); }
        super.onFragmentDestroy();
    }
}
