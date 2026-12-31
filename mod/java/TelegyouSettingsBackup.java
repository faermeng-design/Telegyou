package org.telegram.ui;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.TelegyouFontFile;
import org.telegram.messenger.TelegyouIcons;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import java.io.*;
import java.util.*;
import static org.telegram.ui.TelegyouSettingsFormat.*;

final class TelegyouSettingsBackup {
    private static final int EXPORT = 27831, IMPORT = 27832;
    private final BaseFragment host;
    private final Context app = ApplicationLoader.applicationContext;
    private final File font = new File(app.getNoBackupFilesDir(), "telegyou-font");
    private volatile boolean disposed;
    private boolean busy;
    private int request, slot;
    private long user;

    TelegyouSettingsBackup(BaseFragment host) { this.host = host; }

    void dispose() { disposed = true; }

    private boolean active() {
        Activity a = host.getParentActivity();
        return !disposed && a != null && !a.isDestroyed() && !a.isFinishing();
    }

    private boolean sameAccount() {
        return !disposed && slot == UserConfig.selectedAccount && user != 0
                && user == UserConfig.getInstance(slot).getClientUserId();
    }

    void show() {
        if (!active() || busy || request != 0) return;
        host.showDialog(new AlertDialog.Builder(host.getParentActivity())
            .setTitle("Экспорт и импорт настроек")
            .setMessage("Общие настройки и параметры текущего аккаунта. Файл не зашифрован и может содержать шрифт, имя питомца и идентификаторы чатов для архива и гирлянд. Храните его у себя. Сессии, пароли, прокси и переписка не переносятся.")
            .setPositiveButton("Экспорт", (d, i) -> pick(EXPORT))
            .setNegativeButton("Импорт", (d, i) -> pick(IMPORT)).create());
    }

    private void pick(int action) {
        if (!active()) return;
        slot = host.getCurrentAccount();
        user = host.getUserConfig().getClientUserId();
        if (!sameAccount()) return;
        Intent intent = new Intent(action == EXPORT ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(action == EXPORT ? "application/octet-stream" : "*/*");
        if (action == EXPORT) intent.putExtra(Intent.EXTRA_TITLE,
                "Telegyou-" + new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date()) + ".tgy");
        request = action;
        try { host.startActivityForResult(intent, action); }
        catch (RuntimeException e) { request = 0; failed(); }
    }

    private void failed() {
        busy = false;
        if (active()) Toast.makeText(app, "Не удалось перенести настройки. Проверьте файл и доступ к хранилищу.", Toast.LENGTH_LONG).show();
    }

    void result(int code, int status, Intent data) {
        if (request == 0 || request != code) return;
        request = 0;
        if (status != Activity.RESULT_OK || !active()) return;
        Uri uri = data == null ? null : data.getData();
        if (uri == null || !"content".equals(uri.getScheme()) || !sameAccount()) { failed(); return; }
        busy = true;
        new Thread(() -> {
            File temp = null;
            try {
                if (!sameAccount()) throw new IOException();
                Map<String, Object> before = snapshot();
                if (code == EXPORT) {
                    try (OutputStream out = new BufferedOutputStream(app.getContentResolver().openOutputStream(uri, "wt"))) {
                        write(out, before, font, TelegyouFontFile.LIMIT);
                    }
                    AndroidUtilities.runOnUIThread(() -> {
                        busy = false;
                        if (active()) Toast.makeText(app, "Настройки экспортированы", Toast.LENGTH_SHORT).show();
                    });
                } else {
                    temp = File.createTempFile("settings-", ".tmp", font.getParentFile());
                    Map<String, Object> next;
                    try (InputStream in = new BufferedInputStream(app.getContentResolver().openInputStream(uri))) {
                        next = read(in, temp, TelegyouFontFile.LIMIT);
                    }
                    check(next, temp);
                    if (slot == 0) next.remove("@notify/pushService");
                    File staged = temp;
                    AndroidUtilities.runOnUIThread(() -> preview(before, next, staged));
                }
            } catch (Exception e) {
                if (temp != null) temp.delete();
                AndroidUtilities.runOnUIThread(this::failed);
            }
        }, "TelegyouSettingsIO").start();
    }

    private static void check(Map<String, Object> values, File staged) throws Exception {
        Integer icon = (Integer) values.get(ICON);
        if (icon == null || icon < 0 || icon >= TelegyouIcons.LIST.length
                || !values.containsKey("telegyou_font/name")) throw new IOException();
        if (staged.length() > 0 && !TelegyouFontFile.valid(staged, "font.ttf")) throw new IOException();
        String garlands = (String) values.get("telegyou_garlands/items");
        if (garlands == null) return;
        // Only a flat array of objects is written by TelegyouGarland.
        if (!garlands.startsWith("[") || !garlands.endsWith("]") || garlands.indexOf('[', 1) >= 0
                || garlands.indexOf(']') != garlands.length() - 1 || garlands.contains("\\")) throw new IOException();
        int depth = 0;
        for (char c : garlands.toCharArray()) {
            if (c == '{') depth++;
            if (c == '}') depth--;
            if (depth < 0 || depth > 1) throw new IOException();
        }
        JSONArray items = new JSONArray(garlands);
        if (items.length() > 512) throw new IOException();
        for (int i = 0; i < items.length(); i++) {
            JSONObject obj = items.getJSONObject(i);
            for (String k : new String[]{"x1", "x2", "y1", "y2", "sag"}) {
                double v = obj.getDouble(k);
                if (!(v >= -2 && v <= 3)) throw new IOException();
            }
            int p = obj.optInt("p", -1);
            if (p < -1 || p >= TelegyouGarland.PALETTE_NAMES.length) throw new IOException();
        }
    }

    private Map<String, Object> snapshot() {
        Map<String, Object> values = new LinkedHashMap<>();
        Map<String, Map<String, ?>> cache = new HashMap<>();
        for (String field : fields.keySet()) {
            if (ICON.equals(field)) {
                values.put(field, TelegyouIconFragment.currentIndex(app));
                continue;
            }
            if (!applies(field, slot)) {
                values.put(field, values.get("Notifications/pushService"));
                continue;
            }
            String group = group(field, slot);
            if (group.equals("userconfing")) {
                // Read only cache retention choices, never enumerate account data.
                SharedPreferences retention = app.getSharedPreferences(group, 0);
                String key = field.substring(field.indexOf('/') + 1);
                values.put(field, retention.contains(key) ? retention.getInt(key, 0) : null);
                continue;
            }
            if (!cache.containsKey(group)) cache.put(group, app.getSharedPreferences(group, 0).getAll());
            values.put(field, cache.get(group).get(field.substring(field.indexOf('/') + 1)));
        }
        return values;
    }

    private void preview(Map<String, Object> before, Map<String, Object> next, File staged) {
        if (!active() || !sameAccount()) { staged.delete(); failed(); return; }
        int mod = 0, telegram = 0, defaults = 0;
        for (String field : next.keySet()) {
            if (Objects.equals(before.get(field), next.get(field))) continue;
            if (field.startsWith("telegyou")) mod++; else telegram++;
            if (next.get(field) == null) defaults++;
        }
        boolean[] accepted = {false};
        AlertDialog dialog = new AlertDialog.Builder(host.getParentActivity())
                .setTitle("Восстановить настройки?")
                .setMessage("Изменения параметров" + "\nTelegyou · " + mod + "\nTelegram · " + telegram
                        + "\n" + "Из них сбросов к исходным значениям" + " · " + defaults
                        + "\n" + (staged.length() > 0 ? "Шрифт из копии" : "Стандартный шрифт")
                        + "\n\n" + "Общие настройки затронут все аккаунты. Проверьте источник файла. Импорт может изменить приватность мода и уведомления.")
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Восстановить", (d, i) -> {
                    accepted[0] = true;
                    new Thread(() -> restore(next, staged), "TelegyouSettingsRestore").start();
                }).create();
        if (host.showDialog(dialog, d -> {
            if (!accepted[0]) { staged.delete(); busy = false; }
        }) == null) { staged.delete(); busy = false; }
    }

    private void restore(Map<String, Object> next, File staged) {
        try {
            if (!sameAccount()) throw new IOException();
            Map<String, Object> previous = snapshot();
            try {
                persist(next, previous, false);
                if (!sameAccount()) throw new IOException();
                if (staged.length() > 0) android.system.Os.rename(staged.getPath(), font.getPath());
                else if (font.exists() && !font.delete()) throw new IOException();
            } catch (Exception e) {
                persist(previous, next, true);
                throw e;
            }
            if (!Objects.equals(next.get(ICON), previous.get(ICON))) TelegyouIconFragment.apply(app, (Integer) next.get(ICON));
            AndroidUtilities.runOnUIThread(() -> {
                busy = false;
                if (active()) host.showDialog(new AlertDialog.Builder(host.getParentActivity())
                        .setTitle("Настройки восстановлены")
                        .setMessage("Полностью закройте и снова откройте приложение, чтобы применить все изменения.")
                        .setPositiveButton("Понятно", null).create());
            });
        } catch (Exception e) {
            AndroidUtilities.runOnUIThread(this::failed);
        } finally { staged.delete(); }
    }

    @SuppressWarnings("unchecked")
    private void persist(Map<String, Object> values, Map<String, Object> other, boolean rollback) throws IOException {
        Map<String, SharedPreferences.Editor> edits = new LinkedHashMap<>();
        for (String field : values.keySet()) {
            Object v = values.get(field);
            if (!applies(field, slot) || ICON.equals(field) || !other.containsKey(field) || Objects.equals(v, other.get(field))) continue;
            String group = group(field, slot);
            if (!edits.containsKey(group)) edits.put(group, app.getSharedPreferences(group, 0).edit());
            SharedPreferences.Editor e = edits.get(group);
            String k = field.substring(field.indexOf('/') + 1);
            if (v == null) e.remove(k);
            else if (v instanceof Integer) e.putInt(k, (Integer) v);
            else if (v instanceof Long) e.putLong(k, (Long) v);
            else if (v instanceof Boolean) e.putBoolean(k, (Boolean) v);
            else if (v instanceof Float) e.putFloat(k, (Float) v);
            else if (v instanceof Set) e.putStringSet(k, (Set<String>) v);
            else if (v instanceof String) e.putString(k, (String) v);
        }
        for (SharedPreferences.Editor e : edits.values()) {
            if (!rollback && !sameAccount()) throw new IOException();
            if (!e.commit() && !rollback) throw new IOException();
        }
    }
}
