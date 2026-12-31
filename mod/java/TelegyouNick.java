package org.telegram.ui;

import android.graphics.*;
import android.os.SystemClock;
import android.text.TextPaint;
import android.view.View;
import java.util.WeakHashMap;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.Theme;

/** UI thread only. Views subscribe for one frame and renew only when drawn. */
public final class TelegyouNick {
    static final String[] IDS = {"iris", "ocean", "aurora", "neon", "silver", "sunset"};
    static String label(int i) {
        switch (i) {
            case 0: return "Ирис";
            case 1: return "Глубина";
            case 2: return "Северное сияние";
            case 3: return "Неон";
            case 4: return "Платина";
            case 5: return "Закат";
            default: return "";
        }
    }
    private static final int[][] COLORS = {
        {0xff6936be,0xffb52681}, {0xff0057bc,0xff00877b}, {0xff6934cb,0xff00817e,0xffb02a86},
        {0xffac2378}, {0xff414858,0xff98a6b5,0xff394454,0xff808998}, {0xffb02568,0xffb54800}
    };
    private static final java.util.ArrayList<View> frames = new java.util.ArrayList<>();
    private static final WeakHashMap<View, Boolean> visibleNames = new WeakHashMap<>();
    private static final Rect visible = new Rect();
    private static boolean scheduled;
    private static final Runnable tick = () -> {
        scheduled = false;
        for (int i=0;i<frames.size();i++) {
            View v=frames.get(i);
            Brush brush=TelegyouNick.brushes.get(v);
            if (brush!=null) brush.queued=false;
            if (v != null && v.isShown() && v.getWindowVisibility() == View.VISIBLE
                    && v.getGlobalVisibleRect(visible)) v.invalidate();
        }
        frames.clear();
    };
    private static final android.util.LongSparseArray<JSONObject> byUser = new android.util.LongSparseArray<>();
    private static final android.util.LongSparseArray<Integer> styles = new android.util.LongSparseArray<>();
    private static JSONObject snapshot;
    private static Boolean showOthers;
    static final WeakHashMap<ProfileActivity,Boolean> profiles = new WeakHashMap<>();
    static void saved(String uid,JSONObject active) {
        try {
            JSONObject copy = new JSONObject();
            if (snapshot!=null) {
                java.util.Iterator<String> keys = snapshot.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    copy.put(key,snapshot.opt(key));
                }
            }
            copy.put(uid,active);
            update(copy);
        } catch (org.json.JSONException ignored) {}
    }
    public static void update(JSONObject data) {
        if (snapshot!=data) {
            snapshot = data;
            byUser.clear();
            styles.clear();
            if (data!=null) {
                java.util.Iterator<String> keys=data.keys();
                while (keys.hasNext()) {
                    String key=keys.next();
                    try {
                        long uid=Long.parseLong(key);
                        JSONObject look=data.optJSONObject(key);
                        if (look==null) continue;
                        byUser.put(uid,look);
                        int preset=index(look.optString("s"));
                        if (preset>=0) styles.put(uid,preset);
                    }
                    catch (NumberFormatException ignored) {}
                }
            }
        }
        for (ProfileActivity host : profiles.keySet()) {
            if (host!=null) host.refreshTelegyouPlacement();
        }
        for (View v : visibleNames.keySet()) if (v != null) v.invalidate();
    }
    static boolean enabled() {
        if (showOthers == null) showOthers = ApplicationLoader.applicationContext
                .getSharedPreferences("telegyou",0).getBoolean("nick_effects",true);
        return showOthers;
    }
    static void enable(boolean value) {
        showOthers = value;
        ApplicationLoader.applicationContext.getSharedPreferences("telegyou",0).edit()
                .putBoolean("nick_effects",value).apply();
        update(snapshot);
    }
    static JSONObject look(long id) {
        return byUser.get(id);
    }
    static int index(String id) {
        // Keep arbitrary RGB values distinct from the preset array indices.
        if (id!=null && id.length()==7 && id.charAt(0)=='#') {
            int value = 1;
            for (int i=1;i<7;i++) {
                int digit = Character.digit(id.charAt(i),16);
                if (digit<0) return -1;
                value = (value<<4) | digit;
            }
            return value;
        }
        for (int i=0;i<IDS.length;i++) if (IDS[i].equals(id)) return i;
        return -1;
    }
    public static TextPaint begin(View view, TextPaint paint, long uid, int account) {
        // Telegram can render a cell off the UI thread. Never share its
        // mutable TextPaint or animation queue with the main renderer.
        if (uid <= 0 || paint==null || android.os.Looper.myLooper()!=android.os.Looper.getMainLooper()) return null;
        visibleNames.put(view,Boolean.TRUE);
        if (!enabled() && uid != UserConfig.getInstance(account).getClientUserId()) return null;
        Integer preset=styles.get(uid);
        return preset==null ? null : style(view,paint,preset);
    }
    private static final class Brush {
        final TextPaint original = new TextPaint();
        final Matrix matrix = new Matrix();
        int index = -1, width;
        boolean dark, queued;
        Shader shader;
        int color;
    }
    private static final WeakHashMap<View,Brush> brushes = new WeakHashMap<>();
    static TextPaint style(View v, TextPaint paint, int index) {
        return style(v,paint,index,Math.min(v.getWidth(),AndroidUtilities.dp(128)),false);
    }
    private static TextPaint style(View v,TextPaint paint,int index,int width,boolean glow) {
        if (index < 0 || (index >= IDS.length && index < 0x1000000)) return null;
        Brush b = brushes.get(v);
        if (b == null) brushes.put(v,b = new Brush());
        b.original.set(paint);
        boolean dark = Theme.isCurrentThemeDark();
        width = Math.max(1,width);
        if (b.index != index || b.width != width || b.dark != dark) {
            b.index = index;
            b.width = width;
            b.dark = dark;
            boolean custom = index>=0x1000000;
            int[] colors = custom ? new int[]{0xff000000 | index} : COLORS[index].clone();
            if (dark && !custom) for (int i=0;i<colors.length;i++)
                colors[i] = androidx.core.graphics.ColorUtils.blendARGB(colors[i],Color.WHITE,.54f);
            b.color = colors[0];
            b.shader = colors.length == 1
                    ? new LinearGradient(0,0,width,0,b.color,b.color,Shader.TileMode.CLAMP)
                    : new LinearGradient(0,0,width,0,colors,null,Shader.TileMode.MIRROR);
        }
        if (index == 2 || index == 4) {
            long period = index == 2 ? 4100 : 2350;
            b.matrix.setTranslate(2f*width*(SystemClock.uptimeMillis()%period)/period,0);
            b.shader.setLocalMatrix(b.matrix);
            if (!b.queued) { frames.add(v); b.queued=true; }
            if (!scheduled) {
                scheduled = true;
                AndroidUtilities.runOnUIThread(tick,40);
            }
        }
        paint.setColor(b.color);
        paint.setAlpha(b.original.getAlpha());
        paint.setShader(b.shader);
        if (index==3 || (glow && index<IDS.length)) {
            int halo = glow ? COLORS[index][0] : b.color;
            paint.setShadowLayer(AndroidUtilities.dp(glow ? 6 : 4),0,0,
                    androidx.core.graphics.ColorUtils.setAlphaComponent(halo,dark ? 235 : 145));
        }
        return b.original;
    }
    // Draw the shaped line directly so TextView cannot reset the shader or shadow.
    static final class Sample extends android.widget.TextView {
        int preset;
        private final boolean glow;
        Sample(android.content.Context context,int preset,boolean glow) {
            super(context);
            this.preset=preset;
            this.glow=glow;
            setSingleLine();
            setHorizontallyScrolling(false);
            setEllipsize(android.text.TextUtils.TruncateAt.END);
            setTypeface(AndroidUtilities.bold());
            setTextColor(TelegyouPalette.ink());
        }
        @Override protected void onDraw(Canvas canvas) {
            android.text.Layout line=getLayout();
            if (preset<0 || line==null) { super.onDraw(canvas); return; }
            int room=getWidth()-getPaddingLeft()-getPaddingRight();
            int width=Math.min(room,Math.round(line.getLineWidth(0)));
            if (width<=0) return;
            int x=getPaddingLeft();
            if ((getGravity() & android.view.Gravity.HORIZONTAL_GRAVITY_MASK)==android.view.Gravity.CENTER_HORIZONTAL)
                x+=(room-width)/2;
            int checkpoint=canvas.save();
            canvas.translate(x,(getHeight()-line.getHeight())/2f);
            TextPaint original=style(this,getPaint(),preset,width,glow);
            try {
                canvas.translate(-line.getLineLeft(0),0);
                // Align the shader origin with the first glyph even for centred/RTL layouts.
                if (getPaint().getShader()!=null) {
                    Brush brush=brushes.get(this);
                    if (preset!=2 && preset!=4) brush.matrix.reset();
                    brush.matrix.postTranslate(line.getLineLeft(0),0);
                    brush.shader.setLocalMatrix(brush.matrix);
                }
                line.draw(canvas);
            } finally {
                end(getPaint(),original);
                canvas.restoreToCount(checkpoint);
            }
        }
    }
    static Sample reward(android.content.Context c,String id,boolean earned) {
        Sample text=new Sample(c,index(id.substring(5)),earned);
        text.setText("Ник");
        text.setTextSize(16);
        text.setGravity(android.view.Gravity.CENTER);
        return text;
    }
    public static void end(TextPaint paint, TextPaint saved) {
        if (saved != null) paint.set(saved);
    }
}
