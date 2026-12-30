package org.telegram.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.util.Base64;
import android.util.LruCache;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.TelegyouPlugins;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.browser.Browser;

import java.util.ArrayList;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Telegyou + плагины: страница «Плагины».
 * Система плагинов - функция exteraGram (exteraSquad), github.com/exteraSquad/exteraGram, GPL-3.0.
 */
public class TelegyouPluginsFragment extends TelegyouPage {

    private static final int PICK = 7311;
    private static final ExecutorService iconLoader = Executors.newFixedThreadPool(2, r -> new Thread(r, "telegyou-plugin-icons"));
    private static final LruCache<String, Bitmap> iconCache = new LruCache<String, Bitmap>(12 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) { return value.getByteCount(); }
    };

    private boolean betaShown;

    @Override
    public void onResume() {
        super.onResume();
        refreshPlugins();
        if (!betaShown) {
            betaShown = true;
            TelegyouNotice.pluginsBeta(this);
        }
    }

    @Override
    protected String pageTitle() {
        return "Плагины";
    }

    private void add(LinearLayout list, View v, int topDp) {
        LinearLayout.LayoutParams p = TelegyouUi.matchWrap();
        p.topMargin = TelegyouUi.dp(topDp);
        list.addView(v, p);
    }

    private void toast(String s) {
        try {
            Toast.makeText(getParentActivity(), s, Toast.LENGTH_LONG).show();
        } catch (Throwable ignored) {
        }
    }

    private View pluginIcon(Context c, TelegyouPlugins.Info plugin, int sizeDp) {
        FrameLayout frame = new FrameLayout(c);
        int size = TelegyouUi.dp(sizeDp);
        frame.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        View fallback = TelegyouUi.iconBox(c, TelegyouUi.PLUGIN, sizeDp);
        frame.addView(fallback, new FrameLayout.LayoutParams(size, size));
        String source = plugin.icon == null ? "" : plugin.icon.trim();
        if (source.isEmpty()) return frame;
        String cacheKey = (source.startsWith("https://") || source.startsWith("data:image/"))
                ? source : plugin.file + "|" + source;

        ImageView image = new ImageView(c);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(0xFF342C48);
        shape.setCornerRadius(TelegyouUi.dp(12));
        image.setBackground(shape);
        image.setClipToOutline(true);
        image.setTag(source);
        frame.addView(image, new FrameLayout.LayoutParams(size, size));
        Bitmap cached = iconCache.get(cacheKey);
        if (cached != null) {
            image.setImageBitmap(cached);
            fallback.setVisibility(View.GONE);
            return frame;
        }
        iconLoader.execute(() -> {
            Bitmap bitmap = loadPluginIcon(source, plugin.file);
            if (bitmap == null) return;
            iconCache.put(cacheKey, bitmap);
            AndroidUtilities.runOnUIThread(() -> {
                if (image.getTag() == source) {
                    image.setImageBitmap(bitmap);
                    fallback.setVisibility(View.GONE);
                }
            });
        });
        return frame;
    }

    private Bitmap loadPluginIcon(String source, String pluginFile) {
        try {
            byte[] data;
            if (source.startsWith("data:image/") && source.length() <= 90000) {
                int comma = source.indexOf(',');
                if (comma < 0 || !source.substring(0, comma).endsWith(";base64")) return null;
                data = Base64.decode(source.substring(comma + 1), Base64.DEFAULT);
            } else if (source.startsWith("https://")) {
                HttpURLConnection connection = (HttpURLConnection) new URL(source).openConnection();
                connection.setConnectTimeout(3000);
                connection.setReadTimeout(3000);
                connection.setInstanceFollowRedirects(false);
                connection.setRequestProperty("Accept", "image/png,image/jpeg,image/webp,image/gif");
                try {
                    int status = connection.getResponseCode();
                    int length = connection.getContentLength();
                    if (status != HttpURLConnection.HTTP_OK || (length > 1024 * 1024)) return null;
                    data = readBounded(connection.getInputStream(), 1024 * 1024);
                } finally {
                    connection.disconnect();
                }
            } else {
                File installed = new File(TelegyouPlugins.folder(), pluginFile);
                File root = (installed.isDirectory() ? installed : installed.getParentFile()).getCanonicalFile();
                File local = new File(root, source).getCanonicalFile();
                if (!local.getPath().startsWith(root.getPath() + File.separator) || !local.isFile() || local.length() > 1024 * 1024) return null;
                java.io.FileInputStream in = new java.io.FileInputStream(local);
                try { data = readBounded(in, 1024 * 1024); } finally { in.close(); }
            }
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0 || bounds.outWidth > 4096 || bounds.outHeight > 4096) return null;
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = Math.max(1, Math.max(bounds.outWidth, bounds.outHeight) / 256);
            return BitmapFactory.decodeByteArray(data, 0, data.length, options);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private byte[] readBounded(InputStream input, int maxBytes) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (output.size() + count > maxBytes) return null;
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }

    public void refreshPlugins() {
        if (list != null && getParentActivity() != null) rebuild();
    }

    private void reload() {
        TelegyouPlugins.reloadAsync(null);
        rebuild();
    }

    private void pickFile() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, PICK);
        } catch (Throwable t) {
            toast("Не удалось открыть выбор файла");
        }
    }

    private void askUrl() {
        final Context c = getParentActivity();
        if (c == null) {
            return;
        }
        final android.widget.EditText e = new android.widget.EditText(c);
        e.setHint("https://…/plugin.plugin");
        e.setSingleLine(true);
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        e.setTextColor(org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_dialogTextBlack));
        e.setHintTextColor(org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_dialogTextHint));
        try {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence clip = cm.getPrimaryClip().getItemAt(0).getText();
                if (clip != null && clip.toString().trim().startsWith("http")) {
                    e.setText(clip.toString().trim());
                }
            }
        } catch (Throwable ignored) {
        }
        LinearLayout box = new LinearLayout(c);
        box.setPadding(TelegyouUi.dp(22), TelegyouUi.dp(4), TelegyouUi.dp(22), 0);
        box.addView(e, TelegyouUi.matchWrap());
        org.telegram.ui.ActionBar.AlertDialog.Builder b = new org.telegram.ui.ActionBar.AlertDialog.Builder(c);
        b.setTitle("Установить по ссылке");
        b.setMessage("Вставьте прямую ссылку на файл .plugin, .py, .elyx, .eaf или .zip (до 8 МБ). Ссылки GitHub тоже подходят.");
        b.setView(box);
        b.setPositiveButton("Установить", new org.telegram.ui.ActionBar.AlertDialog.OnButtonClickListener() {
            @Override
            public void onClick(org.telegram.ui.ActionBar.AlertDialog d, int w) {
                String u = e.getText().toString().trim();
                if (u.length() == 0) {
                    return;
                }
                if (!TelegyouPlugins.masterOn()) {
                    TelegyouPlugins.setMaster(true);
                }
                toast("Скачиваю…");
                TelegyouPlugins.installFromUrl(getParentActivity(), u, new Runnable() {
                    @Override
                    public void run() {
                        rebuild();
                    }
                });
            }
        });
        b.setNegativeButton("Отмена", null);
        showDialog(b.create());
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        if (requestCode != PICK || resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        String name = TelegyouPlugins.install(getParentActivity(), uri);
        if (name == null) {
            toast("Нужен файл .plugin, .py, .elyx, .eaf или .zip (до 8 МБ)");
            return;
        }
        if (!TelegyouPlugins.masterOn()) {
            TelegyouPlugins.setMaster(true);
        }
        TelegyouPlugins.reloadAsync(() -> {
            if (getParentActivity() != null) TelegyouPlugins.showInstallResult(getParentActivity(), name);
        });
        rebuild();
    }

    /** Предупреждение про дизайн с тумблером (показывается при включении плагинов). */
    private void showDesignWarning(Context c) {
        org.telegram.ui.Cells.TextCheckCell cell = new org.telegram.ui.Cells.TextCheckCell(c);
        cell.setTextAndCheck("Дизайн Telegyou", org.telegram.messenger.TelegyouExpressive.design(), false);
        cell.setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
                boolean now = !cell.isChecked();
                cell.setChecked(now);
                org.telegram.messenger.TelegyouExpressive.setDesign(now);
            }
        });
        org.telegram.ui.ActionBar.AlertDialog.Builder b = new org.telegram.ui.ActionBar.AlertDialog.Builder(c);
        b.setTitle("Плагины включены");
        b.setMessage("Плагины — это разработка команды exteraGram (exteraSquad). Формат и часть базового API поддерживаются; совместимость зависит от API, используемых конкретным плагином.\n\nНекоторые плагины могут конфликтовать с нашим дизайном интерфейса. Вы можете отключить наш вид дизайна в любой момент в настройках мода.");
        b.setView(cell);
        b.setPositiveButton("OK", null);
        showDialog(b.create());
        TelegyouPlugins.setWarned();
    }

    /** Цветной статус-чип движка. */
    private View statusChip(Context c, String text, int color) {
        TextView t = TelegyouUi.text(c, text, 13.5f, color, true);
        t.setPadding(TelegyouUi.dp(14), TelegyouUi.dp(9), TelegyouUi.dp(14), TelegyouUi.dp(9));
        t.setBackground(TelegyouUi.round(TelegyouUi.withAlpha(color, 38), 16));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        t.setLayoutParams(p);
        return t;
    }

    @Override
    protected void build(final Context c, LinearLayout list) {
        // ---- шапка
        LinearLayout hero = new LinearLayout(c);
        hero.setOrientation(LinearLayout.HORIZONTAL);
        hero.setGravity(android.view.Gravity.CENTER_VERTICAL);
        hero.setPadding(TelegyouUi.dp(20), TelegyouUi.dp(20), TelegyouUi.dp(20), TelegyouUi.dp(20));
        hero.setBackground(TelegyouUi.glass(28));
        hero.addView(TelegyouUi.iconBox(c, TelegyouUi.PLUGIN, 52));
        LinearLayout heroText = new LinearLayout(c);
        heroText.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams htp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        htp.leftMargin = TelegyouUi.dp(16);
        TextView heroTitle = TelegyouUi.text(c, "Плагины", 21, Color.WHITE, true);
        heroText.addView(heroTitle);
        TextView heroSub = TelegyouUi.text(c, "exteraGram · GPL-3.0 · открытый код", 13.5f, 0x99FFFFFF, false);
        LinearLayout.LayoutParams hsp = TelegyouUi.matchWrap();
        hsp.topMargin = TelegyouUi.dp(4);
        heroText.addView(heroSub, hsp);
        hero.addView(heroText, htp);
        add(list, hero, 2);

        LinearLayout master = TelegyouUi.card(c);
        master.addView(new TelegyouUi.SwitchRow(c, "Плагины включены", TelegyouPlugins.masterOn() ? "Выключите, чтобы ни один плагин не запускался" : "Сейчас выключены. Включите, чтобы плагины заработали", TelegyouPlugins.masterOn(), new TelegyouUi.OnBool() {
            @Override
            public void on(boolean v) {
                TelegyouPlugins.setMaster(v);
                if (v) {
                    showDesignWarning(c);
                }
                reload();
            }
        }), TelegyouUi.matchWrap());
        master.addView(TelegyouUi.divider(c));
        master.addView(new TelegyouUi.SwitchRow(c, "Безопасный режим",
                TelegyouPlugins.safeMode() ? "Плагины и их настройки сохранены. Выключите режим, чтобы попробовать запуск снова."
                        : "При сбое движка плагины будут остановлены до ручного выхода из режима.",
                TelegyouPlugins.safeMode(), new TelegyouUi.OnBool() {
            @Override
            public void on(boolean enabled) {
                TelegyouPlugins.setSafeMode(enabled);
                reload();
            }
        }), TelegyouUi.matchWrap());
        add(list, master, 16);
        master.addView(TelegyouUi.divider(c));
        master.addView(TelegyouUi.arrowRow(c, "Каталог плагинов", "Kangel Plugins-Store · каталог плагинов", () -> {
            try {
                Class.forName("org.telegram.messenger.TelegyouCatalog").getMethod("open", Activity.class)
                    .invoke(null, getParentActivity());
            } catch (Exception failure) {
                org.telegram.messenger.FileLog.e(failure);
                toast("Каталог недоступен");
            }
        }));
        LinearLayout top = TelegyouUi.card(c);
        try {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence clip = cm.getPrimaryClip().getItemAt(0).getText();
                if (clip != null) {
                    final String clipUrl = clip.toString().trim();
                    String lowerClip = clipUrl.toLowerCase(java.util.Locale.ROOT);
                    if ((lowerClip.startsWith("http://") || lowerClip.startsWith("https://"))
                            && (lowerClip.contains(".plugin") || lowerClip.contains(".py") || lowerClip.contains(".elyx") || lowerClip.contains(".eaf") || lowerClip.contains(".zip") || lowerClip.contains("github.com"))) {
                        top.addView(TelegyouUi.arrowRow(c, "Установить из буфера обмена", clipUrl.length() > 42 ? clipUrl.substring(0, 42) + "…" : clipUrl, new TelegyouUi.OnClick() {
                            @Override
                            public void run() {
                                if (!TelegyouPlugins.masterOn()) {
                                    TelegyouPlugins.setMaster(true);
                                }
                                toast("Скачиваю…");
                                TelegyouPlugins.installFromUrl(getParentActivity(), clipUrl, new Runnable() {
                                    @Override
                                    public void run() {
                                        rebuild();
                                    }
                                });
                            }
                        }), TelegyouUi.matchWrap());
                        top.addView(TelegyouUi.divider(c));
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        top.addView(TelegyouUi.arrowRow(c, "Установить из файла", ".plugin .py .elyx .eaf .zip", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                pickFile();
            }
        }), TelegyouUi.matchWrap());
        top.addView(TelegyouUi.divider(c));
        top.addView(TelegyouUi.arrowRow(c, "Установить по ссылке", "GitHub, прямая ссылка", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                askUrl();
            }
        }), TelegyouUi.matchWrap());
        top.addView(TelegyouUi.divider(c));
        top.addView(TelegyouUi.arrowRow(c, "Перезапустить плагины", TelegyouPlugins.isLoading() ? "..." : "", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                reload();
            }
        }), TelegyouUi.matchWrap());
        top.addView(TelegyouUi.divider(c));
        top.addView(TelegyouUi.arrowRow(c, "Обновить интерфейс", "Применить изменения плагинов", () -> {
            if (getParentActivity() instanceof LaunchActivity && !TelegyouPlugins.isLoading()) {
                ((LaunchActivity) getParentActivity()).rebuildAllFragments(true);
            }
        }));
        top.addView(TelegyouUi.divider(c));
        top.addView(TelegyouUi.arrowRow(c, "Проверить перехват Java", "exteraHook", () -> {
            if (!TelegyouPlugins.canRun()) {
                toast("Включите плагины и отключите безопасный режим");
                return;
            }
            TelegyouPlugins.probeHook(detail -> {
                if (getParentActivity() == null || fragmentView == null || !fragmentView.isShown()) return;
                showDialog(new org.telegram.ui.ActionBar.AlertDialog.Builder(getParentActivity())
                    .setTitle("exteraHook")
                    .setMessage(detail.isEmpty() ? "Перехват Java и его отключение работают" : detail)
                    .setPositiveButton("OK", null).create());
            });
        }));
        top.addView(TelegyouUi.divider(c));
        top.addView(TelegyouUi.arrowRow(c, "Журнал плагинов", "", () -> {
            String log = TelegyouPlugins.logs();
            showDialog(new org.telegram.ui.ActionBar.AlertDialog.Builder(getParentActivity())
                .setTitle("Журнал плагинов")
                .setMessage(log.isEmpty() ? "Записей пока нет" : log.substring(Math.max(0, log.length() - 16000)))
                .setPositiveButton("OK", null).create());
        }));
        add(list, top, 10);

        String state;
        int stateColor;
        if (TelegyouPlugins.isLoading()) {
            state = "Загрузка Python…";
            stateColor = 0xFFFFC14D;
        } else if (TelegyouPlugins.lastError().length() > 0) {
            state = "Ошибка движка: " + TelegyouPlugins.lastError();
            stateColor = 0xFFFF6B6B;
        } else if (TelegyouPlugins.engine().length() > 0) {
            state = "Движок: " + TelegyouPlugins.engine();
            stateColor = 0xFF6EDB8F;
        } else {
            state = "Движок ещё не запускался";
            stateColor = 0x99FFFFFF;
        }
        add(list, statusChip(c, state, stateColor), 12);

        ArrayList<TelegyouPlugins.Info> items = TelegyouPlugins.getList();
        add(list, TelegyouUi.section(c, "Установленные"), 18);
        if (items.isEmpty()) {
            add(list, TelegyouKit.empty(c, TelegyouUi.PLUGIN, "Пока пусто",
                    "Нажми «Установить из файла» или «Установить по ссылке». Подходят .plugin, .py, .elyx, .eaf и .zip"), 6);
        } else {
            for (int i = 0; i < items.size(); i++) {
                add(list, pluginCard(c, items.get(i)), 8);
            }
        }

        add(list, TelegyouUi.note(c, "Ставь плагины только от тех, кому доверяешь: плагин видит твои чаты. Файл .plugin можно установить и прямо из чата."), 18);

        LinearLayout credit = TelegyouUi.card(c);
        credit.addView(TelegyouUi.arrowRow(c, "Плагины — функция exteraGram", "exteraSquad", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                Browser.openUrl(getParentActivity(), "https://github.com/exteraSquad/exteraGram");
            }
        }), TelegyouUi.matchWrap());
        add(list, credit, 12);
        add(list, TelegyouUi.note(c, "Система плагинов — из exteraGram, GPL-3.0."), 6);
    }

    private final java.util.HashSet<String> expanded = new java.util.HashSet<>();

    private View pluginCard(final Context c, final TelegyouPlugins.Info p) {
        LinearLayout card = TelegyouUi.card(c);
        LinearLayout head0 = new LinearLayout(c);
        head0.setOrientation(LinearLayout.HORIZONTAL);
        head0.setGravity(android.view.Gravity.CENTER_VERTICAL);
        head0.setPadding(TelegyouUi.dp(16), TelegyouUi.dp(14), TelegyouUi.dp(16), 0);
        head0.addView(pluginIcon(c, p, 34));
        boolean failed = p.error != null && p.error.length() > 0;
        int badgeColor = failed ? 0xFFFF8A80 : (p.enabled ? 0xFF6EDB8F : 0x99FFFFFF);
        String badgeText = failed ? "Ошибка загрузки" : (p.enabled ? "Включён" : "Выключен");
        TextView badge = TelegyouUi.text(c, badgeText, 12, badgeColor, true);
        badge.setPadding(TelegyouUi.dp(10), TelegyouUi.dp(4), TelegyouUi.dp(10), TelegyouUi.dp(4));
        badge.setBackground(TelegyouUi.round(TelegyouUi.withAlpha(badgeColor, failed || p.enabled ? 38 : 24), 12));
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeLp.leftMargin = TelegyouUi.dp(12);
        head0.addView(badge, badgeLp);
        card.addView(head0, TelegyouUi.matchWrap());
        String head = (p.author.length() > 0 ? p.author : "") + (p.version.length() > 0 ? "  v" + p.version : "");
        card.addView(new TelegyouUi.SwitchRow(c, p.name, head, !TelegyouPlugins.isDisabled(p.id), new TelegyouUi.OnBool() {
            @Override
            public void on(boolean v) {
                TelegyouPlugins.setEnabled(p.id, v);
                reload();
            }
        }), TelegyouUi.matchWrap());
        LinearLayout info = new LinearLayout(c);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(TelegyouUi.dp(20), 0, TelegyouUi.dp(18), TelegyouUi.dp(12));
        if (p.error.length() > 0) {
            info.addView(TelegyouUi.text(c, "Ошибка: " + p.error, 13, 0xFFFF8A80, false));
        }
        if (p.description.length() > 0) {
            final boolean open = expanded.contains(p.file);
            android.widget.TextView d = TelegyouUi.text(c, p.description, 14, 0xCCFFFFFF, false);
            if (!open) {
                d.setMaxLines(2);
                d.setEllipsize(android.text.TextUtils.TruncateAt.END);
            }
            info.addView(d);
            if (p.description.length() > 80) {
                android.widget.TextView more = TelegyouUi.text(c, open ? "Свернуть" : "Подробнее", 13, org.telegram.messenger.TelegyouTheme.accent(), true);
                more.setPadding(0, TelegyouUi.dp(4), 0, 0);
                more.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (open) {
                            expanded.remove(p.file);
                        } else {
                            expanded.add(p.file);
                        }
                        rebuild();
                    }
                });
                info.addView(more);
            }
        }
        String src = TelegyouPlugins.source(p.file);
        long when = TelegyouPlugins.installedAt(p.file);
        String meta = "ID: " + p.id + "\n" + "Размер: " + TelegyouPlugins.sizeText(p.file)
                + (when > 0 ? "\n" + "Установлен: " + new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.getDefault()).format(new java.util.Date(when)) : "")
                + "\n" + "Откуда: " + (src.length() > 0 ? src : "Из файла")
                + "\n" + "Файл: " + p.file;
        android.widget.TextView m = TelegyouUi.text(c, meta, 12.5f, 0x99FFFFFF, false);
        m.setPadding(0, TelegyouUi.dp(8), 0, 0);
        info.addView(m);
        org.json.JSONObject status = TelegyouPlugins.pluginStatus(p.id);
        if (status.has("native")) {
            String stats = "Перехваты Java · " + status.optInt("native") + "    " + "События · "
                    + status.optInt("events") + "    " + "Меню · " + status.optInt("menus");
            info.addView(TelegyouUi.text(c, stats, 13, org.telegram.messenger.TelegyouTheme.accent(), true));
            if (!status.optString("warning").isEmpty()) {
                info.addView(TelegyouUi.text(c, status.optString("warning"), 13, 0xFFFF8A80, false));
            }
        }
        card.addView(info, TelegyouUi.matchWrap());
        card.addView(TelegyouUi.divider(c));
        LinearLayout btns = new LinearLayout(c);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setPadding(TelegyouUi.dp(14), TelegyouUi.dp(10), TelegyouUi.dp(14), TelegyouUi.dp(12));
        if (status.optBoolean("catalog")) {
            card.addView(TelegyouUi.arrowRow(c, "Каталог плагинов", p.name,
                    () -> TelegyouPlugins.managerAction(p.id, "catalog")));
        }
        if (status.optBoolean("updates")) {
            card.addView(TelegyouUi.arrowRow(c, "Обновления плагинов", p.name,
                    () -> TelegyouPlugins.managerAction(p.id, "updates")));
        }
        LinearLayout.LayoutParams settings = new LinearLayout.LayoutParams(-1, TelegyouUi.dp(50));
        settings.setMargins(TelegyouUi.dp(14), TelegyouUi.dp(10), TelegyouUi.dp(14), 0);
        card.addView(button(c, "Настройки", v -> {
            if (TelegyouPlugins.isLoading()) toast("Загрузка Python…");
            else if (TelegyouPlugins.safeMode()) toast("Сначала отключите безопасный режим");
            else if (!TelegyouPlugins.masterOn()) toast("Сначала включите плагины");
            else if (TelegyouPlugins.isDisabled(p.id)) toast("Сначала включите этот плагин");
            else if (!p.enabled) toast(p.error.isEmpty() ? "Перезапустите плагины" : p.error);
            else {
                com.exteragram.messenger.plugins.Plugin plugin =
                        com.exteragram.messenger.plugins.PluginsController.getInstance().getPlugin(p.id);
                if (plugin != null && plugin.isEnabled()) {
                    presentFragment(new com.exteragram.messenger.plugins.ui.PluginSettingsActivity(plugin));
                }
            }
        }), settings);
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, TelegyouUi.dp(48), 1f);
        btns.addView(button(c, "Поделиться", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TelegyouPlugins.share(getParentActivity(), p);
            }
        }), lp1);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, TelegyouUi.dp(48), 1f);
        lp2.leftMargin = TelegyouUi.dp(8);
        btns.addView(button(c, "Удалить", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                askDelete(p);
            }
        }), lp2);
        card.addView(btns, TelegyouUi.matchWrap());
        return card;
    }

    private static View button(Context c, String text, View.OnClickListener l) {
        boolean danger = "Удалить".equals(text);
        android.widget.TextView t = TelegyouUi.text(c, text, 14, danger ? 0xFFFF6B6B : org.telegram.messenger.TelegyouTheme.accent(), true);
        t.setGravity(android.view.Gravity.CENTER);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setPadding(TelegyouUi.dp(8), 0, TelegyouUi.dp(8), 0);
        t.setBackground(TelegyouUi.round(danger ? 0x1FFF6B6B : TelegyouUi.withAlpha(org.telegram.messenger.TelegyouTheme.accent(), 36), 25));
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TelegyouUi.tick(v);
                l.onClick(v);
            }
        });
        TelegyouUi.press(t);
        return t;
    }

    /** Страница настроек плагина (create_settings). */
    public static class Settings extends TelegyouPage {
        private final TelegyouPlugins.Info p;

        private final String path;
        private final String title;
        private String linkAlias;

        public Settings(TelegyouPlugins.Info p, String linkAlias) {
            this(p);
            this.linkAlias = linkAlias;
        }

        public void refreshSettings(String id) {
            if (p.id.equals(id) && list != null) rebuild();
        }

        public Settings(TelegyouPlugins.Info p) {
            this(p, "", p.name);
        }

        private Settings(TelegyouPlugins.Info p, String path, String title) {
            this.p = p;
            this.path = path;
            this.title = title;
        }

        @Override
        protected String pageTitle() {
            return title;
        }

        @Override
        protected void build(final Context c, LinearLayout list) {
            org.json.JSONArray a;
            try {
                a = new org.json.JSONArray(TelegyouPlugins.settingsJson(p.id, path));
            } catch (Throwable t) {
                a = new org.json.JSONArray();
            }
            if (a.length() == 0) {
                list.addView(TelegyouUi.note(c, "У этого плагина нет настроек."));
                return;
            }
            LinearLayout card = null;
            for (int i = 0; i < a.length(); i++) {
                final org.json.JSONObject o = a.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                String type = o.optString("type");
                if (linkAlias != null && linkAlias.equals(o.optString("link_alias")) && o.optBoolean("nested")) {
                    linkAlias = null;
                    String child = String.valueOf(o.optInt("i"));
                    list.post(() -> {
                        if (getParentActivity() != null) presentFragment(new Settings(p, child, o.optString("text")));
                    });
                }
                final String key = o.optString("key");
                if (!o.optBoolean("supported", true) && !"custom".equals(type)) {
                    list.addView(TelegyouUi.note(c, o.optString("reason", "Часть настроек этого типа недоступна.")));
                }
                if ("header".equals(type)) {
                    list.addView(TelegyouUi.section(c, o.optString("text")));
                    card = null;
                    continue;
                }
                if ("divider".equals(type)) {
                    if (o.optString("text").length() > 0) {
                        list.addView(TelegyouUi.note(c, o.optString("text")));
                    }
                    card = null;
                    continue;
                }
                if (card == null) {
                    card = TelegyouUi.card(c);
                    LinearLayout.LayoutParams lp = TelegyouUi.matchWrap();
                    lp.topMargin = TelegyouUi.dp(6);
                    list.addView(card, lp);
                } else {
                    card.addView(TelegyouUi.divider(c));
                }
                if ("switch".equals(type)) {
                    card.addView(new TelegyouUi.SwitchRow(c, o.optString("text"), o.optString("subtext"), o.optBoolean("value"), new TelegyouUi.OnBool() {
                        @Override
                        public void on(boolean v) {
                            TelegyouPlugins.setSetting(p.id, path, key, v ? "true" : "false");
                        }
                    }), TelegyouUi.matchWrap());
                } else if ("selector".equals(type)) {
                    final org.json.JSONArray items = o.optJSONArray("items");
                    final int cur = o.optInt("value", 0);
                    String val = items != null && cur >= 0 && cur < items.length() ? items.optString(cur) : "";
                    card.addView(TelegyouUi.arrowRow(c, o.optString("text"), val, new TelegyouUi.OnClick() {
                        @Override
                        public void run() {
                            if (items == null) {
                                return;
                            }
                            CharSequence[] arr = new CharSequence[items.length()];
                            for (int k = 0; k < arr.length; k++) {
                                arr[k] = items.optString(k);
                            }
                            org.telegram.ui.ActionBar.AlertDialog.Builder b = new org.telegram.ui.ActionBar.AlertDialog.Builder(getParentActivity());
                            b.setTitle(o.optString("text"));
                            b.setItems(arr, (dialog, which) -> {
                                TelegyouPlugins.setSetting(p.id, path, key, String.valueOf(which));
                                rebuild();
                            });
                            showDialog(b.create());
                        }
                    }));
                } else if ("custom".equals(type)) {
                    try {
                        Class<?> bridge = Class.forName("org.telegram.messenger.TelegyouPython");
                        View custom = (View) bridge.getMethod("custom", Context.class, String.class, String.class, int.class, Object.class)
                                .invoke(null, c, p.id, path, i, this);
                        if (custom != null) {
                            card.addView(custom, TelegyouUi.matchWrap());
                            continue;
                        }
                    } catch (Throwable failure) {
                        org.telegram.messenger.FileLog.e(failure);
                    }
                    String reason = o.optString("reason", "Пользовательский элемент интерфейса не поддерживается этим клиентом.");
                    card.addView(TelegyouUi.text(c, o.optString("text").length() > 0 ? o.optString("text") : "Пользовательский элемент", 14, 0xCCFFFFFF, false));
                    card.addView(TelegyouUi.text(c, reason, 12, 0xFFFFC66D, false));
                } else if ("input".equals(type)) {
                    final String val = o.optString("value");
                    card.addView(TelegyouUi.arrowRow(c, o.optString("text"), val.length() > 18 ? val.substring(0, 18) + "…" : val, new TelegyouUi.OnClick() {
                        @Override
                        public void run() {
                            final android.widget.EditText e = new android.widget.EditText(getParentActivity());
                            e.setText(val);
                            e.setHint(o.optString("text"));
                            if (o.optBoolean("multiline")) {
                                e.setSingleLine(false);
                                e.setMinLines(3);
                                e.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
                            }
                            int maxLength = o.optInt("max_length", 0);
                            if (maxLength > 0) {
                                e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(maxLength)});
                            }
                            org.telegram.ui.ActionBar.AlertDialog.Builder b = new org.telegram.ui.ActionBar.AlertDialog.Builder(getParentActivity());
                            b.setTitle(o.optString("text"));
                            b.setView(e);
                            b.setPositiveButton("OK", (dialog, which) -> {
                                TelegyouPlugins.setSetting(p.id, path, key, org.json.JSONObject.quote(e.getText().toString()));
                                rebuild();
                            });
                            b.setNegativeButton("Отмена", null);
                            showDialog(b.create());
                        }
                    }));
                } else {
                    final int idx = o.optInt("i");
                    if (o.optBoolean("nested")) {
                        String child = path.isEmpty() ? String.valueOf(idx) : path + "." + idx;
                        String label = o.optString("text");
                        card.addView(TelegyouUi.arrowRow(c, label, o.optString("subtext"),
                                () -> presentFragment(new Settings(p, child, label))));
                    } else if (o.optBoolean("clickable")) {
                        View row = TelegyouUi.arrowRow(c, o.optString("text"), o.optString("subtext"), () -> {});
                        row.setOnClickListener(v -> TelegyouPlugins.clickSetting(p.id, path, idx, v, false));
                        card.addView(row);
                    } else {
                        android.widget.TextView t = TelegyouUi.text(c, o.optString("text"), 15, o.optBoolean("red") ? 0xFFFF8A80 : 0xE6FFFFFF, false);
                        t.setPadding(TelegyouUi.dp(20), TelegyouUi.dp(14), TelegyouUi.dp(18), TelegyouUi.dp(14));
                        card.addView(t);
                    }
                }
                if (linkAlias != null && linkAlias.equals(o.optString("link_alias")) && card.getChildCount() > 0) {
                    linkAlias = null;
                    View target = card.getChildAt(card.getChildCount() - 1);
                    target.post(() -> target.requestRectangleOnScreen(new android.graphics.Rect(0,0,target.getWidth(),target.getHeight())));
                }
                if (o.optBoolean("has_long_click") && card.getChildCount() > 0) {
                    final int index = o.optInt("i");
                    card.getChildAt(card.getChildCount() - 1).setOnLongClickListener(v -> {
                        TelegyouPlugins.clickSetting(p.id, path, index, v, true);
                        return true;
                    });
                }
            }
        }
    }

    private void askDelete(final TelegyouPlugins.Info p) {
        try {
            org.telegram.ui.ActionBar.AlertDialog.Builder b = new org.telegram.ui.ActionBar.AlertDialog.Builder(getParentActivity());
            b.setTitle("Удалить плагин?");
            b.setMessage(p.name);
            b.setPositiveButton("Удалить", new org.telegram.ui.ActionBar.AlertDialog.OnButtonClickListener() {
                @Override
                public void onClick(org.telegram.ui.ActionBar.AlertDialog dialog, int which) {
                    TelegyouPlugins.delete(p.file);
                    reload();
                }
            });
            b.setNegativeButton("Отмена", null);
            showDialog(b.create());
        } catch (Throwable ignored) {
        }
    }
}
