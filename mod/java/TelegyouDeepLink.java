package org.telegram.ui;

import android.net.Uri;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.TelegyouLang;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;

/** Telegyou: диплинки вида tg://telegyou/<раздел> и копирование ссылок на настройки. */
public class TelegyouDeepLink {

    public static boolean handle(Uri uri) {
        if (uri == null) {
            return false;
        }
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (!"tg".equalsIgnoreCase(scheme) || !"telegyou".equalsIgnoreCase(host)) {
            return false;
        }
        String page = uri.getQueryParameter("page");
        if (page == null || page.isEmpty()) {
            String path = uri.getPath();
            if (path != null) {
                page = path.replaceAll("^/+|/+$", "");
            }
        }
        final String target = page == null ? "" : page.toLowerCase(java.util.Locale.ROOT);
        AndroidUtilities.runOnUIThread(() -> open(target));
        return true;
    }

    public static void open(String page) {
        BaseFragment f = LaunchActivity.getSafeLastFragment();
        if (f == null) {
            return;
        }
        BaseFragment dst;
        switch (page) {
            case "security":
            case "ghost":
                dst = new TelegyouSecurityFragment();
                break;
            case "appearance":
            case "look":
                dst = new TelegyouDesignHub("");
                break;
            case "design":
                dst = new TelegyouDesignHub("");
                break;
            case "banner":
                dst = new TelegyouBannerFragment();
                break;
            case "language":
            case "lang":
                dst = new TelegyouLanguageFragment();
                break;
            case "typing":
                dst = new TelegyouTypingFragment();
                break;
            case "voice":
                dst = new TelegyouDesignFragment.Voice();
                break;
            case "archive":
                dst = new TelegyouArchiveFragment();
                break;
            case "archive_settings":
                dst = new TelegyouArchiveSettingsFragment();
                break;
            case "pet":
                dst = new TelegyouPetFragment();
                break;
            case "quests":
                dst = new TelegyouQuestsFragment();
                break;
            case "proxy":
                dst = new TelegyouProxyFragment();
                break;
            case "plugins":
                if(!org.telegram.messenger.TelegyouPluginOpen.available())return;
                dst = new TelegyouPluginsFragment();
                break;
            case "badges":
                dst = new TelegyouBadgeAdmin();
                break;
            case "stats":
                dst = new TelegyouStatsFragment();
                break;
            default:
                dst = new TelegyouWebFragment();
                break;
        }
        f.presentFragment(dst);
    }

    public static String sectionFor(BaseFragment f) {
        if (f instanceof TelegyouSecurityFragment) return "security";
        if (f instanceof TelegyouLookFragment) return "appearance";
        if (f instanceof TelegyouDesignFragment.Voice) return "voice";
        if (f instanceof TelegyouDesignHub || f instanceof TelegyouDesignFragment) return "design";
        if (f instanceof TelegyouBannerFragment) return "banner";
        if (f instanceof TelegyouLanguageFragment) return "language";
        if (f instanceof TelegyouTypingFragment) return "typing";
        if (f instanceof TelegyouArchiveFragment) return "archive";
        if (f instanceof TelegyouArchiveSettingsFragment) return "archive_settings";
        if (f instanceof TelegyouPetFragment) return "pet";
        if (f instanceof TelegyouQuestsFragment) return "quests";
        if (f instanceof TelegyouProxyFragment) return "proxy";
        if (f instanceof TelegyouPluginsFragment) return "plugins";
        if (f instanceof TelegyouBadgeAdmin) return "badges";
        if (f instanceof TelegyouStatsFragment) return "stats";
        return "main";
    }

    public static void copy(BaseFragment f, String section) {
        String link = "tg://telegyou/" + (section == null || section.isEmpty() ? "main" : section);
        AndroidUtilities.addToClipboard(link);
        if (f != null) {
            try {
                BulletinFactory.of(f).createCopyBulletin(TelegyouLang.t("Ссылка скопирована") + ": " + link).show();
            } catch (Throwable ignored) {
            }
        }
    }
}
