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
SCALE = "0.9f"

span = r'''package org.telegram.messenger;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.text.style.DynamicDrawableSpan;
import android.text.style.ImageSpan;

/** Telegyou: значок рядом с именем, не меняющий высоту строки. */
public class TelegyouBadgeSpan extends ImageSpan {

    private final Rect capBounds = new Rect();

    public TelegyouBadgeSpan(Drawable d) {
        super(d, DynamicDrawableSpan.ALIGN_BOTTOM);
    }

    @Override
    public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
        Drawable d = getDrawable();
        return d == null ? 0 : d.getBounds().right;
    }

    @Override
    public void draw(Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom, Paint paint) {
        Drawable d = getDrawable();
        if (d == null) {
            return;
        }
        Rect b = d.getBounds();
        // Align with the visible capitals of the nickname, excluding descender space.
        paint.getTextBounds("H", 0, 1, capBounds);
        float center = y + (capBounds.isEmpty()
                ? (paint.ascent() + paint.descent()) * 0.5f : capBounds.exactCenterY());
        canvas.save();
        canvas.translate(x, center - b.height() / 2f);
        d.draw(canvas);
        canvas.restore();
    }
}
'''
open(B + "messenger/TelegyouBadgeSpan.java", "w", encoding="ascii").write(to_ascii(span))

p = B + "messenger/BadgeManager.java"
s = open(p, encoding="utf-8", errors="replace").read()
if "TelegyouBadgeSpan" in s:
    print("zz-fixes: значки уже исправлены")
else:
    old = "new ImageSpan(d, DynamicDrawableSpan.ALIGN_BOTTOM)"
    n1 = s.count(old)
    s = s.replace(old, "new org.telegram.messenger.TelegyouBadgeSpan(d)")
    pat = re.compile(r"int telegyouSize = \(int\) \(size \* [0-9.]+f\);")
    s, n2 = pat.subn("int telegyouSize = (int) (size * %s);" % SCALE, s)
    if n1 == 0:
        print("WARNING zz-fixes: ImageSpan для значка не найден")
    if n2 == 0:
        print("WARNING zz-fixes: размер значка (telegyouSize) не найден")
    if n1 or n2:
        open(p, "w", encoding="utf-8").write(s)
    print("zz-fixes: значки: span заменён =", n1, ", размер =", n2)

f = B + "ui/TelegyouProxyFragment.java"
try:
    t = open(f, encoding="utf-8").read()
except FileNotFoundError:
    print("WARNING zz-fixes: TelegyouProxyFragment.java не найден")
    raise SystemExit(0)

if "showTorWarning" in t:
    print("zz-fixes: Tor уже добавлен")
else:
    method = r'''    private void showTorWarning() {
        try {
            org.telegram.ui.ActionBar.AlertDialog.Builder b = new org.telegram.ui.ActionBar.AlertDialog.Builder(getParentActivity());
            b.setTitle("Tor");
            b.setMessage("Tor — это сеть из волонтёрских узлов. Она помогает обойти блокировки, но есть минусы:\n\n• скорость будет низкой, фото и видео будут грузиться долго;\n• нужно отдельное приложение Orbot: установи и запусти его, дождись подключения;\n• это не обычный VPN, прокси работает только для Telegyou.\n\nПродолжить?");
            b.setPositiveButton("Продолжить", new org.telegram.ui.ActionBar.AlertDialog.OnButtonClickListener() {
                @Override
                public void onClick(org.telegram.ui.ActionBar.AlertDialog dialog, int which) {
                    connectTor();
                }
            });
            b.setNeutralButton("Скачать Orbot", new org.telegram.ui.ActionBar.AlertDialog.OnButtonClickListener() {
                @Override
                public void onClick(org.telegram.ui.ActionBar.AlertDialog dialog, int which) {
                    Browser.openUrl(getParentActivity(), "https://play.google.com/store/apps/details?id=org.torproject.android");
                }
            });
            b.setNegativeButton("Отмена", null);
            showDialog(b.create());
        } catch (Throwable ignored) {
        }
    }

    private void connectTor() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ok = false;
                java.net.Socket sock = new java.net.Socket();
                try {
                    sock.connect(new java.net.InetSocketAddress("127.0.0.1", 9050), 1500);
                    ok = true;
                } catch (Throwable ignored) {
                } finally {
                    try {
                        sock.close();
                    } catch (Throwable ignored) {
                    }
                }
                final boolean fine = ok;
                AndroidUtilities.runOnUIThread(new Runnable() {
                    @Override
                    public void run() {
                        if (!fine) {
                            android.widget.Toast.makeText(getParentActivity(), "Orbot не запущен. Запусти Orbot, дождись подключения и попробуй снова", android.widget.Toast.LENGTH_LONG).show();
                            return;
                        }
                        Browser.openUrl(getParentActivity(), "https://t.me/socks?server=127.0.0.1&port=9050");
                        AndroidUtilities.runOnUIThread(new Runnable() {
                            @Override
                            public void run() {
                                refreshStatus();
                            }
                        }, 3000);
                    }
                });
            }
        }, "telegyou-tor").start();
    }

'''
    card = r'''        LinearLayout torCard = TelegyouUi.card(c);
        torCard.addView(TelegyouUi.arrowRow(c, "Tor (через Orbot)", "Медленно", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                showTorWarning();
            }
        }), TelegyouUi.matchWrap());
        add(list, torCard, 18);

'''
    a_method = "private void add(LinearLayout list, View v, int topDp) {"
    a_card = to_ascii('add(list, TelegyouUi.section(c, "Добавить прокси"), 18);')
    if t.count(a_method) != 1 or t.count(a_card) != 1:
        print("WARNING zz-fixes: места для Tor найдены:", t.count(a_method), t.count(a_card))
    else:
        t = t.replace(a_method, to_ascii(method) + "    " + a_method, 1)
        t = t.replace(a_card, to_ascii(card) + "        " + a_card, 1)
        open(f, "w", encoding="utf-8").write(t)
        print("zz-fixes: Tor добавлен на страницу Прокси")
PY
