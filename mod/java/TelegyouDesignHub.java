package org.telegram.ui;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.*;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

/** Local design surface. Only the packaged document can call the settings bridge. */
public final class TelegyouDesignHub extends BaseFragment {
    private WebView page;
    private final String target;
    private boolean dirty;
    private boolean ready;
    private boolean iconsOpen;
    private boolean sentOptions;
    public TelegyouDesignHub(String target) { this.target = target; }

    @Override public View createView(Context c) {
        ready = sentOptions = iconsOpen = false;
        actionBar.setAddToContainer(false);
        FrameLayout root = new FrameLayout(c);
        fragmentView = root;
        root.setBackgroundColor(Theme.isCurrentThemeDark() ? 0xff151218 : 0xfffcf9fe);
        try {
            page = new WebView(c);
        } catch (RuntimeException | LinkageError missingProvider) {
            page=null;
            showWebFailure(root);
            return root;
        }
        page.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        page.setAlpha(0f);
        page.getSettings().setJavaScriptEnabled(true);
        page.getSettings().setAllowFileAccess(false);
        page.getSettings().setAllowContentAccess(false);
        page.getSettings().setBlockNetworkLoads(true);
        page.addJavascriptInterface(new Controls(), "Design");
        page.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, String url) { return true; }
            @Override public android.webkit.WebResourceResponse shouldInterceptRequest(WebView v, String url) {
                String prefix = "https://appassets.androidplatform.net/icon/";
                if (!url.startsWith(prefix)) return null;
                try {
                    int index = Integer.parseInt(url.substring(prefix.length()));
                    String key = TelegyouIcons.LIST[index][0];
                    int id = c.getResources().getIdentifier("tgy_ic_" + key + "_preview", "drawable", c.getPackageName());
                    return new android.webkit.WebResourceResponse("image/webp", null, c.getResources().openRawResource(id));
                } catch (RuntimeException ignored) { return null; }
            }
            @Override public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
                if (view.getParent() instanceof ViewGroup) ((ViewGroup)view.getParent()).removeView(view);
                if (page==view) {
                    ready=iconsOpen=false;
                    page=null;
                    showWebFailure(root);
                }
                view.destroy();
                return true;
            }
            @Override public void onPageFinished(WebView v, String url) {
                if (page != v) return;
                ready = true;
                refresh(target);
            }
        });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1,-1);
        lp.topMargin = AndroidUtilities.statusBarHeight;
        lp.bottomMargin = AndroidUtilities.navigationBarHeight;
        root.addView(page, lp);
        TelegyouGarland.strip(root, TelegyouGarland.EDGE_TOP, lp.topMargin, 3, .7f);
        page.loadUrl("file:///android_asset/telegyou/design.html");
        return root;
    }

    private void showWebFailure(FrameLayout root) {
        android.widget.TextView notice=TelegyouUi.textRaw(root.getContext(),
                "Не удалось открыть настройки. Проверьте Android System WebView и откройте экран снова.",
                16,TelegyouPalette.ink(),false);
        root.setBackgroundColor(TelegyouPalette.background());
        notice.setGravity(android.view.Gravity.CENTER);
        notice.setPadding(AndroidUtilities.dp(24),0,AndroidUtilities.dp(24),0);
        notice.setOnClickListener(v -> finishFragment());
        root.addView(notice,new FrameLayout.LayoutParams(-1,-1));
    }

    @Override public boolean onBackPressed(boolean invoked) {
        if (TelegyouGarland.closeEditor(invoked)) return false;
        if (iconsOpen && page != null) {
            if (invoked) page.evaluateJavascript("document.getElementById('closeIconsBtn').click()",null);
            return false;
        }
        return super.onBackPressed(invoked);
    }

    @Override public void onResume() { super.onResume(); refresh(""); }
    @Override public void onFragmentDestroy() {
        ready = false;
        if (page != null) {
            if (page.getParent() instanceof ViewGroup) ((ViewGroup)page.getParent()).removeView(page);
            page.removeJavascriptInterface("Design");
            page.destroy();
            page = null;
        }
        if (dirty && getParentLayout() != null) {
            final org.telegram.ui.ActionBar.INavigationLayout layout = getParentLayout();
            AndroidUtilities.runOnUIThread(() -> layout.rebuildAllFragmentViews(false,false), 16);
        }
        super.onFragmentDestroy();
    }

    private static JSONArray names(String[] values) {
        JSONArray names = new JSONArray();
        for (String value : values) names.put(TelegyouLang.t(value));
        return names;
    }

    private void refresh(String focus) {
        if (!ready || page == null) return;
        try {
            JSONObject s = new JSONObject();
            s.put("dark", Theme.isCurrentThemeDark());
            s.put("style", TelegyouDesignSwitch.expressive() ? 0 : 1);
            s.put("glass",TelegyouTheme.glass());
            s.put("m3", TelegyouExpressive.design());
            s.put("roundVideo", TelegyouExpressive.roundVideoDesignRaw());
            s.put("tails", TelegyouExpressive.messageTails());
            s.put("system", Theme.selectedAutoNightType == Theme.AUTO_NIGHT_TYPE_SYSTEM);
            s.put("auto", TelegyouTheme.accentAuto());
            s.put("accent", TelegyouTheme.accentIndex());
            s.put("bg", TelegyouTheme.bgIndex());
            s.put("fps", TelegyouSnow.snowFps());
            s.put("snow", TelegyouSnow.isOn());
            s.put("accumulate", TelegyouSnow.snowAccumulate());
            s.put("speed", TelegyouSnow.snowSpeed());
            s.put("size", TelegyouSnow.snowSize());
            s.put("density", TelegyouSnow.snowIntensity());
            s.put("lights", TelegyouGarland.isOn());
            s.put("bulbs", TelegyouGarland.paletteIndex());
            s.put("animation", TelegyouGarland.animation());
            s.put("blur", TelegyouMotionBlur.strength());
            s.put("motion", TelegyouMotionBlur.enabled());
            s.put("list", (TelegyouMotionBlur.scopes() & TelegyouMotionBlur.LIST)!=0);
            s.put("chats", (TelegyouMotionBlur.scopes() & TelegyouMotionBlur.CHATS)!=0);
            s.put("tabs", TelegyouExpressive.tabsStyle());
            s.put("panel", TelegyouExpressive.panelSize());
            s.put("buttons", TelegyouCallView.buttons(page.getContext()));
            s.put("notify", TelegyouTheme.notifTop() ? 1 : 0);
            s.put("seconds", TelegyouTheme.showSeconds());
            s.put("dates", TelegyouDateDisplay.showChannels() || TelegyouDateDisplay.showGroups() || TelegyouDateDisplay.showPrivate());
            s.put("font", TelegyouFont.name());
            s.put("icon", TelegyouIconFragment.currentIndex(page.getContext()));
            JSONArray colors = new JSONArray();
            for (int i=0;i<TelegyouColors.TITLES.length;i++) colors.put(TelegyouColors.get(i));
            s.put("colors",colors);
            if (!sentOptions) {
                s.put("accentNames", names(TelegyouTheme.ACCENT_NAMES));
                s.put("bgNames", names(TelegyouTheme.BG_NAMES));
                s.put("accentColors", new JSONArray(TelegyouTheme.ACCENTS));
                s.put("bgColors", new JSONArray(TelegyouTheme.BGS));
                s.put("bulbNames", names(TelegyouGarland.PALETTE_NAMES));
                JSONArray icons = new JSONArray(), palettes = new JSONArray();
                for (int i=0;i<TelegyouIcons.LIST.length;i++) icons.put(TelegyouIconFragment.name(i));
                for (int i=0;i<TelegyouColors.TITLES.length;i++) palettes.put(new JSONArray(TelegyouColors.palette(i)));
                s.put("icons",icons);
                s.put("palettes",palettes);
                s.put("labels",names(TelegyouColors.TITLES));
                sentOptions = true;
            }
            page.evaluateJavascript("window.syncDesign && syncDesign("+s+","+JSONObject.quote(focus)+")", result -> {
                if (page != null && ready && page.getAlpha() == 0f) {
                    page.postOnAnimation(() -> {
                        if (page != null && ready) page.setAlpha(1f);
                    });
                }
            });
        } catch (Exception e) { FileLog.e(e); }
    }

    public final class Controls {
        @JavascriptInterface public String translate(String text) { return TelegyouLang.t(text); }
        @JavascriptInterface public void set(String key, int value, int group) {
            AndroidUtilities.runOnUIThread(() -> {
                if (page != null && key != null) change(key, value, group);
            });
        }
    }

    private void change(String key, int v, int group) {
        boolean on = v != 0;
        Context c = page.getContext();
        switch (key) {
            case "iconsOpen": iconsOpen = on; return;
            case "back": finishFragment(); return;
            case "font": chooseFont(); return;
            case "resetFont": changeFont(null); return;
            case "iconsPage": presentFragment(new TelegyouIconFragment()); return;
            case "tails": TelegyouExpressive.setMessageTails(on); break;
            case "datesPage": presentFragment(new TelegyouDateDisplayFragment()); return;
            case "themes": presentFragment(new ThemeActivity(0)); return;
            case "hang": TelegyouGarland.openHangEditor(this); return;
            case "icon":
                if (v >= 0 && v < TelegyouIcons.LIST.length) TelegyouIconFragment.apply(c,v);
                break;
            case "style":
                TelegyouExpressive.setDesign(true);
                TelegyouDesignSwitch.setMode(on ? TelegyouDesignSwitch.LOOK : TelegyouDesignSwitch.EXPRESSIVE);
                TelegyouDesignSwitch.apply();
                break;
            case "glass": TelegyouTheme.setGlass(on); break;
            case "m3": TelegyouDesignSwitch.setM3Enabled(on); break;
            case "roundVideo": TelegyouExpressive.setRoundVideoDesign(on); break;
            case "system":
                Theme.selectedAutoNightType = on ? Theme.AUTO_NIGHT_TYPE_SYSTEM : Theme.AUTO_NIGHT_TYPE_NONE;
                Theme.saveAutoNightThemeConfig();
                Theme.checkAutoNightThemeConditions(true);
                break;
            case "auto":
                TelegyouTheme.setAccentAuto(on);
                if (on) {
                    TelegyouDesignSwitch.setMode(TelegyouDesignSwitch.EXPRESSIVE);
                    TelegyouExpressive.setDesign(true);
                    TelegyouDesignSwitch.apply();
                }
                break;
            case "accent":
                if (v < 0 || v >= TelegyouTheme.ACCENTS.length) return;
                TelegyouTheme.setAccentAuto(false);
                TelegyouTheme.setAccentIndex(v); break;
            case "bg":
                if (v < 0 || v >= TelegyouTheme.BGS.length) return;
                TelegyouTheme.setBgIndex(v); break;
            case "fps": TelegyouSnow.setSnowFps(v); break;
            case "snow": TelegyouSnow.setOn(on); break;
            case "accumulate": TelegyouSnow.setSnowAccumulate(on); break;
            case "speed": TelegyouSnow.setSnowSpeed(v/100f); return;
            case "size": TelegyouSnow.setSnowSize(v/100f); return;
            case "density": TelegyouSnow.setSnowIntensity(v); return;
            case "lights": TelegyouGarland.setOn(on); break;
            case "bulbs": TelegyouGarland.setPaletteIndex((TelegyouGarland.paletteIndex()+1)%TelegyouGarland.PALETTE_NAMES.length); break;
            case "animation": TelegyouGarland.setAnimation((TelegyouGarland.animation()+1)%4); break;
            case "motion": TelegyouMotionBlur.setEnabled(on); break;
            case "list": TelegyouMotionBlur.setScope(TelegyouMotionBlur.LIST,on); break;
            case "chats": TelegyouMotionBlur.setScope(TelegyouMotionBlur.CHATS,on); break;
            case "blur": TelegyouMotionBlur.setStrength(v); return;
            case "color":
                if (group < 0 || group >= TelegyouColors.TITLES.length) return;
                TelegyouColors.set(group,v); break;
            case "reset": TelegyouColors.reset(); break;
            case "tabs": if (v>=0 && v<=2) TelegyouExpressive.setTabsStyle(v); break;
            case "panel": TelegyouExpressive.cyclePanelSize(); break;
            case "buttons": c.getSharedPreferences("telegyou_calls",0).edit().putBoolean("buttons",on).apply(); break;
            case "notify": TelegyouTheme.setNotifTop(on); break;
            case "seconds": TelegyouTheme.setShowSeconds(on); break;
            case "dates":
                TelegyouDateDisplay.setShowChannels(on);
                TelegyouDateDisplay.setShowGroups(on);
                TelegyouDateDisplay.setShowPrivate(on); break;
            default: return;
        }
        if ("style".equals(key) || "m3".equals(key) || "auto".equals(key) ||
                "accent".equals(key) || "bg".equals(key)) Theme.refreshThemeColors();
        dirty = true;
        refresh("");
    }
    private static final int PICK_FONT = 27841;
    private boolean fontPending;

    private void chooseFont() {
        if (fontPending) return;
        android.content.Intent picker = new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(android.content.Intent.CATEGORY_OPENABLE);
        // Some providers report font files as application/octet-stream.
        picker.setType("*/*");
        picker.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(picker, PICK_FONT);
        } catch (android.content.ActivityNotFoundException e) {
            android.widget.Toast.makeText(getParentActivity(), TelegyouLang.t("Файловый менеджер недоступен"),
                    android.widget.Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, android.content.Intent data) {
        if (requestCode != PICK_FONT) {
            super.onActivityResultFragment(requestCode, resultCode, data);
        } else if (resultCode == android.app.Activity.RESULT_OK && data != null && data.getData() != null) {
            changeFont(data.getData());
        }
    }

    private void changeFont(android.net.Uri uri) {
        if (fontPending) return;
        fontPending = true;
        org.telegram.messenger.Utilities.globalQueue.postRunnable(() -> {
            boolean ok = org.telegram.messenger.TelegyouFont.change(uri);
            org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
                fontPending = false;
                if (ok) {
                    org.telegram.messenger.TelegyouFont.refresh();
                    if (getParentActivity() != null && fragmentView != null) refresh("");
                }
                android.widget.Toast.makeText(org.telegram.messenger.ApplicationLoader.applicationContext,
                        ok ? TelegyouLang.t("Шрифт обновлён") : TelegyouLang.t("Проверьте файл шрифта. Допустимы TTF, OTF и TTC до 32 МБ"),
                        android.widget.Toast.LENGTH_LONG).show();
            });
        });
    }

}
