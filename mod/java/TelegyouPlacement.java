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

    static JSONArray layout(long uid) {
        JSONObject look = TelegyouNick.look(uid);
        JSONArray p = look == null ? null : look.optJSONArray("p");
        if (p == null || p.length()!=5) return null;
        for (int i=0;i<5;i++) if (p.optJSONArray(i)==null || p.optJSONArray(i).length()!=3) return null;
        return p;
    }

    JSONArray draft;
    boolean preview;
    final android.graphics.RectF[] boxes=new android.graphics.RectF[5];
    final android.graphics.RectF[] spaces=new android.graphics.RectF[5];
    private View avatar,name,status,rating;
    private int width,statusWidth;
    int height,top;

    boolean inBanner(float y) { return y>=top && y<=top+height; }

    void reapply() {
        if (avatar!=null) position(width,top,height,avatar,name,status,rating,statusWidth);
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
        v.setScaleX(scale);
        v.setScaleY(scale);
        float tx = x-v.getLeft()-v.getPivotX()*(1-scale);
        float ty = y-v.getTop()-v.getPivotY()*(1-scale);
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

    void position(int width,int top,int height,View avatar,View name,View status,View rating,int statusWidth) {
        this.width=width;
        this.height=height;
        this.top=top;
        this.avatar=avatar;
        this.name=name;
        this.status=status;
        this.rating=rating;
        this.statusWidth=statusWidth;
        JSONArray p = draft!=null ? draft : layout(uid);
        if (p==null || height<dp(72)) {
            if (rating!=null) {
                rating.setScaleX(1);
                rating.setScaleY(1);
            }
            badge.setVisibility(View.INVISIBLE);
            streak.setVisibility(View.INVISIBLE);
            return;
        }
        place(0,avatar,p.optJSONArray(0),width,height,top,avatar.getWidth(),avatar.getHeight());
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
