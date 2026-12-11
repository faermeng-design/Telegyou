package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.SystemClock;

import org.json.JSONArray;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.RequestTimeDelegate;
import org.telegram.utils.proxy.ProxySettings;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Telegyou: бесплатный прокси одной кнопкой. Берёт открытый список MTProto-серверов,
 * проверяет их настоящим подключением Telegram и включает самые быстрые с автосменой.
 */
public class TelegyouFreeProxy {

    private static final String[] SOURCES = {
            "https://raw.githubusercontent.com/SoliSpirit/mtproto/master/all_proxies.txt",
            "https://cdn.jsdelivr.net/gh/SoliSpirit/mtproto@master/all_proxies.txt"
    };
    private static final int SAMPLE = 120;
    private static final int REAL_CHECKS = 24;
    private static final int KEEP = 5;

    public interface Listener {
        void progress(int step);

        void done(int connected, long bestMs);
    }

    private static final class Candidate {
        final ProxySettings settings;
        final String link;
        long tcp = -1;
        long real = -1;

        Candidate(ProxySettings settings, String link) {
            this.settings = settings;
            this.link = link;
        }
    }

    private static boolean busy;

    /** Вызывать из главного потока. */
    public static void find(final Listener listener) {
        if (busy) {
            return;
        }
        busy = true;
        listener.progress(0);
        new Thread(new Runnable() {
            @Override
            public void run() {
                List<Candidate> alive = new ArrayList<>();
                try {
                    List<Candidate> all = download();
                    if (!all.isEmpty()) {
                        Collections.shuffle(all);
                        final List<Candidate> sample = new ArrayList<>(all.subList(0, Math.min(SAMPLE, all.size())));
                        ExecutorService pool = Executors.newFixedThreadPool(16);
                        for (final Candidate c : sample) {
                            pool.execute(new Runnable() {
                                @Override
                                public void run() {
                                    c.tcp = tcp(c.settings.getAddress(), c.settings.getPort());
                                }
                            });
                        }
                        pool.shutdown();
                        pool.awaitTermination(16, TimeUnit.SECONDS);
                        pool.shutdownNow();
                        for (Candidate c : sample) {
                            if (c.tcp >= 0) {
                                alive.add(c);
                            }
                        }
                        Collections.sort(alive, new Comparator<Candidate>() {
                            @Override
                            public int compare(Candidate a, Candidate b) {
                                return Long.compare(a.tcp, b.tcp);
                            }
                        });
                    }
                } catch (Throwable ignored) {
                }
                final List<Candidate> top = new ArrayList<>(alive.subList(0, Math.min(REAL_CHECKS, alive.size())));
                AndroidUtilities.runOnUIThread(new Runnable() {
                    @Override
                    public void run() {
                        verify(top, listener);
                    }
                });
            }
        }, "telegyou-freeproxy").start();
    }

    private static List<Candidate> download() {
        for (String source : SOURCES) {
            LinkedHashMap<String, Candidate> out = new LinkedHashMap<>();
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(source).openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"))) {
                    String line;
                    int count = 0;
                    while ((line = r.readLine()) != null && count++ < 2000) {
                        line = line.trim();
                        if (line.length() > 600 || !line.contains("server=")) {
                            continue;
                        }
                        try {
                            ProxySettings s = ProxySettings.fromUri(Uri.parse(line));
                            if (s != null && s.isValid() && s.getType() == ProxySettings.Type.MTPROTO
                                    && s.getPort() > 0 && s.getPort() <= 65535) {
                                out.put(s.getAddress() + ":" + s.getPort() + ":" + s.getSecret(), new Candidate(s, line));
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                if (c != null) {
                    c.disconnect();
                }
            }
            if (!out.isEmpty()) {
                return new ArrayList<>(out.values());
            }
        }
        return new ArrayList<>();
    }

    private static long tcp(String host, int port) {
        Socket s = new Socket();
        long t0 = SystemClock.elapsedRealtime();
        try {
            s.connect(new InetSocketAddress(host, port), 3000);
            return Math.max(1, SystemClock.elapsedRealtime() - t0);
        } catch (Throwable t) {
            return -1;
        } finally {
            try {
                s.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private static void verify(final List<Candidate> top, final Listener listener) {
        if (top.isEmpty()) {
            finish(top, listener);
            return;
        }
        listener.progress(1);
        final boolean[] finished = {false};
        final int[] left = {top.size()};
        final Runnable end = new Runnable() {
            @Override
            public void run() {
                if (!finished[0]) {
                    finished[0] = true;
                    finish(top, listener);
                }
            }
        };
        AndroidUtilities.runOnUIThread(end, 15000);
        for (final Candidate c : top) {
            try {
                ConnectionsManager.getInstance(UserConfig.selectedAccount).checkProxy(c.settings, new RequestTimeDelegate() {
                    @Override
                    public void run(final long time) {
                        AndroidUtilities.runOnUIThread(new Runnable() {
                            @Override
                            public void run() {
                                if (finished[0]) {
                                    return;
                                }
                                c.real = time;
                                if (--left[0] == 0) {
                                    AndroidUtilities.cancelRunOnUIThread(end);
                                    end.run();
                                }
                            }
                        });
                    }
                });
            } catch (Throwable t) {
                left[0]--;
            }
        }
    }

    private static void finish(List<Candidate> top, Listener listener) {
        busy = false;
        List<Candidate> good = new ArrayList<>();
        for (Candidate c : top) {
            if (c.real >= 0 && c.real <= 1200) {
                good.add(c);
            }
        }
        if (good.isEmpty()) {
            for (Candidate c : top) {
                if (c.real >= 0) {
                    good.add(c);
                }
            }
        }
        Collections.sort(good, new Comparator<Candidate>() {
            @Override
            public int compare(Candidate a, Candidate b) {
                return Long.compare(a.real, b.real);
            }
        });
        if (good.size() > KEEP) {
            good = new ArrayList<>(good.subList(0, KEEP));
        }
        try {
            MessagesController.getGlobalMainSettings().edit()
                    .putBoolean("proxy_rotation", true)
                    .putInt("proxy_rotation_timeout", 10)
                    .apply();
        } catch (Throwable ignored) {
        }
        if (good.isEmpty()) {
            listener.done(0, -1);
            return;
        }
        try {
            apply(good);
            listener.done(good.size(), good.get(0).real);
        } catch (Throwable t) {
            listener.done(0, -1);
        }
    }

    private static void apply(List<Candidate> good) {
        SharedPreferences store = ApplicationLoader.applicationContext.getSharedPreferences("telegyou_proxy", Context.MODE_PRIVATE);
        SharedConfig.loadProxyList();
        // убираем серверы, добавленные прошлым авто-подбором, чтобы список не разрастался
        ArrayList<String> old = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(store.getString("auto", "[]"));
            for (int i = 0; i < a.length(); i++) {
                old.add(a.getString(i));
            }
        } catch (Throwable ignored) {
        }
        for (SharedConfig.ProxyInfo info : new ArrayList<>(SharedConfig.proxyList)) {
            ProxySettings s = info.settings;
            if (old.contains(s.getAddress() + ":" + s.getPort() + ":" + s.getSecret())) {
                SharedConfig.deleteProxy(info);
            }
        }
        JSONArray added = new JSONArray();
        SharedConfig.ProxyInfo best = null;
        for (int i = good.size() - 1; i >= 0; i--) {
            ProxySettings s = good.get(i).settings;
            SharedConfig.ProxyInfo info = new SharedConfig.ProxyInfo(s);
            SharedConfig.ProxyInfo kept = SharedConfig.addProxy(info);
            if (kept == info) {
                added.put(s.getAddress() + ":" + s.getPort() + ":" + s.getSecret());
            }
            best = kept;
        }
        store.edit().putString("auto", added.toString()).apply();
        SharedConfig.currentProxy = best;
        SharedPreferences.Editor editor = MessagesController.getGlobalMainSettings().edit();
        best.settings.toSharedPreferences(editor);
        editor.putBoolean("proxy_enabled", true);
        editor.commit();
        // если сервер перестанет отвечать, Telegram сам переключится на следующий
        SharedConfig.proxyRotationEnabled = good.size() > 1;
        SharedConfig.saveConfig();
        ConnectionsManager.setProxySettings(true, best.settings);
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged);
    }
}
