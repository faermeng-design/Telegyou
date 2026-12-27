package org.telegram.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.view.MotionEvent;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import org.json.*;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.messenger.TelegyouProfileBanner;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import static org.telegram.messenger.AndroidUtilities.dp;

public final class TelegyouAppearanceFragment extends BaseFragment {
    private static final String[] PARTS = {"Аватар","Ник","Бейдж","Стрик","Рейтинг"};
    private JSONArray draft;
    private int style = -1, selected;
    private boolean custom, saving, destroyed;
    private LinearLayout list;
    private TextView hint, save, selection;
    private SeekBar size;
    private Preview preview;
    private String initial;
    private String account;

    @Override public View createView(Context c) {
        account = TelegyouAccountSession.accountId(currentAccount);
        actionBar.setTitle("Оформление профиля");
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setBackgroundColor(TelegyouPalette.background());
        actionBar.setItemsColor(TelegyouPalette.ink(),false);
        actionBar.setTitleColor(TelegyouPalette.ink());
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) { if (id==-1) finishFragment(); }
        });
        ScrollView scroll = new ScrollView(c);
        scroll.setBackgroundColor(TelegyouPalette.background());
        list = new LinearLayout(c);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(16),0,dp(16),dp(40));
        scroll.addView(list,new ScrollView.LayoutParams(-1,-2));
        fragmentView = scroll;
        TextView toggle = row("",false);
        toggle.setText(toggleLabel());
        toggle.setOnClickListener(v -> {
            TelegyouNick.enable(!TelegyouNick.enabled());
            toggle.setText(toggleLabel());
        });
        hint = label("Загружаю коллекцию…",14);
        load();
        return scroll;
    }
    private String toggleLabel() {
        return "Чужие эффекты  ·  " + (TelegyouNick.enabled() ? "Включены" : "Выключены");
    }
    private void load() {
        if (!account.equals(TelegyouAccountSession.currentAccountId())) return;
        hint.setOnClickListener(null);
        TelegyouTestQuest.appearance(command("inventory"),(result,error) -> {
            if (destroyed) return;
            if (result==null || !account.equals(result.optString("uid"))) {
                hint.setText("Проверьте подключение и привязку профиля. Нажмите, чтобы повторить.");
                hint.setOnClickListener(v -> load());
                return;
            }
            JSONObject active = result.optJSONObject("active");
            style = active==null ? -1 : TelegyouNick.index(active.optString("s"));
            draft = active==null ? null : active.optJSONArray("p");
            custom = draft!=null;
            if (!custom) draft = TelegyouPlacement.defaults();
            initial = state();
            render();
        });
    }
    private JSONObject command(String op) {
        try { return new JSONObject().put("op",op); }
        catch (JSONException e) { throw new IllegalStateException(e); }
    }
    private String state() { return style+"/"+(custom ? draft.toString() : ""); }

    private void render() {
        Context c = list.getContext();
        hint.setText("Перетащите элемент на баннере. Бейдж, стрик и рейтинг показаны для примера.");
        preview = new Preview(c);
        list.addView(preview,new LinearLayout.LayoutParams(-1,dp(152)));
        selection = label("",16);
        size = new SeekBar(c);
        size.setMax(1000);
        size.setProgressTintList(android.content.res.ColorStateList.valueOf(TelegyouPalette.primary()));
        size.setThumbTintList(android.content.res.ColorStateList.valueOf(TelegyouPalette.primary()));
        list.addView(size,new LinearLayout.LayoutParams(-1,dp(48)));
        size.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
            public void onProgressChanged(SeekBar s,int progress,boolean user) {
                if (user && !saving) {
                    set(2,600+progress);
                    select(selected);
                }
            }
        });
        select(0);
        row("Выбрать элемент",false).setOnClickListener(v ->
            new org.telegram.ui.ActionBar.AlertDialog.Builder(c).setTitle("Элемент баннера")
                .setItems(PARTS,(dialog,which) -> select(which)).show());
        TextView mode = row("Предпросмотр",false);
        mode.setOnClickListener(v -> {
            if (saving) return;
            preview.editing = !preview.editing;
            size.setEnabled(preview.editing);
            mode.setText(preview.editing ? "Предпросмотр" : "Вернуться к правке");
            preview.invalidate();
        });
        row("Сбросить расположение",false).setOnClickListener(v -> {
            if (saving) return;
            draft = TelegyouPlacement.defaults();
            custom = false;
            select(0);
            preview.requestLayout();
        });
        save = row("Сохранить",true);
        save.setOnClickListener(v -> persist());
    }

    private void persist() {
        if (saving || !account.equals(TelegyouAccountSession.currentAccountId())) return;
        if (initial.equals(state())) { finishFragment(); return; }
        JSONObject body = command("layout");
        try {
            if (custom) body.put("placement",draft);
        } catch (JSONException e) { return; }
        saving = true;
        save.setText("Сохраняю…");
        TelegyouTestQuest.appearance(body,(result,error) -> {
            saving = false;
            if (result!=null && account.equals(result.optString("uid"))) {
                TelegyouNick.saved(account,result.optJSONObject("active"));
                TelegyouEdgeClient.invalidateAndRefreshBadges();
                if (!destroyed) finishFragment();
            } else if (!destroyed) save.setText("Ошибка • Повторить сохранение");
        });
    }
    private TextView label(String title,int sp) {
        TextView t = TelegyouUi.textRaw(list.getContext(),title,sp,TelegyouPalette.ink(),sp>14);
        t.setPadding(dp(6),dp(14),dp(6),dp(10));
        list.addView(t,new LinearLayout.LayoutParams(-1,-2));
        return t;
    }
    private TextView row(String title,boolean primary) {
        TextView t = label(title,16);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(50));
        t.setTextColor(primary ? TelegyouPalette.onPrimary() : TelegyouPalette.onTonal());
        t.setBackground(Theme.createRoundRectDrawable(dp(primary ? 26 : 18),
                primary ? TelegyouPalette.primary() : TelegyouPalette.tonal()));
        ((LinearLayout.LayoutParams)t.getLayoutParams()).topMargin=dp(6);
        return t;
    }
    private void select(int i) {
        selected=i;
        int percent = draft.optJSONArray(i).optInt(2);
        selection.setText(PARTS[i]+"  ·  "+Math.round(percent/10f)+" %");
        size.setContentDescription(PARTS[i]);
        size.setProgress(percent-600);
        preview.invalidate();
    }
    private void set(int k,int value) {
        try { draft.optJSONArray(selected).put(k,value); }
        catch (JSONException e) { throw new IllegalStateException(e); }
        custom=true;
        preview.requestLayout();
    }
    @Override public void onFragmentDestroy() { destroyed=true; super.onFragmentDestroy(); }

    private final class Preview extends FrameLayout {
        final View[] parts = new View[5];
        final Paint guide = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF box = new RectF();
        boolean editing = true, dragging;
        float dx,dy;
        Preview(Context c) {
            super(c);
            setBackground(Theme.createRoundRectDrawable(dp(24),TelegyouPalette.high()));
            setClipToOutline(true);
            setWillNotDraw(false);
            TLRPC.User user = getUserConfig().getCurrentUser();
            BackupImageView avatar = new BackupImageView(c);
            avatar.setRoundRadius(dp(50));
            if (user!=null) avatar.setForUserOrChat(user,new AvatarDrawable(user));
            parts[0]=avatar;
            addView(avatar,new LayoutParams(dp(100),dp(100)));
            String[] labels={"",user==null ? "Ваш ник" : UserObject.getUserName(user),"🏅","✈ 7","★ 12"};
            for (int i=1;i<5;i++) {
                TextView t = i==1 ? new TextView(c) {
                    @Override protected void onDraw(Canvas canvas) {
                        TextPaint old = TelegyouNick.style(this,getPaint(),style);
                        try { super.onDraw(canvas); } finally { TelegyouNick.end(getPaint(),old); }
                    }
                } : new TextView(c);
                t.setText(labels[i]);
                t.setSingleLine();
                t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                t.setTextSize(i==1 ? 18 : 14);
                t.setTypeface(AndroidUtilities.bold());
                t.setGravity(Gravity.CENTER);
                t.setTextColor(TelegyouPalette.onTonal());
                t.setPadding(dp(7),0,dp(7),0);
                if (i!=1) t.setBackground(Theme.createRoundRectDrawable(dp(16),TelegyouPalette.tonal()));
                parts[i]=t;
                addView(t,new LayoutParams(-2,dp(32)));
            }
            guide.setColor(TelegyouPalette.primary());
            guide.setStrokeWidth(dp(2));
            guide.setStyle(Paint.Style.STROKE);
        }
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            TelegyouProfileBanner.draw(this,c,getWidth(),getHeight(),0);
        }
        @Override protected void onLayout(boolean changed,int l,int t,int r,int b) {
            super.onLayout(changed,l,t,r,b);
            for (int i=0;i<5;i++) {
                View v=parts[i];
                TelegyouPlacement.place(v,draft.optJSONArray(i),r-l,b-t,0,v.getWidth(),v.getHeight());
            }
        }
        void bounds(int i) {
            View v=parts[i];
            box.set(0,0,v.getWidth(),v.getHeight());
            v.getMatrix().mapRect(box);
            box.offset(v.getLeft(),v.getTop());
        }
        @Override protected void dispatchDraw(Canvas c) {
            super.dispatchDraw(c);
            if (!editing) return;
            bounds(selected);
            c.drawRoundRect(box,dp(10),dp(10),guide);
            if (dragging) {
                c.drawLine(getWidth()/2f,0,getWidth()/2f,getHeight(),guide);
                c.drawLine(0,getHeight()/2f,getWidth(),getHeight()/2f,guide);
            }
        }
        int position(float x,float room) {
            if (room<=0 || Math.abs(x-room/2)<dp(4)) return 500;
            return Math.max(0,Math.min(1000,Math.round(x*1000/room)));
        }
        @Override public boolean onInterceptTouchEvent(android.view.MotionEvent e) { return editing; }
        @Override public boolean onTouchEvent(android.view.MotionEvent e) {
            if (!editing || saving) return false;
            float x=e.getX(),y=e.getY();
            switch(e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    bounds(selected);
                    if (!box.contains(x,y)) {
                        int i=4;
                        for (;i>=0;i--) { bounds(i); if (box.contains(x,y)) break; }
                        if (i<0) return false;
                        select(i);
                    }
                    dx=x-box.left;
                    dy=y-box.top;
                    dragging=true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    invalidate();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    bounds(selected);
                    set(0,position(x-dx,getWidth()-box.width()));
                    set(1,position(y-dy,getHeight()-box.height()));
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    dragging=false;
                    invalidate();
                    return true;
                default: return true;
            }
        }
    }
}
