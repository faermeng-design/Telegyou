#!/bin/bash
# Final TelegyouStyle patch: 028 replaces the style class created by 026.
set -e
python3 - <<'PY'
import re
from pathlib import Path

p = Path("TMessagesProj/src/main/java/org/telegram/messenger/TelegyouStyle.java")
s = p.read_text(encoding="utf-8")
if "labelWithSvg(Context context)" in s:
    print("099: TelegyouStyle SVG labels already installed")
    raise SystemExit(0)

import_anchor = "import android.content.SharedPreferences;"
imports = """import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.style.ImageSpan;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;"""
if s.count(import_anchor) != 1:
    raise SystemExit("099: TelegyouStyle import anchor not unique")
s = s.replace(import_anchor, imports, 1)

label_table = '''    private static final String[] LABEL_TEXT = {
            "", "Удалено", "Удалено", "Скрыто", "Недоступно", "Удалено", "Исчезло",
            "Удалено", "Не найдено", "Важно", "Изменено", "Удалено", "Пусто"
    };
    private static final String[] LABEL_NAMES = {
            "Выкл", "Корзина", "Компактная корзина", "Метка-призрак", "Запрещено",
            "Крест", "Исчезло", "Огонёк", "Пустота", "Внимание", "Изменено", "Стереть", "Пустая метка"
    };'''
s, count = re.subn(r'    private static final String\[\] LABEL_TEXT = \{.*?\n    \};', label_table, s, count=1, flags=re.S)
if count != 1:
    raise SystemExit("099: TelegyouStyle LABEL_TEXT table not found")

names_methods = '''    public static String labelName() {
        return LABEL_NAMES[labelStyle()];
    }

    public static String[] labelNames() {
        return LABEL_NAMES.clone();
    }'''
s, count = re.subn(r'    public static String labelName\(\) \{.*?\n    \}\n\n    public static String\[\] labelNames\(\) \{.*?\n    \}', names_methods, s, count=1, flags=re.S)
if count != 1:
    raise SystemExit("099: TelegyouStyle label name methods not found")

svg_method = r'''    private static final android.util.SparseArray<Bitmap> icons = new android.util.SparseArray<>();
    public static String label() {
        return LABEL_TEXT[labelStyle()];
    }

    /** Vector mark, with no emoji-font dependency and no profile/network side effects. */
    public static CharSequence labelWithSvg(Context context) {
        final int style = labelStyle();
        final String text = label();
        if (style == 0 || context == null) {
            return text;
        }
        try {
            final String path;
            if (style == 4) {
                path = "M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20zm0 3a7 7 0 1 1 0 14 7 7 0 0 1 0-14zm-4 6h8v2H8z";
            } else if (style == 5 || style == 10) {
                path = "M5 7L7 5L12 10L17 5L19 7L14 12L19 17L17 19L12 14L7 19L5 17L10 12Z";
            } else if (style == 9) {
                path = "M12 3L1.8 21h20.4L12 3zm0 5 6 11H6l6-11zm-1 3v4h2v-4h-2zm0 5v2h2v-2h-2z";
            } else if (style == 11) {
                path = "M3 12l8-8v5h10v6H11v5l-8-8z";
            } else if (style == 12 || style == 8) {
                path = "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zm0 3a6 6 0 1 1 0 12 6 6 0 0 1 0-12z";
            } else if (style == 7) {
                path = "M13 2c1 5-3 6-1 9 1-2 3-3 4-5 3 4 5 8 3 12-2 5-10 6-14 2-4-4-2-10 3-14 0 4 1 5 2 6 1-4 1-7 3-10z";
            } else {
                path = "M9 3h6l1 2h4v2H4V5h4l1-2zm-3 6h12l-1 12H7L6 9zm3 2v7h2v-7H9zm4 0v7h2v-7h-2z";
            }
            String svg = "<svg width=\"24\" height=\"24\" viewBox=\"0 0 24 24\"><path fill=\"#E1C7FF\" d=\"" + path + "\"/></svg>";
            Bitmap bitmap;
            synchronized (icons) {
                bitmap = icons.get(style);
                if (bitmap == null) {
                    bitmap = TelegyouSvg.render(new ByteArrayInputStream(svg.getBytes(StandardCharsets.UTF_8)), 48);
                    if (bitmap != null) icons.put(style,bitmap);
                }
            }
            if (bitmap == null) {
                return text;
            }
            BitmapDrawable icon = new BitmapDrawable(context.getResources(), bitmap);
            int size = AndroidUtilities.dp(style == 2 ? 11 : style == 3 ? 9 : 13);
            icon.setBounds(0, 0, size, size);
            SpannableStringBuilder result = new SpannableStringBuilder("\uFFFC " + text);
            result.setSpan(new ImageSpan(icon, ImageSpan.ALIGN_BOTTOM), 0, 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            return result;
        } catch (Throwable ignored) {
            return text;
        }
    }'''
label_anchor = '''    public static String label() {
        return LABEL_TEXT[labelStyle()];
    }'''
if s.count(label_anchor) != 1:
    raise SystemExit("099: TelegyouStyle label() anchor not unique")
s = s.replace(label_anchor, svg_method, 1)
p.write_text(s, encoding="utf-8")
print("099: final TelegyouStyle now has SVG labels and non-emoji text")
PY
