package org.telegram.messenger;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import org.telegram.ui.ActionBar.Theme;

public final class TelegyouFont {
    private static final String PREF = "telegyou_font";
    private static volatile TelegyouFont current;
    private final Typeface regular, bold;
    private final String name;

    private TelegyouFont(Typeface face, String label) {
        regular = face;
        bold = face == null ? null : Typeface.create(face, Typeface.BOLD);
        name = label;
    }

    private static File file(Context context) {
        return new File(context.getNoBackupFilesDir(), "telegyou-font");
    }

    private static Typeface load(File source) {
        if (Build.VERSION.SDK_INT >= 26) {
            return new Typeface.Builder(source).setTtcIndex(0).build();
        }
        return Typeface.createFromFile(source);
    }

    private static TelegyouFont get() {
        TelegyouFont font = current;
        if (font != null) return font;
        synchronized (TelegyouFont.class) {
            if (current != null) return current;
            Context ctx = ApplicationLoader.applicationContext;
            if (ctx == null) return new TelegyouFont(null, "");
            try {
                File source = file(ctx);
                if (source.isFile()) {
                    Typeface face = load(source);
                    if (face != null) return current = new TelegyouFont(face,
                            ctx.getSharedPreferences(PREF, 0).getString("name", "Telegyou"));
                }
            } catch (RuntimeException ignored) {
                // Keep the default font after a platform or file format change.
            }
            return current = new TelegyouFont(null, "");
        }
    }

    public static Typeface regular() { return get().regular; }
    public static Typeface bold() { return get().bold; }
    public static String name() { return get().name; }

    // Called on the serial background queue. A null URI explicitly resets the font.
    public static boolean change(Uri uri) {
        Context ctx = ApplicationLoader.applicationContext;
        File temp = null;
        try {
            File target = file(ctx);
            TelegyouFont next;
            if (uri == null) {
                if (target.exists() && !target.delete()) return false;
                next = new TelegyouFont(null, "");
            } else {
                if (!"content".equals(uri.getScheme())) return false;
                String label;
                try (Cursor cursor = ctx.getContentResolver().query(uri,
                        new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                    if (cursor == null || !cursor.moveToFirst() || cursor.isNull(0)) return false;
                    label = cursor.getString(0);
                }
                temp = File.createTempFile("font-", ".tmp", target.getParentFile());
                try (InputStream input = ctx.getContentResolver().openInputStream(uri);
                     FileOutputStream output = new FileOutputStream(temp)) {
                    if (input == null) return false;
                    byte[] buffer = new byte[32768];
                    int total = 0;
                    for (int n; (n = input.read(buffer)) != -1;) {
                        total += n;
                        if (total > TelegyouFontFile.LIMIT) return false;
                        output.write(buffer, 0, n);
                    }
                }
                if (!TelegyouFontFile.valid(temp, label)) return false;
                Typeface face = load(temp);
                if (face == null) return false;
                next = new TelegyouFont(face, label);
                android.system.Os.rename(temp.getPath(), target.getPath());
            }
            current = next;
            ctx.getSharedPreferences(PREF, 0).edit().putString("name", next.name).apply();
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            if (temp != null) temp.delete();
        }
    }

    public static int version() { return System.identityHashCode(get()); }

    public static android.webkit.WebResourceResponse webFont() {
        try {
            android.webkit.WebResourceResponse response = new android.webkit.WebResourceResponse(
                    "application/octet-stream", null, new java.io.FileInputStream(file(ApplicationLoader.applicationContext)));
            java.util.Map<String, String> headers = new java.util.HashMap<>();
            headers.put("Access-Control-Allow-Origin", "null");
            headers.put("Cache-Control", "no-store");
            response.setResponseHeaders(headers);
            return response;
        } catch (java.io.IOException ignored) {
            return new android.webkit.WebResourceResponse("text/plain", "UTF-8", null);
        }
    }

    public static void refresh() {
        AndroidUtilities.mediumTypeface = null;
        if (Theme.chat_msgTextPaint != null) Theme.chat_msgTextPaint.setTypeface(regular());
        if (Theme.dialogs_messagePaint != null) {
            for (android.graphics.Paint p : Theme.dialogs_messagePaint) if (p != null) p.setTypeface(regular());
        }
        if (Theme.dialogs_namePaint != null) {
            for (android.graphics.Paint p : Theme.dialogs_namePaint) if (p != null) p.setTypeface(AndroidUtilities.bold());
        }
    }
}
