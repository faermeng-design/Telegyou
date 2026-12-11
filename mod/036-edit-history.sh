#!/bin/bash
python3 - <<'PY'
import os, glob

# ===== 1) Одинаковый размер бейджей =====
p = "TMessagesProj/src/main/java/org/telegram/messenger/BadgeManager.java"
s = open(p, encoding="utf-8", errors="replace").read()
changed = False

if "size * 1.3f" in s:
    s = s.replace("size * 1.3f", "size * 1.0f", 1)
    changed = True
    print("zz-fix2: размер значка уменьшен до размера текста")
else:
    print("zz-fix2: множитель 1.3f не найден (уже изменён?)")

if "normalizeBadge" in s:
    print("zz-fix2: normalizeBadge уже есть")
elif "decodeBadge(f)" not in s:
    print("WARNING zz-fix2: decodeBadge(f) не найден")
else:
    s = s.replace("decodeBadge(f)", "normalizeBadge(decodeBadge(f))", 1)
    sig = "private static Bitmap bitmapOf(String name) {"
    i = s.find(sig)
    if i < 0:
        print("WARNING zz-fix2: bitmapOf не найдена")
    else:
        method = """private static Bitmap normalizeBadge(Bitmap src) {
        try {
            if (src == null) {
                return null;
            }
            int w = src.getWidth();
            int h = src.getHeight();
            int[] px = new int[w * h];
            src.getPixels(px, 0, w, 0, 0, w, h);
            int minX = w, minY = h, maxX = -1, maxY = -1;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    if ((px[y * w + x] >>> 24) > 16) {
                        if (x < minX) minX = x;
                        if (x > maxX) maxX = x;
                        if (y < minY) minY = y;
                        if (y > maxY) maxY = y;
                    }
                }
            }
            if (maxX < 0) {
                return src;
            }
            int cw = maxX - minX + 1;
            int ch = maxY - minY + 1;
            final int T = 192;
            float k = Math.min((float) T / cw, (float) T / ch);
            int nw = Math.max(1, Math.round(cw * k));
            int nh = Math.max(1, Math.round(ch * k));
            int left = (T - nw) / 2;
            int top = (T - nh) / 2;
            Bitmap out = Bitmap.createBitmap(T, T, Bitmap.Config.ARGB_8888);
            android.graphics.Canvas c = new android.graphics.Canvas(out);
            android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG | android.graphics.Paint.ANTI_ALIAS_FLAG);
            c.drawBitmap(src, new android.graphics.Rect(minX, minY, maxX + 1, maxY + 1), new android.graphics.Rect(left, top, left + nw, top + nh), pt);
            return out;
        } catch (Throwable t) {
            return src;
        }
    }

    """
        s = s[:i] + method + s[i:]
        changed = True
        print("zz-fix2: все значки приводятся к одному размеру")

if changed:
    open(p, "w", encoding="utf-8").write(s)

# ===== 2) Иконка на приветственном экране =====
SIZE_DP = 200
res = "TMessagesProj/src/main/res/drawable"
os.makedirs(res, exist_ok=True)
open(res + "/telegyou_splash.xml", "w", encoding="utf-8").write(
    '<?xml version="1.0" encoding="utf-8"?>\n'
    '<layer-list xmlns:android="http://schemas.android.com/apk/res/android">\n'
    '    <item android:width="%ddp" android:height="%ddp" android:gravity="center" android:drawable="@mipmap/telegyou_main_fg" />\n'
    '</layer-list>\n' % (SIZE_DP, SIZE_DP))
n = 0
for f in glob.glob("TMessagesProj*/src/*/res/values*/styles.xml"):
    t = open(f, encoding="utf-8").read()
    u = t.replace("@mipmap/telegyou_main_fg", "@drawable/telegyou_splash")
    if u != t:
        open(f, "w", encoding="utf-8").write(u)
        n += 1
print("zz-fix2: заставка, заменено в файлах =", n)
PY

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

java = r'''package org.telegram.messenger;

import android.content.Context;
import android.graphics.Typeface;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Telegyou: история правок сообщений. */
public class EditHistory {

    private static android.content.SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("telegyou_edits", Context.MODE_PRIVATE);
    }

    private static String key(long dialogId, int msgId) {
        return dialogId + "_" + msgId;
    }

    private static JSONObject item(String text, int time) throws Exception {
        JSONObject o = new JSONObject();
        o.put("t", text);
        o.put("d", time);
        return o;
    }

    public static synchronized void record(long dialogId, int msgId, String oldText, int oldTime, String newText, int newTime) {
        try {
            if (oldText == null) {
                oldText = "";
            }
            if (newText == null) {
                newText = "";
            }
            if (oldText.equals(newText)) {
                return;
            }
            String k = key(dialogId, msgId);
            JSONArray arr = new JSONArray(prefs().getString(k, "[]"));
            if (arr.length() == 0) {
                arr.put(item(oldText, oldTime));
            }
            JSONObject last = arr.getJSONObject(arr.length() - 1);
            if (!newText.equals(last.optString("t"))) {
                arr.put(item(newText, newTime));
            }
            while (arr.length() > 30) {
                arr.remove(1);
            }
            prefs().edit().putString(k, arr.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    public static boolean has(long dialogId, int msgId) {
        try {
            JSONArray arr = new JSONArray(prefs().getString(key(dialogId, msgId), "[]"));
            return arr.length() >= 2;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void show(Context context, long dialogId, int msgId) {
        try {
            JSONArray arr = new JSONArray(prefs().getString(key(dialogId, msgId), "[]"));
            int n = arr.length();
            if (n < 2) {
                AlertDialog.Builder nb = new AlertDialog.Builder(context);
                nb.setTitle("История изменений");
                nb.setMessage("Прежние версии этого сообщения не сохранены: оно было изменено до того, как Telegyou его увидел.");
                nb.setPositiveButton("Закрыть", null);
                nb.show();
                return;
            }
            SimpleDateFormat f = new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault());
            LinearLayout box = new LinearLayout(context);
            box.setOrientation(LinearLayout.VERTICAL);
            int pad = AndroidUtilities.dp(20);
            box.setPadding(pad, AndroidUtilities.dp(8), pad, AndroidUtilities.dp(8));
            for (int i = n - 1; i >= 0; i--) {
                JSONObject o = arr.getJSONObject(i);
                String name = i == n - 1 ? "Сейчас" : (i == 0 ? "Оригинал" : "Версия " + (i + 1));
                TextView head = new TextView(context);
                head.setText(name + "  " + f.format(new Date(o.optLong("d") * 1000L)));
                head.setTextSize(13);
                head.setTypeface(Typeface.DEFAULT_BOLD);
                head.setTextColor(Theme.getColor(Theme.key_dialogTextGray2));
                head.setPadding(0, AndroidUtilities.dp(10), 0, AndroidUtilities.dp(2));
                box.addView(head, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                String text = o.optString("t");
                TextView body = new TextView(context);
                body.setText(text.length() == 0 ? "(без текста)" : text);
                body.setTextSize(15);
                body.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
                body.setTextIsSelectable(true);
                box.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            ScrollView scroll = new ScrollView(context);
            scroll.addView(box);
            AlertDialog.Builder b = new AlertDialog.Builder(context);
            b.setTitle("История изменений");
            b.setView(scroll);
            b.setPositiveButton("Закрыть", null);
            b.show();
        } catch (Throwable ignored) {
        }
    }
}
'''
open(B + "messenger/EditHistory.java", "w", encoding="ascii").write(to_ascii(java))
print("zz-edits: EditHistory.java создан")

c = B + "ui/ChatActivity.java"
s = open(c, encoding="utf-8").read()
if "EditHistory" in s:
    print("zz-edits: ChatActivity уже подключён")
else:
    changed = False

    hook_re = re.compile(r"\}\s*else if \(id == NotificationCenter\.replaceMessagesObjects\)\s*\{")
    sig_ok = re.search(r"didReceivedNotification\(int id, int account, (final )?Object\.\.\. args\)", s)
    if len(hook_re.findall(s)) == 1 and sig_ok and "messagesDict" in s:
        rec = r'''
            try {
                java.util.ArrayList<MessageObject> telegyouList = (java.util.ArrayList<MessageObject>) args[1];
                if (telegyouList != null) {
                    for (int telegyouI = 0; telegyouI < telegyouList.size(); telegyouI++) {
                        MessageObject telegyouNew = telegyouList.get(telegyouI);
                        if (telegyouNew == null || telegyouNew.messageOwner == null || telegyouNew.messageOwner.edit_date == 0) {
                            continue;
                        }
                        MessageObject telegyouOld = messagesDict[0].get(telegyouNew.getId());
                        if (telegyouOld == null) {
                            telegyouOld = messagesDict[1].get(telegyouNew.getId());
                        }
                        if (telegyouOld == null || telegyouOld.messageOwner == null) {
                            continue;
                        }
                        int telegyouOldTime = telegyouOld.messageOwner.edit_date != 0 ? telegyouOld.messageOwner.edit_date : telegyouOld.messageOwner.date;
                        org.telegram.messenger.EditHistory.record(telegyouNew.getDialogId(), telegyouNew.getId(), telegyouOld.messageOwner.message, telegyouOldTime, telegyouNew.messageOwner.message, telegyouNew.messageOwner.edit_date);
                    }
                }
            } catch (Throwable telegyouIgnored) {
            }
'''
        m = hook_re.search(s)
        s = s[:m.end()] + rec + s[m.end():]
        changed = True
        print("zz-edits: запоминание правок подключено")
    else:
        print("WARNING zz-edits: место для запоминания правок не найдено")

    menu_re = re.compile(r"(options\.add\(OPTION_COPY\);\s*icons\.add\([^;]*\);)")
    case_re = re.compile(r"case OPTION_COPY\s*:")
    if len(menu_re.findall(s)) >= 1 and len(case_re.findall(s)) == 1:
        add = r'''
                if (selectedObject != null && !options.contains(9001) && (org.telegram.messenger.EditHistory.has(selectedObject.getDialogId(), selectedObject.getId()) || (selectedObject.messageOwner != null && (selectedObject.messageOwner.flags & org.telegram.tgnet.TLRPC.MESSAGE_FLAG_EDITED) != 0))) {
                    items.add("История изменений");
                    options.add(9001);
                    icons.add(R.drawable.msg_edit);
                }'''
        s = menu_re.sub(lambda mo: mo.group(1) + to_ascii(add), s)
        case = r'''case 9001: {
                if (selectedObject != null) {
                    org.telegram.messenger.EditHistory.show(getParentActivity(), selectedObject.getDialogId(), selectedObject.getId());
                }
                break;
            }
            '''
        s = case_re.sub(lambda mo: to_ascii(case) + mo.group(0), s, count=1)
        changed = True
        print("zz-edits: кнопка в меню подключена")
    else:
        print("WARNING zz-edits: меню не найдено, OPTION_COPY: пунктов меню =", len(menu_re.findall(s)), "case =", len(case_re.findall(s)))

    if changed:
        open(c, "w", encoding="utf-8").write(s)
PY
