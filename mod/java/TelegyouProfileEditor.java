package org.telegram.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import static org.telegram.messenger.AndroidUtilities.dp;

/** Transparent touch layer over the real profile. Only the confirmed layout leaves this view. */
final class TelegyouProfileEditor extends FrameLayout {
    static void open(BaseFragment from) {
        if (from.getParentLayout()==null || from.getParentActivity()==null) return;
        AndroidUtilities.hideKeyboard(from.getFragmentView());
        long uid=from.getUserConfig().getClientUserId();
        BaseFragment previous=from.getParentLayout().getBackgroundFragment();
        if (previous instanceof ProfileActivity && previous.getCurrentAccount()==from.getCurrentAccount()
                && ((ProfileActivity)previous).requestTelegyouEditor(uid)) {
            from.finishFragment();
            return;
        }
        Bundle args=new Bundle();
        args.putLong("user_id",uid);
        args.putBoolean("my_profile",true);
        args.putBoolean("telegyou_edit",true);
        ProfileActivity profile=new ProfileActivity(args);
        profile.setCurrentAccount(from.getCurrentAccount());
        from.presentFragment(profile);
    }

    private final ProfileActivity host;
    private final TelegyouPlacement placement;
    private final String account;
    private final String[] names={"Аватар","Ник","Бейдж","Стрик","Рейтинг и статус"};
    private final Paint line=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF outline=new RectF();
    private final TextView hint, part, apply, reset;
    private final SeekBar size;
    private JSONArray draft;
    private String original;
    private int selected;
    private boolean touched, pending;
    private boolean saving,dragging,custom,guideX,guideY,preview;
    boolean disposed;
    private float dx,dy;

    TelegyouProfileEditor(ProfileActivity owner,TelegyouPlacement target) {
        super(owner.getContext());
        host=owner;
        placement=target;
        account=TelegyouAccountSession.accountId(owner.getCurrentAccount());
        setWillNotDraw(false);
        setClickable(true);
        line.setStyle(Paint.Style.STROKE);
        Context c=getContext();
        LinearLayout panel=new LinearLayout(c);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(12),dp(8),dp(12),dp(12));
        panel.setBackground(Theme.createRoundRectDrawable(dp(28),TelegyouPalette.background()));
        panel.setElevation(dp(6));
        LayoutParams lp=new LayoutParams(-1,-2,Gravity.BOTTOM);
        lp.setMargins(dp(8),0,dp(8),dp(12));
        addView(panel,lp);
        hint=TelegyouUi.textRaw(c,"Загружаю оформление…",14,TelegyouPalette.muted(),false);
        hint.setGravity(Gravity.CENTER);
        LinearLayout header=new LinearLayout(c);
        panel.addView(header,new LinearLayout.LayoutParams(-1,dp(44)));
        header.addView(hint,new LinearLayout.LayoutParams(0,-1,2));
        TextView view=button(header,"Предпросмотр",false,1);
        view.setOnClickListener(v -> {
            if (saving || draft==null) return;
            preview=!preview;
            view.setText(preview ? "Изменить" : "Предпросмотр");
            hint.setText(preview ? "Предпросмотр" : "Перетащите элемент на баннере");
            placement.preview=preview;
            host.refreshTelegyouPlacement();
            controls(true);
            invalidate();
        });
        LinearLayout tools=new LinearLayout(c);
        panel.addView(tools,new LinearLayout.LayoutParams(-1,dp(48)));
        part=button(tools,"",false,1);
        part.setOnClickListener(v -> host.showDialog(new AlertDialog.Builder(c)
                .setTitle("Элемент профиля").setItems(new String[]{names[0],names[1],names[4]},(dialog,i) -> select(i==2 ? 4 : i)).create()));
        size=new SeekBar(c);
        size.setMax(1000);
        size.setContentDescription("Размер элемента");
        android.content.res.ColorStateList tint=android.content.res.ColorStateList.valueOf(TelegyouPalette.primary());
        size.setProgressTintList(tint);
        size.setThumbTintList(tint);
        size.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
            public void onProgressChanged(SeekBar bar,int progress,boolean user) {
                if (user && draft!=null && !saving) {
                    put(2,600+progress);
                    changed();
                    select(selected);
                }
            }
        });
        tools.addView(size,new LinearLayout.LayoutParams(0,-1,1));
        LinearLayout actions=new LinearLayout(c);
        LinearLayout.LayoutParams row=new LinearLayout.LayoutParams(-1,dp(50));
        row.topMargin=dp(8);
        panel.addView(actions,row);
        TextView cancel=button(actions,"✕",false,1);
        cancel.setContentDescription("Отменить изменения");
        cancel.setOnClickListener(v -> confirm(false));
        reset=button(actions,"Сбросить",false,2);
        reset.setOnClickListener(v -> {
            touched=true;
            draft=TelegyouPlacement.defaults();
            custom=false;
            placement.draft=draft;
            host.refreshTelegyouPlacement();
            hint.setText("Стандартное расположение");
            select(0);
        });
        apply=button(actions,"✓",true,1);
        apply.setContentDescription("Сохранить расположение");
        apply.setOnClickListener(v -> confirm(true));
        controls(false);
    }

    private TextView button(LinearLayout row,String label,boolean primary,int weight) {
        TextView t=TelegyouUi.textRaw(getContext(),label,weight==1 && !label.isEmpty() ? 23 : 14,
                primary ? TelegyouPalette.onPrimary() : TelegyouPalette.onTonal(),true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Theme.createRoundRectDrawable(dp(24),primary ? TelegyouPalette.primary() : TelegyouPalette.tonal()));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,weight);
        lp.setMargins(dp(2),0,dp(2),0);
        row.addView(t,lp);
        return t;
    }

    private void controls(boolean ready) {
        part.setEnabled(ready && !preview);
        reset.setEnabled(ready && !preview);
        size.setEnabled(ready && !preview);
        apply.setEnabled(ready);
        apply.setAlpha(ready ? 1f : .45f);
    }

    void load() {
        if (disposed || !account.equals(TelegyouAccountSession.currentAccountId())) return;
        long uid=host.getUserConfig().getClientUserId();
        pending=TelegyouPlacement.pending(uid);
        begin(TelegyouPlacement.layout(uid));
        if (pending || !TelegyouDataConsent.isPaired(getContext())) return;
        JSONObject body=new JSONObject();
        try { body.put("op","inventory"); } catch (JSONException e) { return; }
        TelegyouTestQuest.appearance(body,(result,error) -> {
            if (disposed || saving || touched || dragging || preview ||
                    !account.equals(TelegyouAccountSession.currentAccountId())) return;
            if (result==null || !account.equals(result.optString("uid"))) {
                hint.setText("Сервер недоступен. Можно редактировать");
                return;
            }
            TelegyouNick.saved(account,result.optJSONObject("active"));
            begin(TelegyouPlacement.remoteLayout(uid));
        });
    }

    private void begin(JSONArray positions) {
        custom=positions!=null;
        original=custom ? positions.toString() : "";
        try { draft=custom ? new JSONArray(original) : TelegyouPlacement.defaults(); }
        catch (JSONException e) { draft=TelegyouPlacement.defaults(); }
        placement.draft=draft;
        host.refreshTelegyouPlacement();
        post(() -> {
            if (!disposed) { host.refreshTelegyouPlacement(); invalidate(); }
        });
        hint.setText(pending ? "На телефоне. Нажмите ✓ для отправки" : "Перетащите элемент на баннере");
        controls(true);
        select(selected);
    }

    private void select(int i) {
        if(i==2 || i==3)i=1;
        selected=i;
        int value=draft.optJSONArray(i).optInt(2);
        part.setText(names[i]+"  "+Math.round(value/10f)+"% ▾");
        size.setProgress(value-600);
        invalidate();
    }

    private void put(int axis,int value) {
        try { draft.optJSONArray(selected).put(axis,value); }
        catch (JSONException e) { throw new IllegalStateException(e); }
    }

    private void changed() {
        touched=true;
        if (!custom) hint.setText("Перетащите элемент на баннере");
        custom=true;
        if (placement.draft==null) {
            placement.draft=draft;
            host.refreshTelegyouPlacement();
        } else placement.reapply();
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (preview || placement.draft==null || placement.boxes[selected]==null) return;
        outline.set(placement.boxes[selected]);
        outline.inset(-dp(3),-dp(3));
        line.setStrokeWidth(dp(4));
        line.setColor(0x88000000);
        canvas.drawRoundRect(outline,dp(14),dp(14),line);
        line.setStrokeWidth(dp(2));
        line.setColor(0xffffffff);
        canvas.drawRoundRect(outline,dp(14),dp(14),line);
        if (guideX) canvas.drawLine(outline.centerX(),placement.top,outline.centerX(),placement.top+placement.height,line);
        if (guideY) canvas.drawLine(0,outline.centerY(),getWidth(),outline.centerY(),line);
    }

    private boolean hit(int i,float x,float y) {
        if(i==2 || i==3)return false;
        RectF box=placement.boxes[i];
        if (box==null) return false;
        outline.set(box);
        outline.inset(-dp(8),-dp(8));
        return outline.contains(x,y);
    }

    static int relative(float offset,float range) {
        return range<=0 ? 500 : Math.max(0,Math.min(1000,Math.round(1000f*offset/range)));
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (preview || draft==null || saving) return true;
        float x=event.getX(),y=event.getY();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (placement.draft==null) {
                    if (!placement.inBanner(y)) return true;
                    placement.draft=draft;
                    host.refreshTelegyouPlacement();
                    hint.setText("Перетащите элемент на баннере");
                    invalidate();
                }
                if (!hit(selected,x,y)) {
                    int i=4;
                    while (i>=0 && !hit(i,x,y)) i--;
                    if (i<0) return true;
                    select(i);
                }
                touched=true;
                dragging=true;
                dx=x-placement.boxes[selected].left;
                dy=y-placement.boxes[selected].top;
                requestDisallowInterceptTouchEvent(true);
                break;
            case MotionEvent.ACTION_MOVE:
                if (!dragging) break;
                RectF space=placement.spaces[selected];
                guideX=Math.abs(x-dx-space.centerX())<dp(5);
                guideY=Math.abs(y-dy-space.centerY())<dp(5);
                put(0,guideX ? 500 : relative(x-dx-space.left,space.width()));
                put(1,guideY ? 500 : relative(y-dy-space.top,space.height()));
                changed();
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_POINTER_DOWN:
                dragging=guideX=guideY=false;
                invalidate();
                break;
        }
        return true;
    }

    void confirm(boolean save) {
        if (saving || disposed || (save && draft==null)) return;
        boolean linked=TelegyouDataConsent.isPaired(getContext());
        host.showDialog(new AlertDialog.Builder(getContext())
                .setTitle(save ? "Сохранить расположение?" : "Выйти без сохранения?")
                .setMessage(save ? (linked ? "Сохранить на телефоне и отправить на сервер? Если сервер недоступен, повторите отправку через ✓." : "Сохранить только на этом телефоне? Для отправки нужна привязка аккаунта.") : "Изменения расположения будут потеряны.")
                .setNegativeButton("Продолжить редактирование",null)
                .setPositiveButton(save ? "Сохранить" : "Выйти",(d,i) -> {
                    if (!save || (!pending && original.equals(custom ? draft.toString() : ""))) close();
                    else persist();
                }).create());
    }

    private void persist() {
        if (saving || disposed || !account.equals(TelegyouAccountSession.currentAccountId())) return;
        JSONObject body=new JSONObject();
        try {
            body.put("op","layout");
            if (custom) body.put("placement",draft);
        } catch (JSONException e) { return; }
        final long uid=host.getUserConfig().getClientUserId();
        if (uid<=0 || !account.equals(Long.toString(uid))) return;
        final Context app=getContext().getApplicationContext();
        final JSONArray submitted=custom ? draft : null;
        TelegyouPlacement.saveLocal(uid,submitted);
        boolean linked=TelegyouDataConsent.isPaired(app);
        saving=true;
        close();
        if (!linked) return;
        TelegyouTestQuest.appearance(body,(result,error) -> {
            if (!account.equals(TelegyouAccountSession.currentAccountId()) ||
                    !TelegyouPlacement.pending(uid) || TelegyouPlacement.layout(uid)!=submitted) return;
            boolean ok=result!=null && account.equals(result.optString("uid"));
            if (ok) {
                TelegyouPlacement.synced(uid);
                TelegyouNick.saved(account,result.optJSONObject("active"));
                TelegyouEdgeClient.invalidateAndRefreshBadges();
            } else {
                android.widget.Toast.makeText(app,"Сохранено на телефоне. Для отправки откройте редактор и нажмите ✓.",
                        android.widget.Toast.LENGTH_LONG).show();
            }
        });
    }

    private void close() {
        disposed=true;
        placement.preview=false;
        host.closeTelegyouEditor(this);
    }
}
