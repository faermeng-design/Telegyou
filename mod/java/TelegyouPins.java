package org.telegram.ui;

import android.content.Context;
import android.view.Gravity;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import static org.telegram.messenger.AndroidUtilities.dp;

final class TelegyouPins {
    private static final ExecutorService pool = Executors.newFixedThreadPool(3);

    private static String rpc(String name, JSONObject args, String token) throws Exception {
        return TelegyouBannerFragment.read(TelegyouBannerFragment.request(
                "/rest/v1/rpc/" + name, "POST", token, "application/json",
                args.toString().getBytes("UTF-8")));
    }

    interface Callback { void loaded(JSONArray badges); }

    // Public pins only. All mutations of the cache and waiter lists run on the UI thread.
    private static final class Entry {
        final JSONArray badges;
        final long until = android.os.SystemClock.elapsedRealtime() + 15 * 60000L;
        Entry(JSONArray value) { badges = value; }
    }
    private static final android.util.LruCache<Long,Entry> cache = new android.util.LruCache<>(128);
    private static final Map<Long,List<Callback>> waiting = new HashMap<>();
    private static long retryAt;

    static void load(long user, Callback callback) {
        AndroidUtilities.runOnUIThread(() -> {
            long now = android.os.SystemClock.elapsedRealtime();
            Entry entry = cache.get(user);
            if (entry != null && now < entry.until) {
                callback.loaded(entry.badges);
                return;
            }
            List<Callback> group = waiting.get(user);
            if (group != null) {
                group.add(callback);
                return;
            }
            if (now < retryAt || waiting.size() >= 16) {
                callback.loaded(new JSONArray());
                return;
            }
            List<Callback> callbacks = new ArrayList<>();
            callbacks.add(callback);
            waiting.put(user, callbacks);
            pool.execute(() -> {
                JSONArray value = null;
                try {
                    value = new JSONArray(rpc("profile_badge_pins",
                            new JSONObject().put("p_telegram_id", user), null));
                } catch (Exception ignored) {}
                final JSONArray badges = value;
                AndroidUtilities.runOnUIThread(() -> {
                    if (waiting.get(user) != callbacks) return;
                    waiting.remove(user);
                    if (badges != null) cache.put(user, new Entry(badges));
                    else retryAt = android.os.SystemClock.elapsedRealtime() + 120000L;
                    for (Callback cb : callbacks) cb.loaded(badges == null ? new JSONArray() : badges);
                });
            });
        });
    }

    private static void invalidate(long user) {
        cache.remove(user);
        List<Callback> callbacks = waiting.remove(user);
        if (callbacks != null) for (Callback cb : callbacks) cb.loaded(new JSONArray());
    }

    private static TextView label(Context c, String text) {
        TextView view = new TextView(c);
        view.setText(text);
        view.setTextSize(14);
        view.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        view.setTextColor(TelegyouPalette.ink());
        view.setPadding(dp(10), dp(6), dp(10), dp(6));
        return view;
    }

    static final class Panel extends FrameLayout {
        Panel(Context c) {
            super(c);
            setPadding(dp(10), dp(7), dp(10), dp(4));
        }

        void bind(BaseFragment host, JSONArray badges) {
            removeAllViews();
            Context c = getContext();
            LinearLayout card = new LinearLayout(c);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(TelegyouPalette.card(true,true,false));
            card.setPadding(dp(8),dp(5),dp(8),dp(10));
            addView(card, new LayoutParams(-1,-2));
            card.addView(label(c,"Закреплённые бейджи"));
            LinearLayout row = new LinearLayout(c);
            row.setGravity(Gravity.CENTER);
            card.addView(row);
            for (int i=0; i<Math.min(5,badges.length()); i++) {
                JSONObject b = badges.optJSONObject(i);
                if (b == null) continue;
                String key = b.optString("name");
                String title = b.optString("display_name",key);
                String desc = b.optString("description","");
                long id = b.optLong("id");
                FrameLayout tile = new FrameLayout(c);
                tile.setContentDescription(title);
                tile.setBackground(Theme.createRoundRectDrawable(dp(17), TelegyouPalette.tonal()));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,dp(52),1);
                lp.setMargins(dp(2),0,dp(2),0);
                row.addView(tile,lp);
                String url = b.optString("icon_url","");
                if (url.startsWith("https://") || TelegyouBadgeImage.bundled(key) != 0) {
                    ImageView image = new ImageView(c);
                    TelegyouBadgeImage.fitTile(image, key);
                    tile.addView(image,new LayoutParams(dp(40),dp(40),Gravity.CENTER));
                    TelegyouBadgeImage.load(c,key,url,image,dp(80));
                } else {
                    TextView emoji = label(c,b.optString("icon_emoji","★"));
                    emoji.setTextSize(23);
                    tile.addView(emoji,new LayoutParams(-2,-2,Gravity.CENTER));
                }
                tile.setOnClickListener(v -> {
                    if (TelegyouBadgeModelConfig.supports3D(key,id)) {
                        TelegyouBadge3DDialog.open(c,host,key,id,title,desc,b);
                    } else {
                        new org.telegram.ui.ActionBar.AlertDialog.Builder(c).setTitle(title)
                            .setMessage(desc).setPositiveButton("Понятно",null).show();
                    }
                });
            }
        }
    }

    static final class Editor extends LinearLayout {
        private final String account;
        private final TextView title, toggle;
        private final Map<Long,TextView> buttons = new HashMap<>();
        private final Set<Long> selected = new HashSet<>();
        private boolean busy, hidden, ready;

        Editor(Context c, int slot, Runnable retry) {
            super(c);
            account = TelegyouAccountSession.accountId(slot);
            setOrientation(VERTICAL);
            setBackground(TelegyouPalette.card(true,true,false));
            setPadding(dp(10),dp(8),dp(10),dp(10));
            addView(title = label(c,"Закреплённые бейджи"));
            TextView hint = label(c,"Выбери до пяти бейджей. Их увидят все пользователи Telegyou. При скрытии выбор сохранится.");
            hint.setTextSize(13);
            hint.setTypeface(android.graphics.Typeface.DEFAULT);
            hint.setTextColor(TelegyouPalette.muted());
            addView(hint);
            addView(toggle = button());
            toggle.setOnClickListener(v -> {
                if (!ready) retry.run();
                else change(hidden ? "show" : "hide", 0);
            });
            change("read",0);
        }

        private TextView button() {
            TextView v = label(getContext(),"");
            v.setMinHeight(dp(46));
            v.setGravity(Gravity.CENTER);
            v.setBackground(Theme.createRoundRectDrawable(dp(23),TelegyouPalette.tonal()));
            v.setTextColor(TelegyouPalette.onTonal());
            return v;
        }

        void retryRead() {
            if (!ready && !busy) change("read", 0);
        }

        void resetButtons() { buttons.clear(); }

        TextView action(long id) {
            TextView v = button();
            buttons.put(id,v);
            v.setOnClickListener(view -> change(selected.contains(id) ? "unpin" : "pin",id));
            renderButton(id,v);
            return v;
        }

        private void renderButton(long id, TextView v) {
            boolean pinned = selected.contains(id);
            v.setText(pinned ? "Открепить" : "Закрепить");
            v.setEnabled(ready && !busy && (pinned || selected.size()<5));
            v.setAlpha(v.isEnabled() ? 1f : .5f);
        }

        private void render() {
            title.setText("Закреплённые бейджи" + (ready ? "  ·  " + selected.size() + "/5" : ""));
            toggle.setEnabled(!busy);
            toggle.setText(busy ? "…" : !ready ? "Ошибка синхронизации. Повторить" :
                    hidden ? "Показать панель в профиле" : "Скрыть панель в профиле");
            for (Map.Entry<Long,TextView> item : buttons.entrySet()) renderButton(item.getKey(),item.getValue());
        }

        private void change(String action, long id) {
            if (busy) return;
            busy = true;
            render();
            pool.execute(() -> {
                try {
                    String token = TelegyouTestQuest.accessToken(ApplicationLoader.applicationContext,account);
                    JSONObject args = new JSONObject().put("p_account",Long.parseLong(account))
                            .put("p_action",action).put("p_badge_id",id);
                    JSONObject result = new JSONObject(rpc("my_badge_pins",args,token));
                    JSONArray ids = result.getJSONArray("ids");
                    boolean hide = result.getBoolean("hidden");
                    AndroidUtilities.runOnUIThread(() -> {
                        if (!"read".equals(action)) TelegyouPins.invalidate(Long.parseLong(account));
                        selected.clear();
                        for (int i=0;i<ids.length();i++) selected.add(ids.optLong(i));
                        hidden = hide;
                        ready = true;
                        busy = false;
                        render();
                    });
                } catch (Exception e) {
                    AndroidUtilities.runOnUIThread(() -> {
                        ready = busy = false;
                        render();
                    });
                }
            });
        }
    }
}
