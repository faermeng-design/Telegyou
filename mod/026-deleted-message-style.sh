#!/bin/bash
python3 - <<'PY'
import re

def to_ascii(s):
    out = []
    for ch in s:
        o = ord(ch)
        if o < 128:
            out.append(ch)
        elif o < 0x10000:
            out.append("\\u%04x" % o)
        else:
            o -= 0x10000
            out.append("\\u%04x\\u%04x" % (0xD800 + (o >> 10), 0xDC00 + (o & 0x3FF)))
    return "".join(out)

B = "TMessagesProj/src/main/java/org/telegram/"

# 1) Хранилище стиля удалённых сообщений
style = '''package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.style.ImageSpan;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

/** Telegyou: настройки вида удалённых сообщений. */
public class TelegyouStyle {

    public static boolean dimUsed = false;

    private static final String[] LABEL_TEXT = {
            "", "Удалено", "Удалено", "Удалено", "Изменено", "Скрыто"
    };
    private static final String[] LABEL_NAMES = {
            "Выключена", "Удалено", "Удалено (компактно)", "Удалено (кратко)", "Изменено", "Скрыто"
    };
    private static final float[] DIM = {1f, 0.85f, 0.7f, 0.5f};
    private static final String[] DIM_NAMES = {"Нет", "Слабое", "Среднее", "Сильное"};

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("telegyou_style", Context.MODE_PRIVATE);
    }

    private static int clamp(int v, int max) {
        return v < 0 ? 0 : (v >= max ? max - 1 : v);
    }

    public static int labelStyle() {
        try {
            return clamp(prefs().getInt("label", 1), LABEL_TEXT.length);
        } catch (Throwable t) {
            return 1;
        }
    }

    public static void setLabelStyle(int v) {
        try {
            prefs().edit().putInt("label", clamp(v, LABEL_TEXT.length)).apply();
        } catch (Throwable ignored) {
        }
    }

    public static String label() {
        return LABEL_TEXT[labelStyle()];
    }

    /** Inline SVG mark; text remains available for accessibility and as a renderer fallback. */
    public static CharSequence labelWithSvg(Context context) {
        String text = label();
        if (text.length() == 0 || context == null) {
            return text;
        }
        try {
            int style = labelStyle();
            String path = style == 4
                    ? "M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zm17.71-10.2c.39-.39.39-1.02 0-1.41l-2.34-2.34c-.39-.39-1.02-.39-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z"
                    : style == 5
                    ? "M12 5c-5 0-9 4-10 7 1 3 5 7 10 7s9-4 10-7c-1-3-5-7-10-7zm0 3a4 4 0 1 1 0 8 4 4 0 0 1 0-8zm-9 13L21 3l1.5 1.5L4.5 22.5z"
                    : "M9 3h6l1 2h4v2H4V5h4l1-2zm-3 6h12l-1 12H7L6 9zm3 2v7h2v-7H9zm4 0v7h2v-7h-2z";
            String svg = "<svg width=\"24\" height=\"24\" viewBox=\"0 0 24 24\"><path fill=\"#E1C7FF\" d=\"" + path + "\"/></svg>";
            Bitmap bitmap = TelegyouSvg.render(new ByteArrayInputStream(svg.getBytes(StandardCharsets.UTF_8)), 48);
            if (bitmap == null) {
                return text;
            }
            BitmapDrawable icon = new BitmapDrawable(context.getResources(), bitmap);
            int size = AndroidUtilities.dp(style == 1 ? 13 : style == 2 ? 11 : style == 3 ? 9 : 13);
            icon.setBounds(0, 0, size, size);
            SpannableStringBuilder result = new SpannableStringBuilder("\uFFFC " + text);
            result.setSpan(new ImageSpan(icon, ImageSpan.ALIGN_BOTTOM), 0, 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            return result;
        } catch (Throwable ignored) {
            return text;
        }
    }

    public static String labelName() {
        return LABEL_NAMES[labelStyle()];
    }

    public static String[] labelNames() {
        return LABEL_NAMES;
    }

    public static int dimLevel() {
        try {
            return clamp(prefs().getInt("dim", 0), DIM.length);
        } catch (Throwable t) {
            return 0;
        }
    }

    public static void setDimLevel(int v) {
        try {
            prefs().edit().putInt("dim", clamp(v, DIM.length)).apply();
        } catch (Throwable ignored) {
        }
    }

    public static float dim() {
        return DIM[dimLevel()];
    }

    public static String dimName() {
        return DIM_NAMES[dimLevel()];
    }

    public static String[] dimNames() {
        return DIM_NAMES;
    }
}
'''
open(B + "messenger/TelegyouStyle.java", "w", encoding="ascii").write(to_ascii(style))
print("Вид удалённых: хранилище стиля создано")

# 2) ChatMessageCell: пометка по выбранному стилю + затемнение
c = B + "ui/Cells/ChatMessageCell.java"
s = open(c, encoding="utf-8").read()
anchor = "timeTextWidth = timeWidth = (int) Math.ceil(Theme.chat_timePaint.measureText(currentTimeString, 0, currentTimeString == null ? 0 : currentTimeString.length()));"
if "TelegyouStyle.label()" in s:
    print("Вид удалённых: сообщение уже подключено")
elif s.count(anchor) != 1:
    print("WARNING: вид удалённых: место найдено раз:", s.count(anchor))
else:
    old = re.compile(r'try \{\n\s*if \(currentMessageObject != null && org\.telegram\.messenger\.GhostMode\.isDeleted\([^\n]*\n[^\n]*\n\s*\}\n\s*\} catch \(Throwable ignored\) \{\n\s*\}\n\s*(?=timeTextWidth = timeWidth)')
    s, removed = old.subn("", s, count=1)
    block = '''try {
            boolean telegyouDeleted = currentMessageObject != null && org.telegram.messenger.GhostMode.isDeleted(currentMessageObject.getChannelId(), currentMessageObject.getId());
            if (telegyouDeleted) {
                CharSequence telegyouLabel = org.telegram.messenger.TelegyouStyle.labelWithSvg(getContext());
                if (telegyouLabel.length() > 0) {
                    currentTimeString = TextUtils.concat(telegyouLabel, "  ", currentTimeString == null ? "" : currentTimeString);
                }
                float telegyouDim = org.telegram.messenger.TelegyouStyle.dim();
                if (telegyouDim < 1f) {
                    org.telegram.messenger.TelegyouStyle.dimUsed = true;
                }
                setAlpha(telegyouDim);
            } else if (org.telegram.messenger.TelegyouStyle.dimUsed) {
                setAlpha(1f);
            }
        } catch (Throwable ignored) {
        }
        '''
    s = s.replace(anchor, to_ascii(block) + anchor, 1)
    open(c, "w", encoding="utf-8").write(s)
    print("Вид удалённых: сообщение подключено (старый блок убран:", removed, ")")

# 3) Настройки: два пункта внутри "Сохранять удалённые"
f = B + "ui/TelegyouSettingsFragment.java"
try:
    t = open(f, encoding="ascii", errors="replace").read()
except FileNotFoundError:
    print("WARNING: страница настроек не найдена (нужен 012-settings-menu.sh)")
    raise SystemExit(0)
if "TelegyouStyle" in t:
    print("Вид удалённых: пункты в настройках уже есть")
else:
    a1 = "keepBody.addView(indented(context, burnCell), full());"
    a2 = "keepBody.addView(soon, full());"
    anchor = a1 if a1 in t else (a2 if a2 in t else None)
    if anchor is None:
        print("WARNING: вид удалённых: место в настройках не найдено")
    else:
        code = '''
        final org.telegram.ui.Cells.TextSettingsCell labelCell = new org.telegram.ui.Cells.TextSettingsCell(context);
        labelCell.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        labelCell.setTextAndValue("Пометка удалённых", org.telegram.messenger.TelegyouStyle.labelName(), true);
        labelCell.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                org.telegram.ui.ActionBar.AlertDialog.Builder b = new org.telegram.ui.ActionBar.AlertDialog.Builder(context);
                b.setTitle("Пометка удалённых");
                b.setItems(org.telegram.messenger.TelegyouStyle.labelNames(), (dlg, which) -> {
                    org.telegram.messenger.TelegyouStyle.setLabelStyle(which);
                    labelCell.setTextAndValue("Пометка удалённых", org.telegram.messenger.TelegyouStyle.labelName(), true);
                });
                b.show();
            }
        });
        LinearLayout labelWrap = new LinearLayout(context);
        labelWrap.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelLp.leftMargin = dp(18);
        labelWrap.addView(labelCell, labelLp);
        keepBody.addView(labelWrap, full());

        final org.telegram.ui.Cells.TextSettingsCell dimCell = new org.telegram.ui.Cells.TextSettingsCell(context);
        dimCell.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        dimCell.setTextAndValue("Затемнение удалённых", org.telegram.messenger.TelegyouStyle.dimName(), false);
        dimCell.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                org.telegram.ui.ActionBar.AlertDialog.Builder b = new org.telegram.ui.ActionBar.AlertDialog.Builder(context);
                b.setTitle("Затемнение удалённых");
                b.setItems(org.telegram.messenger.TelegyouStyle.dimNames(), (dlg, which) -> {
                    org.telegram.messenger.TelegyouStyle.setDimLevel(which);
                    dimCell.setTextAndValue("Затемнение удалённых", org.telegram.messenger.TelegyouStyle.dimName(), false);
                });
                b.show();
            }
        });
        LinearLayout dimWrap = new LinearLayout(context);
        dimWrap.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        LinearLayout.LayoutParams dimLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dimLp.leftMargin = dp(18);
        dimWrap.addView(dimCell, dimLp);
        keepBody.addView(dimWrap, full());'''
        t = t.replace(anchor, anchor + to_ascii(code), 1)
        open(f, "w", encoding="ascii").write(t)
        print("Вид удалённых: пункты в настройках добавлены")
PY
