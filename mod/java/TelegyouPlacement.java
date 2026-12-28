package org.telegram.ui;

import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.BadgeManager;
import org.telegram.messenger.TelegyouStreak;
import org.telegram.ui.ActionBar.Theme;
import static org.telegram.messenger.AndroidUtilities.dp;

/** Positions use a fraction of the free space after scaling each element. */
final class TelegyouPlacement {
    static JSONArray defaults() {
        JSONArray result = new JSONArray();
        for (int[] item : new int[][]{{40,500},{600,300},{940,70},{940,890},{590,690}})
            result.put(new JSONArray().put(item[0]).put(item[1]).put(1000));
        return result;
    }

    // Only the owner can see an unsynced layout. Empty string means a confirmed reset.
    private static final android.util.LongSparseArray<JSONArray> local = new android.util.LongSparseArray<>();
    private static final android.util.LongSparseArray<Boolean> loaded = new android.util.LongSparseArray<>();

    private static android.content.SharedPreferences localPrefs() {
        return org.telegram.messenger.ApplicationLoader.applicationContext
                .getSharedPreferences("telegyou_local_placement", 0);
    }

    static boolean pending(long uid) {
        if (uid<=0 || uid!=org.telegram.messenger.UserConfig.getInstance(
                org.telegram.messenger.UserConfig.selectedAccount).getClientUserId()) return false;
        if (loaded.get(uid)==null) {
            String raw=localPrefs().getString(Long.toString(uid),null);
            if (raw!=null) {
                try {
                    JSONArray value=raw.isEmpty() ? null : new JSONArray(raw);
                    if (value==null || valid(value)) local.put(uid,value);
                } catch (org.json.JSONException ignored) {}
            }
            loaded.put(uid,true);
        }
        return local.indexOfKey(uid)>=0;
    }

    static void saveLocal(long uid, JSONArray value) {
        localPrefs().edit().putString(Long.toString(uid),value==null ? "" : value.toString()).apply();
        loaded.put(uid,true);
        local.put(uid,value);
    }

    static void synced(long uid) {
        localPrefs().edit().remove(Long.toString(uid)).apply();
        local.remove(uid);
    }

    static JSONArray layout(long uid) {
        if (pending(uid)) return local.get(uid);
        return remoteLayout(uid);
    }

    static JSONArray remoteLayout(long uid) {
        JSONObject look = TelegyouNick.look(uid);
        JSONArray p = look == null ? null : look.optJSONArray("p");
        return valid(p) ? p : null;
    }

    private static boolean valid(JSONArray p) {
        if (p==null || p.length()!=5) return false;
        for (int i=0;i<5;i++) {
            JSONArray row=p.optJSONArray(i);
            if (row==null || row.length()!=3) return false;
            int x=row.optInt(0,-1), y=row.optInt(1,-1), scale=row.optInt(2,-1);
            if (x<0 || x>1000 || y<0 || y>1000 || scale<600 || scale>1600) return false;
        }
        return true;
    }

    JSONArray draft;
    boolean preview;
    final android.graphics.RectF[] boxes=new android.graphics.RectF[5];
    final android.graphics.RectF[] spaces=new android.graphics.RectF[5];
    private View avatar,name,status,rating;
    private int width,statusWidth;
    int height,top;

    boolean inBanner(float y) { return y>=top && y<=top+height; }

    // Smooth endpoints prevent a visible kink when the direction reverses.
    static float weight(float expandedHeader,float photo,float media) {
        float t=Math.max(0f,Math.min(1f,expandedHeader)) *
                (1f-Math.max(0f,Math.min(1f,Math.max(photo,media))));
        return t*t*(3f-2f*t);
    }

    // Drag starts before Telegram launches its full-photo animator at 33%.
    // Combine the two continuous inputs, including a reversal mid-animation.
    static float photoProgress(float drag,float animated) {
        float follow=Math.min(.33f,Math.max(0f,drag));
        return follow+(1f-follow)*animated;
    }

    private float mix;
    private final float[] nativePose=new float[12];
    private boolean applied;

    private void capture(View v,int i) {
        nativePose[i]=v.getTranslationX();
        nativePose[i+1]=v.getTranslationY();
        nativePose[i+2]=v.getScaleX();
        nativePose[i+3]=v.getScaleY();
    }

    private void restore(View v,int i) {
        v.setTranslationX(nativePose[i]);
        v.setTranslationY(nativePose[i+1]);
        v.setScaleX(nativePose[i+2]);
        v.setScaleY(nativePose[i+3]);
    }

    void restoreNative() {
        if (!applied) return;
        applied=false;
        restore(avatar,0);
        restore(name,4);
        restore(status,8);
        if (rating!=null) {
            rating.setScaleX(nativePose[10]);
            rating.setScaleY(nativePose[11]);
        }
    }

    void reapply() {
        restoreNative();
        if (avatar!=null) position(width,top,height,avatar,name,status,rating,statusWidth,mix);
    }

    private void place(int part,View v, JSONArray item, int width, int height, int top, int w, int h) {
        place(part,v,item,width,height,top,w,h,0);
    }

    private void place(int part,View v, JSONArray item, int width, int height, int top, int w, int h, int left) {
        if (w<=0 || h<=0 || width<=0 || height<=0) return;
        float scale = Math.min(item.optInt(2,1000)/1000f, Math.min((float)width/w,(float)height/h));
        float x = left+(width-w*scale)*item.optInt(0)/1000f;
        float y = top+(height-h*scale)*item.optInt(1)/1000f;
        if (draft!=null) {
            if (boxes[part]==null) {
                boxes[part]=new android.graphics.RectF();
                spaces[part]=new android.graphics.RectF();
            }
            boxes[part].set(x-left,y,x+w*scale,y+h*scale);
            spaces[part].set(0,top,width-w*scale,top+height-h*scale);
        }

        float tx = x-v.getLeft()-v.getPivotX()*(1-scale);
        float ty = y-v.getTop()-v.getPivotY()*(1-scale);
        if (part==0) {
            int frameWidth=v.getLayoutParams().width, frameHeight=v.getLayoutParams().height;
            float sx=scale*w/(frameWidth>0 ? frameWidth : w);
            float sy=scale*h/(frameHeight>0 ? frameHeight : h);
            tx=x-v.getLeft()-v.getPivotX()*(1-sx);
            ty=y-v.getTop()-v.getPivotY()*(1-sy);
            v.setTranslationX(v.getTranslationX()*(1-mix)+tx*mix);
            v.setTranslationY(v.getTranslationY()*(1-mix)+ty*mix);
            v.setScaleX(v.getScaleX()*(1-mix)+sx*mix);
            v.setScaleY(v.getScaleY()*(1-mix)+sy*mix);
            return;
        }
        if (part==2 || part==3) {
            // Extras have no native counterpart. Fold into the moving title.
            v.setAlpha(mix);
            v.setClickable(mix>.65f);
            float folded=.55f*scale;
            float centerX=name.getX()+name.getPivotX()*(1-name.getScaleX())+name.getWidth()*name.getScaleX()/2;
            float centerY=name.getY()+name.getPivotY()*(1-name.getScaleY())+name.getHeight()*name.getScaleY()/2;
            tx=tx*mix+(centerX-v.getLeft()-w/2f)*(1-mix);
            ty=ty*mix+(centerY-v.getTop()-h/2f)*(1-mix);
            scale=folded+(scale-folded)*mix;
        } else {
            tx=v.getTranslationX()*(1-mix)+tx*mix;
            ty=v.getTranslationY()*(1-mix)+ty*mix;
            scale=v.getScaleX()*(1-mix)+scale*mix;
        }
        v.setScaleX(scale);
        v.setScaleY(scale);
        if (v.getTranslationX()!=tx) v.setTranslationX(tx);
        if (v.getTranslationY()!=ty) v.setTranslationY(ty);
    }

    private final TextView badge, streak;
    private final long uid;
    private boolean editing;
    private JSONObject previous;
    private Bitmap previousIcon;
    private long nextLookup;
    private int days = -1;
    private String previousBadge;

    TelegyouPlacement(FrameLayout parent,long id,ProfileActivity host) {
        uid = id;
        badge = chip(parent);
        streak = chip(parent);
        badge.setOnClickListener(v -> BadgeManager.showInfo(v.getContext(),host,uid,null));
        streak.setOnClickListener(v -> host.presentFragment(new TelegyouStreakFragment(uid)));
    }

    private static TextView chip(FrameLayout parent) {
        TextView view = TelegyouUi.textRaw(parent.getContext(),"",14,TelegyouPalette.onTonal(),true);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(6),0,dp(6),0);
        view.setBackground(Theme.createRoundRectDrawable(dp(16),TelegyouPalette.tonal()));
        view.setVisibility(View.INVISIBLE);
        parent.addView(view,new FrameLayout.LayoutParams(-2,dp(32)));
        return view;
    }

    void position(int width,int top,int height,View avatar,View name,View status,View rating,int statusWidth,float weight) {
        restoreNative();
        mix=draft!=null ? 1f : weight;
        this.width=width;
        this.height=height;
        this.top=top;
        this.avatar=avatar;
        this.name=name;
        this.status=status;
        this.rating=rating;
        this.statusWidth=statusWidth;
        JSONArray p = draft!=null ? draft : layout(uid);
        if (p==null || mix<=0 || width<=0 || height<=0) {
            if (rating!=null) {
                rating.setScaleX(1);
                rating.setScaleY(1);
            }
            badge.setVisibility(View.INVISIBLE);
            streak.setVisibility(View.INVISIBLE);
            return;
        }
        capture(avatar,0);
        capture(name,4);
        capture(status,8);
        applied=true;
        // The native photo view grows to fill the screen. Interpolate its
        // rendered size from the fixed 100dp editing frame, not its layout size.
        place(0,avatar,p.optJSONArray(0),width,height,top,dp(100),dp(100));
        place(1,name,p.optJSONArray(1),width,height,top,name.getWidth(),name.getHeight());
        JSONObject look = TelegyouNick.look(uid);
        if (previous!=look || editing!=(draft!=null) || days<0) {
            editing=draft!=null;
            previous = look;
            previousBadge = BadgeManager.badgeOf(uid);
            days = TelegyouStreak.badgeDays(uid);
            streak.setText(days>0 ? "✈ "+days : "Стрик");
            badge.setText(previousBadge==null ? "Бейдж" : BadgeManager.iconOf(previousBadge));
            previousIcon = null;
            nextLookup = 0;
            badge.setCompoundDrawables(null,null,null,null);
        }
        if (previousBadge!=null && previousIcon==null && android.os.SystemClock.uptimeMillis()>=nextLookup) {
            nextLookup = android.os.SystemClock.uptimeMillis()+1000;
            Bitmap icon = BadgeManager.bitmapOf(previousBadge);
            if (icon!=null && !icon.isRecycled()) {
                previousIcon = icon;
                BitmapDrawable d = new BitmapDrawable(badge.getResources(),icon);
                d.setBounds(0,0,dp(24),dp(24));
                badge.setText("");
                badge.setCompoundDrawables(d,null,null,null);
            }
        }
        badge.setVisibility(previousBadge==null && (draft==null || preview) ? View.INVISIBLE : View.VISIBLE);
        streak.setVisibility(days<=0 && (draft==null || preview) ? View.INVISIBLE : View.VISIBLE);
        place(2,badge,p.optJSONArray(2),width,height,top,badge.getWidth(),badge.getHeight());
        place(3,streak,p.optJSONArray(3),width,height,top,streak.getWidth(),streak.getHeight());
        // Keep Telegram's status and star icon together, including the negative-rating pill.
        int inset = rating!=null && rating.getVisibility()==View.VISIBLE ? dp(36) : 0;
        JSONArray item = p.optJSONArray(4);
        place(4,status,item,width-inset-dp(8),height,top,Math.max(dp(24),statusWidth),status.getHeight(),inset);
        if (rating!=null) {
            rating.setScaleX(status.getScaleX());
            rating.setScaleY(status.getScaleY());
        }
    }
}
