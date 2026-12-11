#!/bin/bash
python3 - <<'PY'
import re, os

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

UI = "TMessagesProj/src/main/java/org/telegram/ui/"

if not os.path.exists(UI + "TelegyouPage.java"):
    print("WARNING zz-proxy: TelegyouPage.java не найден (нужен 035-native-ui-foundation.sh)")
    raise SystemExit(0)

java = r'''package org.telegram.ui;

import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.SystemClock;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.TelegyouTheme;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.utils.proxy.ProxySettings;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;

/** Telegyou: страница «Прокси» со списком и проверкой скорости. */
public class TelegyouProxyFragment extends TelegyouPage {

    private TextView statusTitle;
    private TextView statusInfo;
    private EditText input;
    private Context ctx;
    private LinearLayout listCard;
    private final ArrayList<String> links = new ArrayList<>();
    private long[] pings = new long[0];
    private int bestIndex = -1;
    private boolean testing = false;

    private static SharedPreferences main() {
        return ApplicationLoader.applicationContext.getSharedPreferences("mainconfig", Context.MODE_PRIVATE);
    }

    private static SharedPreferences store() {
        return ApplicationLoader.applicationContext.getSharedPreferences("telegyou_proxy", Context.MODE_PRIVATE);
    }

    public static boolean isOn() {
        try {
            SharedPreferences sp = main();
            if (!sp.getBoolean("proxy_enabled", false)) {
                return false;
            }
            ProxySettings ps = ProxySettings.fromSharedPreferences(sp);
            return ps != null && ps.isValid();
        } catch (Throwable t) {
            return false;
        }
    }

    public static String shortStatus() {
        return isOn() ? "Подключено" : "Выключено";
    }

    @Override
    protected String pageTitle() {
        return "Прокси";
    }

    private void refreshStatus() {
        try {
            if (statusTitle == null || statusInfo == null) {
                return;
            }
            if (isOn()) {
                ProxySettings ps = ProxySettings.fromSharedPreferences(main());
                statusTitle.setText("Подключено");
                statusInfo.setText(ps.getType() == ProxySettings.Type.WEB ? ps.getAddress() : ps.getAddress() + ":" + ps.getPort());
            } else {
                statusTitle.setText("Выключено");
                statusInfo.setText("Telegyou подключается напрямую");
            }
        } catch (Throwable ignored) {
        }
    }

    private static String normalize(String s) {
        if (s == null) {
            return "";
        }
        s = s.trim();
        if (s.startsWith("tg://proxy")) {
            s = "https://t.me/proxy" + s.substring("tg://proxy".length());
        } else if (s.startsWith("tg://socks")) {
            s = "https://t.me/socks" + s.substring("tg://socks".length());
        } else if (s.startsWith("tg://webproxy")) {
            s = "https://t.me/webproxy" + s.substring("tg://webproxy".length());
        }
        if (s.startsWith("http://")) {
            s = "https://" + s.substring("http://".length());
        }
        return s;
    }

    private static boolean looksLikeProxy(String s) {
        String l = s.toLowerCase();
        boolean host = l.startsWith("https://t.me/") || l.startsWith("https://telegram.me/");
        boolean kind = l.contains("/proxy?") || l.contains("/socks?") || l.contains("/webproxy?");
        return host && kind && l.contains("server=");
    }

    private static String hostOf(String link) {
        try {
            String s = Uri.parse(link).getQueryParameter("server");
            return s == null ? "" : s.trim();
        } catch (Throwable t) {
            return "";
        }
    }

    private static int portOf(String link) {
        try {
            String p = Uri.parse(link).getQueryParameter("port");
            if (p == null || p.trim().length() == 0) {
                return 443;
            }
            return Integer.parseInt(p.trim());
        } catch (Throwable t) {
            return 443;
        }
    }

    private static String titleOf(String link) {
        String l = link.toLowerCase();
        String kind = l.contains("/socks?") ? "SOCKS5" : (l.contains("/webproxy?") ? "WEB" : "MTProto");
        return hostOf(link) + "  " + kind;
    }

    private static long ping(String link) {
        String host = hostOf(link);
        int sl = host.indexOf('/');
        if (sl > 0) {
            host = host.substring(0, sl);
        }
        int port = portOf(link);
        if (host.length() == 0 || port <= 0 || port > 65535) {
            return -1;
        }
        long best = -1;
        for (int attempt = 0; attempt < 2; attempt++) {
            Socket s = new Socket();
            long t0 = SystemClock.elapsedRealtime();
            try {
                s.connect(new InetSocketAddress(host, port), 4000);
                long ms = Math.max(1, SystemClock.elapsedRealtime() - t0);
                if (best < 0 || ms < best) {
                    best = ms;
                }
            } catch (Throwable ignored) {
            } finally {
                try {
                    s.close();
                } catch (Throwable ignored) {
                }
            }
        }
        return best;
    }

    private void loadLinks() {
        links.clear();
        try {
            JSONArray a = new JSONArray(store().getString("list", "[]"));
            for (int i = 0; i < a.length(); i++) {
                links.add(a.getString(i));
            }
        } catch (Throwable ignored) {
        }
        resetPings();
    }

    private void saveLinks() {
        try {
            JSONArray a = new JSONArray();
            for (int i = 0; i < links.size(); i++) {
                a.put(links.get(i));
            }
            store().edit().putString("list", a.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    private void resetPings() {
        pings = new long[links.size()];
        for (int i = 0; i < pings.length; i++) {
            pings[i] = -2;
        }
        bestIndex = -1;
    }

    private void toast(String s) {
        try {
            Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
        }
    }

    private void connect(int idx) {
        if (idx < 0 || idx >= links.size()) {
            return;
        }
        Browser.openUrl(getParentActivity(), links.get(idx));
        AndroidUtilities.runOnUIThread(new Runnable() {
            @Override
            public void run() {
                refreshStatus();
            }
        }, 3000);
    }

    private void addLink() {
        String link = normalize(input.getText().toString());
        if (!looksLikeProxy(link)) {
            toast("Это не похоже на ссылку прокси");
            return;
        }
        for (int i = 0; i < links.size(); i++) {
            if (links.get(i).equals(link)) {
                toast("Этот прокси уже в списке");
                return;
            }
        }
        if (links.size() >= 30) {
            toast("В списке уже 30 прокси");
            return;
        }
        links.add(link);
        saveLinks();
        resetPings();
        renderList();
        input.setText("");
        toast("Добавлено в список");
    }

    private void checkAll() {
        if (links.isEmpty()) {
            toast("Список пуст");
            return;
        }
        if (testing) {
            return;
        }
        testing = true;
        final ArrayList<String> snap = new ArrayList<>(links);
        final long[] arr = new long[snap.size()];
        for (int i = 0; i < arr.length; i++) {
            arr[i] = -3;
        }
        pings = arr;
        bestIndex = -1;
        renderList();
        final int[] left = new int[]{snap.size()};
        for (int i = 0; i < snap.size(); i++) {
            final int idx = i;
            final String link = snap.get(i);
            new Thread(new Runnable() {
                @Override
                public void run() {
                    final long ms = ping(link);
                    AndroidUtilities.runOnUIThread(new Runnable() {
                        @Override
                        public void run() {
                            if (pings == arr) {
                                arr[idx] = ms;
                            }
                            left[0]--;
                            if (left[0] == 0) {
                                testing = false;
                                if (pings == arr) {
                                    int best = -1;
                                    for (int k = 0; k < arr.length; k++) {
                                        if (arr[k] >= 0 && (best < 0 || arr[k] < arr[best])) {
                                            best = k;
                                        }
                                    }
                                    bestIndex = best;
                                }
                            }
                            renderList();
                        }
                    });
                }
            }, "telegyou-ping").start();
        }
    }

    private void connectBest() {
        if (bestIndex < 0 || bestIndex >= links.size()) {
            toast("Сначала нажми «Проверить все»");
            return;
        }
        connect(bestIndex);
    }

    private void renderList() {
        if (listCard == null || ctx == null) {
            return;
        }
        listCard.removeAllViews();
        if (links.isEmpty()) {
            TextView e = TelegyouUi.text(ctx, "Список пуст. Вставь ссылку выше и нажми «В список».", 13, 0xFFA9A9B3, false);
            e.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(16), TelegyouUi.dp(18), TelegyouUi.dp(16));
            listCard.addView(e, TelegyouUi.matchWrap());
            return;
        }
        for (int i = 0; i < links.size(); i++) {
            final int idx = i;
            String link = links.get(i);
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(10), TelegyouUi.dp(6), TelegyouUi.dp(10));
            LinearLayout textCol = new LinearLayout(ctx);
            textCol.setOrientation(LinearLayout.VERTICAL);
            TextView name = TelegyouUi.text(ctx, titleOf(link), 14, Color.WHITE, false);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            long p = idx < pings.length ? pings[idx] : -2;
            String st;
            int stColor = 0xFFA9A9B3;
            if (p == -3) {
                st = "Проверяю…";
            } else if (p == -1) {
                st = "Не отвечает";
                stColor = 0xFFF28B82;
            } else if (p >= 0) {
                st = p + " мс" + (idx == bestIndex ? "  самый быстрый" : "");
                stColor = idx == bestIndex ? 0xFF7DD3A0 : 0xFFD0D0DA;
            } else {
                st = "Не проверен";
            }
            TextView info = TelegyouUi.text(ctx, st, 12, stColor, false);
            textCol.addView(name, TelegyouUi.matchWrap());
            LinearLayout.LayoutParams ip = TelegyouUi.matchWrap();
            ip.topMargin = TelegyouUi.dp(3);
            textCol.addView(info, ip);
            row.addView(textCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            FrameLayout del = new FrameLayout(ctx);
            del.addView(new TelegyouUi.Icon(ctx, TelegyouUi.TRASH, 0xFFA9A9B3), new FrameLayout.LayoutParams(TelegyouUi.dp(20), TelegyouUi.dp(20), Gravity.CENTER));
            del.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (idx < links.size()) {
                        links.remove(idx);
                        saveLinks();
                        resetPings();
                        renderList();
                    }
                }
            });
            row.addView(del, new LinearLayout.LayoutParams(TelegyouUi.dp(44), TelegyouUi.dp(44)));
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    TelegyouUi.tick(v);
                    connect(idx);
                }
            });
            listCard.addView(row, TelegyouUi.matchWrap());
            if (i < links.size() - 1) {
                listCard.addView(TelegyouUi.divider(ctx), TelegyouUi.matchWrap());
            }
        }
    }

    private void add(LinearLayout list, View v, int topDp) {
        LinearLayout.LayoutParams p = TelegyouUi.matchWrap();
        p.topMargin = TelegyouUi.dp(topDp);
        list.addView(v, p);
    }

    private void addRow2(LinearLayout list, View a, View b, int topDp) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams pa = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        pa.rightMargin = TelegyouUi.dp(6);
        LinearLayout.LayoutParams pb = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        pb.leftMargin = TelegyouUi.dp(6);
        row.addView(a, pa);
        row.addView(b, pb);
        add(list, row, topDp);
    }

    private View pill(Context c, String label, boolean filled, final TelegyouUi.OnClick click) {
        TextView t = TelegyouUi.text(c, label, 15, filled ? TelegyouTheme.onAccent() : Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(TelegyouUi.dp(56));
        t.setPadding(TelegyouUi.dp(12), 0, TelegyouUi.dp(12), 0);
        t.setBackground(filled ? TelegyouUi.accentGrad(28) : TelegyouUi.glass(28));
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TelegyouUi.tick(v);
                click.run();
            }
        });
        TelegyouUi.press(t);
        return t;
    }

    @Override
    protected void build(final Context c, LinearLayout list) {
        ctx = c;
        loadLinks();

        LinearLayout status = TelegyouUi.card(c);
        status.setOrientation(LinearLayout.VERTICAL);
        status.setPadding(TelegyouUi.dp(20), TelegyouUi.dp(18), TelegyouUi.dp(20), TelegyouUi.dp(18));
        statusTitle = TelegyouUi.text(c, "", 20, Color.WHITE, true);
        statusInfo = TelegyouUi.text(c, "", 14, 0xB3FFFFFF, false);
        status.addView(statusTitle, TelegyouUi.matchWrap());
        LinearLayout.LayoutParams ip = TelegyouUi.matchWrap();
        ip.topMargin = TelegyouUi.dp(6);
        status.addView(statusInfo, ip);
        add(list, status, 4);
        refreshStatus();

        add(list, TelegyouUi.section(c, "Добавить прокси"), 18);

        input = new EditText(c);
        input.setHint("Вставь ссылку на прокси");
        input.setHintTextColor(0x80FFFFFF);
        input.setTextColor(Color.WHITE);
        input.setTextSize(15);
        input.setMinHeight(TelegyouUi.dp(56));
        input.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        input.setMaxLines(4);
        input.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(14), TelegyouUi.dp(18), TelegyouUi.dp(14));
        input.setBackground(TelegyouUi.glass(20));
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        add(list, input, 8);

        View paste = pill(c, "Из буфера", false, new TelegyouUi.OnClick() {
            @Override
            public void run() {
                try {
                    ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                        CharSequence cs = cm.getPrimaryClip().getItemAt(0).coerceToText(c);
                        if (cs != null) {
                            input.setText(cs.toString().trim());
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
        });
        View go = pill(c, "Подключить", true, new TelegyouUi.OnClick() {
            @Override
            public void run() {
                String link = normalize(input.getText().toString());
                if (!looksLikeProxy(link)) {
                    toast("Это не похоже на ссылку прокси");
                    return;
                }
                Browser.openUrl(getParentActivity(), link);
                AndroidUtilities.runOnUIThread(new Runnable() {
                    @Override
                    public void run() {
                        refreshStatus();
                    }
                }, 3000);
            }
        });
        addRow2(list, paste, go, 12);

        View toList = pill(c, "В список", false, new TelegyouUi.OnClick() {
            @Override
            public void run() {
                addLink();
            }
        });
        View check = pill(c, "Проверить все", false, new TelegyouUi.OnClick() {
            @Override
            public void run() {
                checkAll();
            }
        });
        addRow2(list, toList, check, 12);

        add(list, TelegyouUi.section(c, "Мои прокси"), 18);
        listCard = TelegyouUi.card(c);
        listCard.setOrientation(LinearLayout.VERTICAL);
        add(list, listCard, 8);
        renderList();

        View best = pill(c, "Подключить самый быстрый", true, new TelegyouUi.OnClick() {
            @Override
            public void run() {
                connectBest();
            }
        });
        add(list, best, 12);

        View off = pill(c, "Отключить прокси", false, new TelegyouUi.OnClick() {
            @Override
            public void run() {
                try {
                    main().edit().putBoolean("proxy_enabled", false).apply();
                    ConnectionsManager.setProxySettings(false, null);
                } catch (Throwable ignored) {
                }
                refreshStatus();
            }
        });
        add(list, off, 12);

        LinearLayout more = TelegyouUi.card(c);
        more.addView(TelegyouUi.arrowRow(c, "Список прокси Telegram", "", new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new ProxyListActivity());
            }
        }), TelegyouUi.matchWrap());
        add(list, more, 18);

        add(list, TelegyouUi.note(c, "Проверка показывает время ответа сервера в миллисекундах (чем меньше, тем быстрее), а не скорость скачивания. Подключайся только к тем, кому доверяешь: владелец прокси видит, когда и с какого адреса ты заходишь, но не видит содержимое сообщений."), 12);
    }
}
'''
open(UI + "TelegyouProxyFragment.java", "w", encoding="ascii").write(to_ascii(java))
print("zz-proxy: TelegyouProxyFragment.java создан (со списком и проверкой скорости)")

f = UI + "TelegyouSettingsFragment.java"
s = open(f, encoding="utf-8").read()
if "TelegyouProxyFragment" in s:
    print("zz-proxy: плитка уже есть")
else:
    pat = re.compile(r"list\.addView\(row2\(c, t5, t6\)\);")
    if len(pat.findall(s)) != 1:
        print("WARNING zz-proxy: место для плитки найдено раз:", len(pat.findall(s)))
    else:
        tile = r'''

        View t7 = tile(c, TelegyouUi.KEY, "Прокси", TelegyouProxyFragment.shortStatus(), new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouProxyFragment());
            }
        });
        list.addView(row2(c, t7, new android.view.View(c)));'''
        m = pat.search(s)
        s = s[:m.end()] + to_ascii(tile) + s[m.end():]
        open(f, "w", encoding="utf-8").write(s)
        print("zz-proxy: плитка Прокси добавлена")
PY
